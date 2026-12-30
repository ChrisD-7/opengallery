package com.chris.metwallpaper.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.chris.metwallpaper.data.ArtworkRepository
import com.chris.metwallpaper.wallpaper.WallpaperApplier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

class WallpaperRotateWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val repo = ArtworkRepository(applicationContext)
        val catalog = repo.loadCatalog()
        if (catalog.isEmpty()) {
            return@withContext Result.failure()
        }

        val requestedIndex = inputData.getInt(KEY_TARGET_INDEX, -1)
        val nextIndex = if (requestedIndex in catalog.indices) {
            requestedIndex
        } else {
            ArtworkRepository.pickNextIndex(
                size = catalog.size,
                currentIndex = repo.currentIndex,
                order = repo.order,
            )
        }

        val artwork = catalog[nextIndex]
        return@withContext try {
            WallpaperApplier.applyArtwork(applicationContext, artwork, repo.target)
            repo.currentIndex = nextIndex
            repo.lastUpdatedMs = System.currentTimeMillis()
            Result.success(workDataOf(KEY_APPLIED_INDEX to nextIndex))
        } catch (_: IOException) {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        } catch (_: Exception) {
            Result.failure()
        }
    }

    companion object {
        const val KEY_TARGET_INDEX = "target_index"
        const val KEY_APPLIED_INDEX = "applied_index"
    }
}
