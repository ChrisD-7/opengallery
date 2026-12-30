package com.chris.metwallpaper.data

import android.content.Context
import android.content.SharedPreferences
import com.chris.metwallpaper.R
import com.chris.metwallpaper.model.ArtSource
import com.chris.metwallpaper.model.Artwork
import com.chris.metwallpaper.model.RotationOrder
import com.chris.metwallpaper.model.WallpaperTarget
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.random.Random

class ArtworkRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val customCatalogFile = File(appContext.filesDir, "user_catalog.json")

    fun loadCatalog(): List<Artwork> {
        cachedCatalog?.let { return it }
        val jsonText = if (customCatalogFile.exists() && customCatalogFile.length() > 10L) {
            customCatalogFile.readText(Charsets.UTF_8)
        } else {
            appContext.resources.openRawResource(R.raw.catalog)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        }
        val items = parseCatalogJson(jsonText)
        cachedCatalog = items
        return items
    }

    fun saveCustomCatalog(items: List<Artwork>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("source", item.source)
                    put("sourceLabel", item.sourceLabel)
                    put("title", item.title)
                    put("artist", item.artist)
                    put("date", item.date)
                    put("medium", item.medium)
                    put("imageUrl", item.imageUrl)
                    put("fullImageUrl", item.fullImageUrl)
                    put("objectURL", item.objectURL)
                    put("width", item.width)
                    put("height", item.height)
                }
            )
        }
        customCatalogFile.writeText(array.toString(), Charsets.UTF_8)
        cachedCatalog = items
        currentIndex = 0
    }

    fun clearCachedImages(): Int {
        var deleted = 0
        deleted += deleteDirectoryContents(File(appContext.cacheDir, "wallpapers"))
        deleted += deleteDirectoryContents(File(appContext.cacheDir, "image_cache"))
        return deleted
    }

    fun resetToStarterCatalog(): Int {
        if (customCatalogFile.exists()) {
            customCatalogFile.delete()
        }
        val deleted = clearCachedImages()
        cachedCatalog = null
        currentIndex = 0
        return deleted
    }

    var preferredQuery: String
        get() = prefs.getString(KEY_QUERY, "Renaissance") ?: "Renaissance"
        set(value) = prefs.edit().putString(KEY_QUERY, value).apply()

    var enabledSources: Set<ArtSource>
        get() {
            val raw = prefs.getStringSet(KEY_SOURCES, null) ?: return ArtSource.entries.toSet()
            return raw.mapNotNull { ArtSource.fromId(it) }.toSet().ifEmpty { ArtSource.entries.toSet() }
        }
        set(value) = prefs.edit().putStringSet(KEY_SOURCES, value.map { it.id }.toSet()).apply()

    var autoRotateEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_ROTATE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_ROTATE, value).apply()

    var intervalMinutes: Long
        get() = prefs.getLong(KEY_INTERVAL_MINUTES, 60L).coerceAtLeast(15L)
        set(value) = prefs.edit().putLong(KEY_INTERVAL_MINUTES, value.coerceAtLeast(15L)).apply()

    var target: WallpaperTarget
        get() = WallpaperTarget.fromKey(prefs.getString(KEY_TARGET, WallpaperTarget.BOTH.key))
        set(value) = prefs.edit().putString(KEY_TARGET, value.key).apply()

    var order: RotationOrder
        get() = RotationOrder.fromKey(prefs.getString(KEY_ORDER, RotationOrder.RANDOM.key))
        set(value) = prefs.edit().putString(KEY_ORDER, value.key).apply()

    var wifiOnly: Boolean
        get() = prefs.getBoolean(KEY_WIFI_ONLY, true)
        set(value) = prefs.edit().putBoolean(KEY_WIFI_ONLY, value).apply()

    var currentIndex: Int
        get() = prefs.getInt(KEY_CURRENT_INDEX, 0)
        set(value) = prefs.edit().putInt(KEY_CURRENT_INDEX, value).apply()

    var lastUpdatedMs: Long
        get() = prefs.getLong(KEY_LAST_UPDATED_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_UPDATED_MS, value).apply()

    companion object {
        private const val PREFS_NAME = "met_wallpaper_prefs"
        private const val KEY_QUERY = "preferred_query"
        private const val KEY_SOURCES = "enabled_sources"
        private const val KEY_AUTO_ROTATE = "auto_rotate_enabled"
        private const val KEY_INTERVAL_MINUTES = "interval_minutes"
        private const val KEY_TARGET = "wallpaper_target"
        private const val KEY_ORDER = "rotation_order"
        private const val KEY_WIFI_ONLY = "wifi_only"
        private const val KEY_CURRENT_INDEX = "current_index"
        private const val KEY_LAST_UPDATED_MS = "last_updated_ms"

        @Volatile
        private var cachedCatalog: List<Artwork>? = null

        fun deleteDirectoryContents(dir: File): Int {
            if (!dir.exists() || !dir.isDirectory) return 0
            var count = 0
            dir.listFiles()?.forEach { child ->
                if (child.isDirectory) {
                    count += deleteDirectoryContents(child)
                    child.delete()
                } else if (child.delete()) {
                    count++
                }
            }
            return count
        }

        fun parseCatalogJson(jsonText: String): List<Artwork> {
            val array = JSONArray(jsonText)
            return buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val id = obj.optString("id").ifBlank { obj.optInt("objectID", i).toString() }
                    val source = obj.optString("source", ArtSource.MET.id)
                    val sourceLabel = obj.optString(
                        "sourceLabel",
                        ArtSource.fromId(source)?.label ?: "The Met",
                    )
                    val imageUrl = obj.getString("imageUrl")
                    add(
                        Artwork(
                            id = id,
                            source = source,
                            sourceLabel = sourceLabel,
                            title = obj.getString("title"),
                            artist = obj.getString("artist"),
                            date = obj.optString("date", ""),
                            medium = obj.optString("medium", ""),
                            imageUrl = imageUrl,
                            fullImageUrl = obj.optString("fullImageUrl", imageUrl),
                            objectURL = obj.optString("objectURL", ""),
                            width = obj.optInt("width", 0),
                            height = obj.optInt("height", 0),
                        )
                    )
                }
            }
        }

        fun interleaveArtworks(buckets: List<List<Artwork>>, limit: Int): List<Artwork> {
            val out = mutableListOf<Artwork>()
            val seen = HashSet<Pair<String, String>>()
            var idx = 0
            while (out.size < limit) {
                var progressed = false
                for (bucket in buckets) {
                    if (idx < bucket.size) {
                        val item = bucket[idx]
                        if (seen.add(item.source to item.id)) {
                            out.add(item)
                            if (out.size >= limit) break
                        }
                        progressed = true
                    }
                }
                if (!progressed) break
                idx++
            }
            return out
        }

        fun pickNextIndex(
            size: Int,
            currentIndex: Int,
            order: RotationOrder,
            random: Random = Random.Default,
        ): Int {
            if (size <= 1) return 0
            val safeCurrent = currentIndex.coerceIn(0, size - 1)
            return when (order) {
                RotationOrder.SEQUENTIAL -> (safeCurrent + 1) % size
                RotationOrder.RANDOM -> {
                    val candidate = random.nextInt(size - 1)
                    if (candidate >= safeCurrent) candidate + 1 else candidate
                }
            }
        }
    }
}
