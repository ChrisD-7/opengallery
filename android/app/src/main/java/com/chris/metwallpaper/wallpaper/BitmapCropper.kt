package com.chris.metwallpaper.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.max

object BitmapCropper {

    fun computeInSampleSize(srcW: Int, srcH: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (srcH > reqH || srcW > reqW) {
            val halfH = srcH / 2
            val halfW = srcW / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    fun centerCropToScreen(source: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val safeW = targetW.coerceAtLeast(1)
        val safeH = targetH.coerceAtLeast(1)

        val scale = max(
            safeW.toFloat() / source.width.toFloat(),
            safeH.toFloat() / source.height.toFloat(),
        )
        val scaledW = source.width * scale
        val scaledH = source.height * scale
        val dx = (safeW - scaledW) / 2f
        val dy = (safeH - scaledH) / 2f

        val output = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return output
    }
}
