package com.chris.metwallpaper

import com.chris.metwallpaper.data.ArtworkRepository
import com.chris.metwallpaper.model.Artwork
import com.chris.metwallpaper.model.RotationOrder
import com.chris.metwallpaper.wallpaper.BitmapCropper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import kotlin.random.Random

class WallpaperLogicTest {

    @Test
    fun sequentialRotationWrapsAround() {
        assertEquals(1, ArtworkRepository.pickNextIndex(5, 0, RotationOrder.SEQUENTIAL))
        assertEquals(0, ArtworkRepository.pickNextIndex(5, 4, RotationOrder.SEQUENTIAL))
    }

    @Test
    fun randomRotationNeverRepeatsWhenSizeGreaterThanOne() {
        val rng = Random(42)
        repeat(50) { current ->
            val idx = current % 6
            val next = ArtworkRepository.pickNextIndex(6, idx, RotationOrder.RANDOM, rng)
            assertNotEquals(idx, next)
        }
    }

    @Test
    fun computeInSampleSizeScalesDownLargeImages() {
        assertEquals(1, BitmapCropper.computeInSampleSize(1080, 1920, 1080, 1920))
        assertEquals(2, BitmapCropper.computeInSampleSize(2400, 4000, 1080, 1920))
    }

    @Test
    fun interleaveBalancesSourcesAndDeduplicates() {
        val a1 = Artwork("1", "met", "The Met", "T1", "A1", "", "", "u1", "u1", "", 100, 200)
        val a2 = Artwork("2", "met", "The Met", "T2", "A2", "", "", "u2", "u2", "", 100, 200)
        val b1 = Artwork("1", "cma", "Cleveland", "T3", "A3", "", "", "u3", "u3", "", 100, 200)
        val out = ArtworkRepository.interleaveArtworks(listOf(listOf(a1, a2, a1), listOf(b1)), 4)
        assertEquals(listOf("met:1", "cma:1", "met:2"), out.map { "${it.source}:${it.id}" })
    }

    @Test
    fun deleteDirectoryContentsRemovesCachedImages() {
        val dir = Files.createTempDirectory("og_cache_test").toFile()
        try {
            val f1 = dir.resolve("met_1.jpg").apply { writeText("img1") }
            val sub = dir.resolve("nested").apply { mkdirs() }
            val f2 = sub.resolve("cma_2.jpg").apply { writeText("img2") }
            val deleted = ArtworkRepository.deleteDirectoryContents(dir)
            assertEquals(2, deleted)
            assertTrue(!f1.exists() && !f2.exists())
            assertTrue(dir.listFiles().isNullOrEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }
}
