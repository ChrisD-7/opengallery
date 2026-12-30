package com.chris.metwallpaper.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.chris.metwallpaper.data.ArtworkRepository
import java.util.UUID
import java.util.concurrent.TimeUnit

object WallpaperScheduler {

    private const val UNIQUE_PERIODIC_NAME = "met_wallpaper_rotation"

    fun syncPeriodicSchedule(context: Context, repo: ArtworkRepository) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!repo.autoRotateEnabled) {
            wm.cancelUniqueWork(UNIQUE_PERIODIC_NAME)
            return
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (repo.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            )
            .build()

        val request = PeriodicWorkRequestBuilder<WallpaperRotateWorker>(
            repo.intervalMinutes.coerceAtLeast(15L),
            TimeUnit.MINUTES,
        )
            .setConstraints(constraints)
            .build()

        wm.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun rotateNow(context: Context, specificIndex: Int? = null): UUID {
        val wm = WorkManager.getInstance(context.applicationContext)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<WallpaperRotateWorker>()
            .setConstraints(constraints)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .apply {
                if (specificIndex != null) {
                    setInputData(workDataOf(WallpaperRotateWorker.KEY_TARGET_INDEX to specificIndex))
                }
            }
            .build()

        wm.enqueue(request)
        return request.id
    }
}
