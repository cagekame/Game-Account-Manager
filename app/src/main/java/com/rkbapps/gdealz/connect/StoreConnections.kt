package com.rkbapps.gdealz.connect

import android.webkit.CookieManager
import com.rkbapps.gdealz.db.PreferenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Which stores the user connected. Only the names are kept here; the sessions themselves live in
 * the WebView's cookie storage on this device, and passwords are never seen by the app.
 */
@Singleton
class StoreConnections @Inject constructor(private val preferences: PreferenceManager) {

    private val mutex = Mutex()

    val connected: Flow<Set<ConnectedStore>> =
        preferences.getStringPreference(PreferenceManager.CONNECTED_STORES).map { it.toStores() }

    val autoClaim: Flow<Boolean> =
        preferences.getBooleanPreference(PreferenceManager.IS_AUTO_CLAIM_ENABLED, true)

    suspend fun current(): Set<ConnectedStore> = connected.first()

    suspend fun isAutoClaimEnabled(): Boolean = autoClaim.first()

    suspend fun setAutoClaim(enabled: Boolean) =
        preferences.saveBooleanPreference(PreferenceManager.IS_AUTO_CLAIM_ENABLED, enabled)

    suspend fun isOnboardingDone(): Boolean =
        preferences.getBooleanPreference(PreferenceManager.IS_STORE_ONBOARDING_DONE, false).first()

    suspend fun setOnboardingDone() =
        preferences.saveBooleanPreference(PreferenceManager.IS_STORE_ONBOARDING_DONE, true)

    suspend fun markConnected(store: ConnectedStore) = mutex.withLock {
        save(current() + store)
        // A claim that failed for lack of a session deserves another try.
        preferences.saveStringPreference(PreferenceManager.ATTEMPTED_CLAIMS, "")
    }

    /** The session ran out: the store is shown as disconnected until the user signs in again. */
    suspend fun markSignedOut(store: ConnectedStore) = mutex.withLock { save(current() - store) }

    /** Forgets the store and deletes its session from this device. */
    suspend fun disconnect(store: ConnectedStore) = mutex.withLock {
        val left = current() - store
        save(left)
        withContext(Dispatchers.Main) {
            val cookies = CookieManager.getInstance()
            // With nothing left connected everything can go, which also covers cookies set on
            // paths or subdomains that cannot be listed one by one.
            if (left.isEmpty()) cookies.removeAllCookies(null) else expireCookies(cookies, store)
            cookies.flush()
        }
    }

    suspend fun attemptedClaims(): Set<Int> =
        preferences.getStringPreference(PreferenceManager.ATTEMPTED_CLAIMS).first()
            .orEmpty().split(',').mapNotNull { it.toIntOrNull() }.toSet()

    suspend fun rememberAttempt(giveawayId: Int) = mutex.withLock {
        val ids = (attemptedClaims() + giveawayId).toList().takeLast(MAX_ATTEMPTS)
        preferences.saveStringPreference(PreferenceManager.ATTEMPTED_CLAIMS, ids.joinToString(","))
    }

    private fun expireCookies(cookies: CookieManager, store: ConnectedStore) {
        val hosts = store.domains.flatMap { domain -> SUBDOMAINS.map { "$it$domain" } }
        hosts.forEach { host ->
            val url = "https://$host/"
            val names = cookies.getCookie(url)?.split(';')?.map { it.substringBefore('=').trim() }.orEmpty()
            names.filter { it.isNotEmpty() }.forEach { name ->
                val expired = "$name=; Max-Age=0; Path=/; Secure"
                cookies.setCookie(url, expired)
                cookies.setCookie(url, "$expired; Domain=$host")
                store.domains.filter { host.endsWith(it) }.forEach { cookies.setCookie(url, "$expired; Domain=$it") }
            }
        }
    }

    private suspend fun save(stores: Set<ConnectedStore>) =
        preferences.saveStringPreference(PreferenceManager.CONNECTED_STORES, stores.joinToString(",") { it.name })

    private fun String?.toStores(): Set<ConnectedStore> = orEmpty().split(',')
        .mapNotNull { name -> ConnectedStore.entries.firstOrNull { it.name == name } }.toSet()

    private companion object {
        const val MAX_ATTEMPTS = 200
        val SUBDOMAINS = listOf("", "www.", "store.", "login.", "help.", "checkout.", "auth.", "accounts.", "luna.", "gaming.")
    }
}
