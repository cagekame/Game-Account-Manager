package com.rkbapps.gdealz.worker.notification

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.rkbapps.gdealz.worker.claim.ClaimWorker

/** The Claim and Ignore buttons of a giveaway notification. Not exported: only this app can call it. */
class GiveawayActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val giveawayId = intent.getIntExtra(EXTRA_GIVEAWAY_ID, 0)
        if (giveawayId == 0) return
        // Ignoring needs nothing more: a giveaway is only ever announced once.
        if (intent.action == ACTION_CLAIM) ClaimWorker.enqueue(context, giveawayId)
        NotificationManagerCompat.from(context)
            .cancel(NotificationWorkerRepository.NOTIFICATION_TAG, giveawayId)
    }

    companion object {
        const val ACTION_CLAIM = "com.rkbapps.gdealz.action.CLAIM"
        const val ACTION_IGNORE = "com.rkbapps.gdealz.action.IGNORE"
        private const val EXTRA_GIVEAWAY_ID = "giveaway_id"

        fun pendingIntent(context: Context, action: String, giveawayId: Int): PendingIntent =
            PendingIntent.getBroadcast(
                context, giveawayId,
                Intent(context, GiveawayActionReceiver::class.java)
                    .setAction(action)
                    .putExtra(EXTRA_GIVEAWAY_ID, giveawayId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
    }
}
