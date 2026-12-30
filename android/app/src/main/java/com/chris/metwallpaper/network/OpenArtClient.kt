package com.chris.metwallpaper.network

import com.chris.metwallpaper.data.ArtworkRepository
import com.chris.metwallpaper.model.ArtSource
import com.chris.metwallpaper.model.Artwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object OpenArtClient {

    private const val TIMEOUT_MS = 14_000

    suspend fun curate(
        query: String,
        sources: Set<ArtSource>,
        maxResults: Int = 24,
    ): List<Artwork> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim().ifEmpty { "Renaissance" }
        val activeSources = sources.ifEmpty { ArtSource.entries.toSet() }
        val perSource = (maxResults / activeSources.size).coerceAtLeast(4)

        val buckets = coroutineScope {
            activeSources.map { src ->
                async {
                    runCatching {
                        when (src) {
                            ArtSource.MET -> fetchMet(cleanQuery, perSource)
                            ArtSource.CMA -> fetchCma(cleanQuery, perSource)
                            ArtSource.LOC -> fetchLoc(cleanQuery, perSource)
                            ArtSource.SMITHSONIAN -> fetchSmithsonian(cleanQuery, perSource)
                        }
                    }.getOrDefault(emptyList())
                }
            }.map { it.await() }
        }

        ArtworkRepository.interleaveArtworks(buckets, maxResults)
    }

    private fun fetchMet(query: String, limit: Int): List<Artwork> {
        val enc = URLEncoder.encode(query, "UTF-8")
        val searchJson = getJson(
            "https://collectionapi.metmuseum.org/public/collection/v1.1/search?q=$enc&hasImages=true&limit=15"
        ) ?: return emptyList()
        val ids = searchJson.optJSONArray("objectIDs") ?: return emptyList()

        val out = mutableListOf<Artwork>()
        for (i in 0 until minOf(ids.length(), 10)) {
            if (out.size >= limit) break
            val oid = ids.optInt(i, -1)
            if (oid <= 0) continue
            val obj = getJson("https://collectionapi.metmuseum.org/public/collection/v1/objects/$oid")
                ?: continue
            if (!obj.optBoolean("isPublicDomain", false)) continue
            val small = obj.optString("primaryImageSmall", "").trim()
            val full = obj.optString("primaryImage", "").trim()
            if (small.isEmpty() || full.isEmpty()) continue
            out.add(
                Artwork(
                    id = oid.toString(),
                    source = ArtSource.MET.id,
                    sourceLabel = ArtSource.MET.label,
                    title = obj.optString("title", "Untitled").ifBlank { "Untitled" },
                    artist = obj.optString("artistDisplayName", "The Met").ifBlank { "The Met" },
                    date = obj.optString("objectDate", ""),
                    medium = obj.optString("medium", ""),
                    imageUrl = small,
                    fullImageUrl = full,
                    objectURL = obj.optString("objectURL", ""),
                    width = 0,
                    height = 0,
                )
            )
        }
        return out
    }

    private fun fetchCma(query: String, limit: Int): List<Artwork> {
        val enc = URLEncoder.encode(query, "UTF-8")
        val json = getJson(
            "https://openaccess-api.clevelandart.org/api/artworks/?q=$enc&cc0=1&has_image=1&limit=15"
        ) ?: return emptyList()
        val data = json.optJSONArray("data") ?: return emptyList()

        val out = mutableListOf<Artwork>()
        for (i in 0 until data.length()) {
            if (out.size >= limit) break
            val item = data.optJSONObject(i) ?: continue
            val images = item.optJSONObject("images") ?: continue
            val web = images.optJSONObject("web") ?: continue
            val prt = images.optJSONObject("print")
            val webUrl = web.optString("url", "").trim()
            if (webUrl.isEmpty()) continue
            val fullUrl = prt?.optString("url", "")?.trim()?.ifEmpty { webUrl } ?: webUrl
            val w = web.optInt("width", 0)
            val h = web.optInt("height", 0)
            if (w > 0 && h > 0 && h * 1.15 < w) continue // prefer portrait/square for phones

            val creators = item.optJSONArray("creators")
            val rawArtist = creators?.optJSONObject(0)?.optString("description", "") ?: ""
            val artist = rawArtist.substringBefore("(").trim().ifEmpty { "Cleveland Museum of Art" }

            out.add(
                Artwork(
                    id = item.optInt("id", i).toString(),
                    source = ArtSource.CMA.id,
                    sourceLabel = ArtSource.CMA.label,
                    title = item.optString("title", "Untitled").ifBlank { "Untitled" },
                    artist = artist,
                    date = item.optString("creation_date", ""),
                    medium = item.optString("technique", ""),
                    imageUrl = webUrl,
                    fullImageUrl = fullUrl,
                    objectURL = item.optString("url", ""),
                    width = w,
                    height = h,
                )
            )
        }
        return out
    }

    private fun fetchLoc(query: String, limit: Int): List<Artwork> {
        val enc = URLEncoder.encode(query, "UTF-8")
        val json = getJson(
            "https://www.loc.gov/pictures/search/?q=$enc&fo=json&c=12"
        ) ?: return emptyList()
        val results = json.optJSONArray("results") ?: return emptyList()

        val out = mutableListOf<Artwork>()
        for (i in 0 until results.length()) {
            if (out.size >= limit) break
            val item = results.optJSONObject(i) ?: continue
            val img = item.optJSONObject("image") ?: continue
            val thumb = img.optString("full", "").trim()
            if (thumb.isEmpty() || !thumb.contains("tile.loc.gov")) continue
            val highUrl = thumb.replace("_150px.jpg", "r.jpg")
            val links = item.optJSONObject("links")

            out.add(
                Artwork(
                    id = item.optString("pk", i.toString()),
                    source = ArtSource.LOC.id,
                    sourceLabel = ArtSource.LOC.label,
                    title = item.optString("title", "Untitled").ifBlank { "Untitled" },
                    artist = item.optString("creator", "Library of Congress")
                        .takeUnless { it == "null" || it.isBlank() } ?: "Library of Congress",
                    date = item.optString("created_published_date", "")
                        .takeUnless { it == "null" } ?: "",
                    medium = "Archival Print / Drawing",
                    imageUrl = thumb,
                    fullImageUrl = highUrl,
                    objectURL = links?.optString("item", "") ?: "",
                    width = 0,
                    height = 0,
                )
            )
        }
        return out
    }

    private fun fetchSmithsonian(query: String, limit: Int): List<Artwork> {
        val enc = URLEncoder.encode("$query AND online_media_type:Images", "UTF-8")
        val json = getJson(
            "https://api.si.edu/openaccess/api/v1.0/search?q=$enc&api_key=DEMO_KEY&rows=12"
        ) ?: return emptyList()
        val rows = json.optJSONObject("response")?.optJSONArray("rows") ?: return emptyList()

        val out = mutableListOf<Artwork>()
        for (i in 0 until rows.length()) {
            if (out.size >= limit) break
            val row = rows.optJSONObject(i) ?: continue
            val dnr = row.optJSONObject("content")
                ?.optJSONObject("descriptiveNonRepeating") ?: continue
            val media = dnr.optJSONObject("online_media")?.optJSONArray("media") ?: continue

            var chosen: JSONObject? = null
            for (mIdx in 0 until media.length()) {
                val m = media.optJSONObject(mIdx) ?: continue
                val access = m.optJSONObject("usage")?.optString("access", "")
                if (access == "CC0" && m.optString("content", "").isNotBlank()) {
                    chosen = m
                    break
                }
            }
            if (chosen == null) continue

            val imgUrl = chosen.optString("content", "").trim()
            val w = chosen.optInt("width", 0)
            val h = chosen.optInt("height", 0)
            if (w > 0 && h > 0 && h * 1.15 < w) continue

            val freetext = row.optJSONObject("content")?.optJSONObject("freetext")
            val artist = freetext?.optJSONArray("name")
                ?.optJSONObject(0)?.optString("content", "")
                ?.ifBlank { "Smithsonian Institution" } ?: "Smithsonian Institution"
            val date = freetext?.optJSONArray("date")
                ?.optJSONObject(0)?.optString("content", "") ?: ""

            out.add(
                Artwork(
                    id = row.optString("id", i.toString()),
                    source = ArtSource.SMITHSONIAN.id,
                    sourceLabel = ArtSource.SMITHSONIAN.label,
                    title = row.optString("title", "Untitled").ifBlank { "Untitled" },
                    artist = artist,
                    date = date,
                    medium = "",
                    imageUrl = imgUrl,
                    fullImageUrl = imgUrl,
                    objectURL = dnr.optString("record_link", ""),
                    width = w,
                    height = h,
                )
            )
        }
        return out
    }

    private fun getJson(urlStr: String): JSONObject? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "OpenGalleryAndroid/1.0")
        }
        return try {
            if (conn.responseCode !in 200..299) return null
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }
}
