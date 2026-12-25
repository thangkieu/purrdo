package com.thangkieu.tick.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Syncs while Purrdo is closed: shortly after a change, and about every half hour to pick up the other phones' changes. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val problem = DriveSync.run(applicationContext)
        return if (problem != null && ONCE in tags && runAttemptCount < 4) Result.retry() else Result.success()
    }

    companion object {
        private const val ONCE = "sync-soon"
        private const val REGULAR = "sync-regular"
        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** A few seconds after the last change, so a burst of edits goes up once. */
        fun soon(context: Context) {
            val work = OneTimeWorkRequestBuilder<SyncWorker>().addTag(ONCE).setConstraints(online).setInitialDelay(5, TimeUnit.SECONDS).build()
            WorkManager.getInstance(context).enqueueUniqueWork(ONCE, ExistingWorkPolicy.REPLACE, work)
        }

        fun keepGoing(context: Context) {
            val work = PeriodicWorkRequestBuilder<SyncWorker>(30, TimeUnit.MINUTES).setConstraints(online).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(REGULAR, ExistingPeriodicWorkPolicy.KEEP, work)
        }

        fun stop(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(ONCE)
            WorkManager.getInstance(context).cancelUniqueWork(REGULAR)
        }
    }
}
