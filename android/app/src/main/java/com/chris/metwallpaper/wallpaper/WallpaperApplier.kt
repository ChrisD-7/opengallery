package com.chris.metwallpaper.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.BitmapFactory
import com.chris.metwallpaper.model.Artwork
import com.chris.metwallpaper.model.WallpaperTarget
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object WallpaperApplier {

    private const val MAX_CACHED_FILES = 15
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 25_000

    fun applyArtwork(context: Context, artwork: Artwork, target: WallpaperTarget) {
        val cacheFile = ensureCachedFile(context, artwork)

        val metrics = context.resources.displayMetrics
        val targetW = metrics.widthPixels.coerceAtLeast(1080)
        val targetH = metrics.heightPixels.coerceAtLeast(1920)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(cacheFile.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            cacheFile.delete()
            throw IOException("Corrupt or unreadable image for ${artwork.source}:${artwork.id}")
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = BitmapCropper.computeInSampleSize(
                bounds.outWidth,
                bounds.outHeight,
                targetW,
                targetH,
            )
        }
        val decoded = BitmapFactory.decodeFile(cacheFile.absolutePath, decodeOpts)
            ?: throw IOException("Failed to decode bitmap for ${artwork.source}:${artwork.id}")

        val cropped = try {
            BitmapCropper.centerCropToScreen(decoded, targetW, targetH)
        } finally {
            if (!decoded.isRecycled) decoded.recycle()
        }

        try {
            val wallpaperManager = WallpaperManager.getInstance(context.applicationContext)
            val flags = when (target) {
                WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
            }
            wallpaperManager.setBitmap(cropped, null, true, flags)
        } finally {
            if (!cropped.isRecycled) cropped.recycle()
        }
    }

    private fun ensureCachedFile(context: Context, artwork: Artwork): File {
        val dir = File(context.cacheDir, "wallpapers").apply { mkdirs() }
        val safeKey = "${artwork.source}_${artwork.id}".replace(Regex("[^A-Za-z0-9_-]"), "_").take(64)
        val targetFile = File(dir, "$safeKey.jpg")
        if (targetFile.exists() && targetFile.length() > 1024L) {
            targetFile.setLastModified(System.currentTimeMillis())
            return targetFile
        }

        val tmpFile = File(dir, ".$safeKey.tmp")
        val urls = listOf(artwork.fullImageUrl, artwork.imageUrl).distinct().filter { it.isNotBlank() }

        var lastError: IOException? = null
        for (urlStr in urls) {
            try {
                downloadToFile(urlStr, tmpFile)
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
                pruneCache(dir)
                return targetFile
            } catch (e: IOException) {
                lastError = e
                tmpFile.delete()
            }
        }
        throw lastError ?: IOException("No valid image URL for ${artwork.source}:${artwork.id}")
    }

    private fun downloadToFile(urlStr: String, dest: File) {
        var currentUrl = urlStr
        for (redirect in 0 until 5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "MetRenaissanceAndroid/1.0")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")
                        ?: throw IOException("Redirect $code without Location")
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    continue
                }
                if (code !in 200..299) {
                    throw IOException("HTTP $code downloading $currentUrl")
                }
                conn.inputStream.use { input ->
                    dest.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                if (dest.length() < 1024L) {
                    throw IOException("Downloaded file too small (${dest.length()} bytes)")
                }
                return
            } finally {
                conn.disconnect()
            }
        }
        throw IOException("Too many redirects for $urlStr")
    }

    private fun pruneCache(dir: File) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".jpg") } ?: return
        if (files.size <= MAX_CACHED_FILES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_CACHED_FILES)
            .forEach { it.delete() }
    }
}
