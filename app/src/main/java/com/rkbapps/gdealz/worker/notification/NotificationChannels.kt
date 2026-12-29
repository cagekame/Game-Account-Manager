package com.rkbapps.gdealz.worker.notification

import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import com.rkbapps.gdealz.R

/**
 * The channel free games are announced on.
 *
 * The in-app filters decide whether a notification is posted at all; the channel is the user's
 * system-level override on top of that.
 */
object NotificationChannels {

    const val GROUP_ID = "giveaways"

    const val GAME_CHANNEL_ID = "giveaway_game_channel_id"

    /** Earlier versions also announced DLC and other content. */
    private val RETIRED_CHANNEL_IDS = listOf("giveaway_dlc_channel_id", "giveaway_other_channel_id")

    /** The single channel used before notifications were split by type. */
    const val LEGACY_CHANNEL_ID = "giveaway_channel_id"

    /**
     * Creates the channel up front, so it is visible in system settings before the first
     * notification fires. Creating an existing channel is a no-op, so this is safe on every launch.
     */
    fun createGiveawayChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = NotificationManagerCompat.from(context)

        manager.createNotificationChannelGroup(
            NotificationChannelGroup(GROUP_ID, context.getString(R.string.channel_group_giveaways))
        )

        manager.createNotificationChannel(
            NotificationChannel(
                GAME_CHANNEL_ID,
                context.getString(R.string.channel_free_games),
                NotificationManager.IMPORTANCE_HIGH
            ).apply { group = GROUP_ID }
        )
        RETIRED_CHANNEL_IDS.forEach(manager::deleteNotificationChannel)
    }

    /**
     * Whether the user had blocked the old single giveaway channel.
     *
     * Deleting a blocked channel would silently resume delivery they had turned off, so the caller
     * carries that choice over to the in-app master toggle instead.
     */
    fun wasLegacyChannelBlocked(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val existing = NotificationManagerCompat.from(context)
            .getNotificationChannel(LEGACY_CHANNEL_ID) ?: return false
        return existing.importance == NotificationManager.IMPORTANCE_NONE
    }

    fun deleteLegacyChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        NotificationManagerCompat.from(context).deleteNotificationChannel(LEGACY_CHANNEL_ID)
    }
}
