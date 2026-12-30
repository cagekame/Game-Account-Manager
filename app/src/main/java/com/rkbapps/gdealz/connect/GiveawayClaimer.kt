package com.rkbapps.gdealz.connect

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri
import com.rkbapps.gdealz.R
import com.rkbapps.gdealz.models.Giveaway
import javax.inject.Inject
import javax.inject.Singleton

/** Leads the user to where an offer is claimed. The claim itself is theirs, with the store's own button. */
@Singleton
class GiveawayClaimer @Inject constructor(
    private val connections: StoreConnections,
) {

    /** What the claim buttons inside the app do. */
    suspend fun open(context: Context, giveaway: Giveaway) {
        try {
            context.startActivity(claimPageIntent(context, giveaway))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.no_app_to_open_link, Toast.LENGTH_SHORT).show()
        }
    }

    /** The offer's page: inside the app when the user is signed in there, otherwise outside it. */
    suspend fun claimPageIntent(context: Context, giveaway: Giveaway): Intent {
        val connected = connections.current()
        val store = giveaway.sourceStore
        if (store != null && store in connected) {
            return StoreWebActivity.claimIntent(context, store, giveaway)
        }
        // Found through GamerPower, but on a store where the user is signed in here and not in the browser.
        val owner = ConnectedStore.ofUrl(giveaway.openGiveawayUrl)
        if (owner != null && owner in connected) return StoreWebActivity.claimIntent(context, owner, giveaway)
        return Intent(Intent.ACTION_VIEW, giveaway.claimUrl.toUri())
    }
}
