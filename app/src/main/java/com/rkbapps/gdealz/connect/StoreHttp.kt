package com.rkbapps.gdealz.connect

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

class StoreResponse(val code: Int, val url: HttpUrl, val body: String) {
    val isSuccessful: Boolean get() = code in 200..299
}

/**
 * Talks to the stores, with the sessions the user opened in the in-app sign-in page where needed.
 *
 * Separate from the app's main OkHttpClient on purpose: this one carries session cookies, so it has
 * no logging interceptor and no disk cache. Cookies stay in the WebView's own private storage and
 * are only ever sent back to the site that set them.
 */
@Singleton
class StoreHttp @Inject constructor(@ApplicationContext private val context: Context) {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            // A network interceptor also runs on each redirect, so a hop to another host gets that
            // host's cookies and never the previous one's.
            .addNetworkInterceptor(cookieInterceptor)
            .build()
    }

    /** Has no cookies at all: for what anyone can read, the user's account is left out of it. */
    private val publicClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addNetworkInterceptor { chain ->
                if (!chain.request().url.isHttps) throw IOException("Refusing a store request without https")
                chain.proceed(chain.request())
            }
            .build()
    }

    private val userAgent: String by lazy { WebSettings.getDefaultUserAgent(context) }

    private val cookieInterceptor = Interceptor { chain ->
        val request = chain.request()
        if (!request.url.isHttps) throw IOException("Refusing a store request without https")

        val cookies = CookieManager.getInstance()
        val url = request.url.toString()
        val builder = request.newBuilder().removeHeader("Cookie")
        cookies.getCookie(url)?.takeIf { it.isNotBlank() }?.let { builder.header("Cookie", it) }

        val response = chain.proceed(builder.build())
        // Passed on verbatim, so attributes such as HttpOnly and SameSite are kept.
        response.headers("Set-Cookie").forEach { cookies.setCookie(url, it) }
        response
    }

    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): StoreResponse =
        execute(Request.Builder().url(url), headers)

    /** Like [get], but the store cannot tell whose phone it is. */
    suspend fun getPublic(url: String): StoreResponse =
        execute(Request.Builder().url(url), emptyMap(), publicClient)

    suspend fun postJson(url: String, json: String, headers: Map<String, String>): StoreResponse =
        execute(
            Request.Builder().url(url).post(json.toRequestBody("application/json".toMediaType())),
            headers
        )

    private suspend fun execute(
        builder: Request.Builder, headers: Map<String, String>, via: OkHttpClient = client
    ): StoreResponse =
        withContext(Dispatchers.IO) {
            builder.header("User-Agent", userAgent)
            headers.forEach { (name, value) -> builder.header(name, value) }
            via.newCall(builder.build()).execute().use {
                StoreResponse(it.code, it.request.url, it.body.string())
            }
        }
}
