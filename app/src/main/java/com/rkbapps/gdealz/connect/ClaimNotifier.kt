package com.rkbapps.gdealz.connect

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.rkbapps.gdealz.R
import com.rkbapps.gdealz.models.Giveaway
import com.rkbapps.gdealz.worker.notification.NotificationChannels
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Tells the user how a claim went, and offers the next step when there is one. */
class ClaimNotifier @Inject constructor(@ApplicationContext private val context: Context) {

    fun notifyOutcome(giveaway: Giveaway, store: ConnectedStore, outcome: ClaimOutcome) {
        val text = when (outcome) {
            ClaimOutcome.CLAIMED -> context.getString(R.string.claim_done, store.displayName)
            ClaimOutcome.ALREADY_OWNED -> context.getString(R.string.claim_already_owned, store.displayName)
            ClaimOutcome.SIGN_IN_NEEDED -> context.getString(R.string.claim_sign_in, store.displayName)
            ClaimOutcome.NEEDS_USER -> context.getString(R.string.claim_needs_you, store.displayName)
        }
        val next = when (outcome) {
            ClaimOutcome.CLAIMED, ClaimOutcome.ALREADY_OWNED -> null
            ClaimOutcome.SIGN_IN_NEEDED -> StoreWebActivity.loginIntent(context, store)
            ClaimOutcome.NEEDS_USER -> StoreWebActivity.claimIntent(context, store, giveaway)
        }

        NotificationChannels.createGiveawayChannels(context)
        val notification = NotificationCompat.Builder(context, NotificationChannels.channelIdFor(giveaway.type))
            .setSmallIcon(R.drawable.console)
            .setContentTitle(giveaway.title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .apply {
                if (next != null) {
                    setContentIntent(
                        PendingIntent.getActivity(
                            context, giveaway.id, next,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    )
                }
            }
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        NotificationManagerCompat.from(context).notify(TAG, giveaway.id, notification)
    }

    private companion object {
        const val TAG = "claim"
    }
}
