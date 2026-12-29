package com.rkbapps.gdealz.worker.claim

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.rkbapps.gdealz.connect.GiveawayClaimer
import com.rkbapps.gdealz.db.dao.GiveawaysDao
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Claims one giveaway the user said yes to. */
@HiltWorker
class ClaimWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val dao: GiveawaysDao,
    private val claimer: GiveawayClaimer,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val giveaway = dao.getGiveawayById(inputData.getInt(KEY_GIVEAWAY_ID, 0)) ?: return Result.success()
        return when {
            claimer.claim(giveaway) -> Result.success()
            runAttemptCount < MAX_RETRIES -> Result.retry()
            else -> Result.failure()
        }
    }

    companion object {
        private const val KEY_GIVEAWAY_ID = "giveaway_id"
        private const val MAX_RETRIES = 3

        fun enqueue(context: Context, giveawayId: Int) {
            val request = OneTimeWorkRequestBuilder<ClaimWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(workDataOf(KEY_GIVEAWAY_ID to giveawayId))
                .build()
            // KEEP, so tapping twice does not claim twice.
            WorkManager.getInstance(context)
                .enqueueUniqueWork("claim_$giveawayId", ExistingWorkPolicy.KEEP, request)
        }
    }
}
