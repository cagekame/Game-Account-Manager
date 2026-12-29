package com.rkbapps.gdealz.di

import android.content.Context
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.rkbapps.gdealz.BuildConfig
import com.rkbapps.gdealz.network.ApiConst.BASE_URL_GAME_POWER
import com.rkbapps.gdealz.network.api.GamePowerApi
import com.rkbapps.gdealz.util.hasNetwork
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object
NetworkModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(@ApplicationContext context: Context): OkHttpClient {
        val cacheSize = (5 * 1024 * 1024).toLong()
        val myCache = Cache(context.cacheDir, cacheSize)
        return OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .cache(myCache)
            // A release logs nothing of what the user does.
            .addInterceptor(
                HttpLoggingInterceptor().setLevel(
                    if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
                )
            )
            .addInterceptor {chain ->
                var request = chain.request()
                val hasNetwork = context.hasNetwork() == true
                val requestBuilder = request.newBuilder()
                    .header("User-Agent", "GameAccountManager/1.0 (${BuildConfig.APPLICATION_ID})")
                request = if (hasNetwork)
                    requestBuilder.header("Cache-Control", "public, max-age=" + 5).build()
                else
                    requestBuilder.header("Cache-Control", "public, only-if-cached, max-stale=" + 60 * 60 * 24 * 7).build()
                chain.proceed(request)
            }
            .build()
    }


    @Provides
    @Singleton
    fun provideGson(): Gson = GsonBuilder()
        .setLenient()
        .disableHtmlEscaping()
        .enableComplexMapKeySerialization()
        .serializeNulls()
        .create()

    @Provides
    @Singleton
    fun provideGamePowerApi(client: OkHttpClient):GamePowerApi{
        return Retrofit.Builder()
            .baseUrl(BASE_URL_GAME_POWER)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(GamePowerApi::class.java)
    }


}