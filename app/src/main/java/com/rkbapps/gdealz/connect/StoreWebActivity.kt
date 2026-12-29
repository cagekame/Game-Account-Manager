package com.rkbapps.gdealz.connect

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.rkbapps.gdealz.R
import com.rkbapps.gdealz.activity.MainActivity
import com.rkbapps.gdealz.models.Giveaway
import com.rkbapps.gdealz.worker.notification.NotificationWorker
import com.rkbapps.gdealz.worker.notification.NotificationWorkerRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * A store's own page, for signing in or for confirming a claim.
 *
 * Nothing is injected into the page and nothing is read from it: what the user types goes to the
 * store alone. The address is always on screen so they can see whose page it is.
 */
@AndroidEntryPoint
class StoreWebActivity : ComponentActivity() {

    @Inject lateinit var connections: StoreConnections
    @Inject lateinit var client: StoreClient
    @Inject lateinit var library: StoreLibrary

    private lateinit var webView: WebView
    private lateinit var address: TextView
    private lateinit var doneButton: Button
    private lateinit var store: ConnectedStore
    private var giveawayId = 0
    private var isCheckingLogin = false
    private var hasRenewedSession = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val requested = ConnectedStore.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_STORE) }
        val url = intent.getStringExtra(EXTRA_URL) ?: requested?.loginUrl
        if (requested == null || url == null || !requested.owns(url)) {
            finish()
            return
        }
        store = requested
        giveawayId = intent.getIntExtra(EXTRA_GIVEAWAY_ID, 0)
        if (giveawayId != 0) {
            NotificationManagerCompat.from(this)
                .cancel(NotificationWorkerRepository.NOTIFICATION_TAG, giveawayId)
        }

        setContentView(buildLayout())
        onBackPressedDispatcher.addCallback(this) {
            if (webView.canGoBack()) webView.goBack() else finish()
        }
        webView.loadUrl(url)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildLayout(): LinearLayout {
        val padding = (12 * resources.displayMetrics.density).toInt()
        address = TextView(this).apply { maxLines = 1 }
        doneButton = Button(this).apply {
            setText(if (giveawayId == 0) R.string.store_signed_in_button else R.string.done)
            setOnClickListener { if (giveawayId == 0) checkLogin(asked = true) else finishClaim() }
        }
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padding, 0, padding, 0)
            addView(address, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(doneButton, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        }
        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = httpsOnlyClient()
        }
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            // Epic's checkout sits in a frame from another of its domains.
            setAcceptThirdPartyCookies(webView, store == ConnectedStore.EPIC)
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(bar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(webView, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
                val area = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or
                        WindowInsetsCompat.Type.displayCutout() or
                        WindowInsetsCompat.Type.ime()
                )
                view.setPadding(area.left, area.top, area.right, area.bottom)
                WindowInsetsCompat.CONSUMED
            }
        }
    }

    private fun httpsOnlyClient() = object : WebViewClient() {
        // Only https. Links that would open a launcher or another app are ignored.
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            request.url.scheme != "https"

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) = showAddress(url)
        override fun onPageFinished(view: WebView, url: String) {
            if (giveawayId == 0 && couldBeSignedIn(url)) checkLogin(asked = false)
        }

        override fun onReceivedHttpError(
            view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse
        ) {
            // Epic refuses an order without a session in its shop, so that is renewed first. Its order
            // page is not documented either: refused again, the game's own page still works.
            val gamePage = intent.getStringExtra(EXTRA_FALLBACK_URL) ?: return
            if (!request.isForMainFrame || errorResponse.statusCode !in listOf(400, 401, 404)) return
            val order = intent.getStringExtra(EXTRA_URL)
            if (order != null && !hasRenewedSession) {
                hasRenewedSession = true
                view.loadUrl(store.signedInUrl(order))
            } else if (store.owns(gamePage)) {
                intent.removeExtra(EXTRA_FALLBACK_URL)
                view.loadUrl(gamePage)
            }
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) = showAddress(url)
    }

    private fun showAddress(url: String) {
        address.text = url.toUri().host.orEmpty()
    }

    /** Pages a store shows once signed in, so its sign-in pages are left alone while in use. */
    private fun couldBeSignedIn(url: String): Boolean {
        val page = url.toUri()
        val host = page.host.orEmpty()
        return when (store) {
            ConnectedStore.STEAM ->
                host == "store.steampowered.com" && !page.path.orEmpty().startsWith("/login")
            ConnectedStore.GOG -> host == "www.gog.com"
            ConnectedStore.LUNA -> LunaHosts.isLuna(host)
            ConnectedStore.EPIC -> host == "store.epicgames.com"
        }
    }

    /** [asked] is false when the check follows a page load, which then only speaks up on success. */
    private fun checkLogin(asked: Boolean) {
        if (isCheckingLogin) return
        isCheckingLogin = true
        doneButton.isEnabled = false
        CookieManager.getInstance().flush()
        lifecycleScope.launch {
            val signedIn = try {
                client.isSignedIn(store)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (asked) toast(getString(R.string.unable_to_connect))
                doneButton.isEnabled = true
                isCheckingLogin = false
                return@launch
            }
            // Epic may refuse to say, and then the user's word stands.
            if (signedIn == true || (asked && signedIn == null && store == ConnectedStore.EPIC)) {
                connections.markConnected(store)
                library.refresh(store)
                NotificationWorker.primeSeenGiveaways(applicationContext)
                toast(getString(R.string.store_connected, store.displayName))
                finish()
            } else {
                if (asked) toast(getString(R.string.store_not_signed_in, store.displayName))
                doneButton.isEnabled = true
                isCheckingLogin = false
            }
        }
    }

    private fun finishClaim() {
        toast(getString(R.string.claim_checking, store.displayName))
        // Opened from a notification there is no app screen underneath to go back to.
        if (isTaskRoot) startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    /**
     * Whether the claim worked is for the store to say, never for the user to declare. Runs after
     * the page is closed, however it was closed: a long library takes a while to read, and the game
     * leaves the list by itself once it is in there.
     */
    private fun checkClaimLater() {
        CookieManager.getInstance().flush()
        if (store.hasLibrary) {
            library.refreshAfterClaim(store)
        } else {
            // Luna says which offers were claimed whenever they are read again.
            NotificationWorker.primeSeenGiveaways(applicationContext)
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            if (isFinishing && giveawayId != 0) checkClaimLater()
            webView.destroy()
        }
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_STORE = "store"
        private const val EXTRA_URL = "url"
        private const val EXTRA_FALLBACK_URL = "fallback_url"
        private const val EXTRA_GIVEAWAY_ID = "giveaway_id"

        fun loginIntent(context: Context, store: ConnectedStore): Intent =
            Intent(context, StoreWebActivity::class.java)
                .putExtra(EXTRA_STORE, store.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun claimIntent(context: Context, store: ConnectedStore, giveaway: Giveaway): Intent =
            Intent(context, StoreWebActivity::class.java)
                .putExtra(EXTRA_STORE, store.name)
                .putExtra(EXTRA_URL, giveaway.openGiveaway)
                .putExtra(EXTRA_FALLBACK_URL, giveaway.openGiveawayUrl.takeIf { it != giveaway.openGiveaway })
                .putExtra(EXTRA_GIVEAWAY_ID, giveaway.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
