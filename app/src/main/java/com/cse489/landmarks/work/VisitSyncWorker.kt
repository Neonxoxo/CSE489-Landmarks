package com.cse489.landmarks.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.cse489.landmarks.App
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

private const val MAX_ATTEMPTS = 40

/**
 * Submits queued visits and polls their jobs in the background.
 * WorkManager keeps it alive across app restarts and runs it only when the network is connected.
 */
class VisitSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repo = (applicationContext as App).repo
        return try {
            if (repo.syncVisits()) Result.success() else retryOrGiveUp()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            retryOrGiveUp()
        }
    }

    private fun retryOrGiveUp(): Result =
        if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()

    companion object {
        private const val WORK_NAME = "visit-sync"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<VisitSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()
            // KEEP: a sync already running or waiting will pick up new visits too.
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
