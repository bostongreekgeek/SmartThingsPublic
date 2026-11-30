package com.keepgoing.app.location

import com.keepgoing.app.data.Place
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder

/**
 * Turns text shared from the Google Maps app ("Share place") into a [Place].
 *
 * Google Maps shares something like:
 *   "Blue Bottle Coffee\n1 Ferry Building, San Francisco, CA 94111\nhttps://maps.app.goo.gl/abc"
 * The short link is followed to the full maps URL, which contains the coordinates.
 */
class MapsLinkResolver(private val search: PlaceSearch) {

    data class Shared(val place: Place?, val title: String, val body: String)

    fun looksLikeMaps(text: String): Boolean =
        MAPS_URL.containsMatchIn(text)

    suspend fun resolve(text: String): Shared {
        val url = URL_REGEX.find(text)?.value
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("http") }
        var name = lines.firstOrNull().orEmpty()
        val address = lines.drop(1).joinToString(", ")

        var coords: Pair<Double, Double>? = null
        if (url != null) {
            val expanded = withContext(Dispatchers.IO) { runCatching { expand(url) }.getOrDefault(url) }
            coords = parseCoords(expanded)
            if (name.isBlank()) name = parsePlaceName(expanded).orEmpty()
        }
        if (coords == null) {
            val query = listOf(name, address).filter { it.isNotBlank() }.joinToString(", ")
            search.search(query).firstOrNull()?.let { coords = it.lat to it.lng }
        }
        val place = coords?.let { (lat, lng) ->
            val reversed = if (name.isBlank() || address.isBlank()) search.reverse(lat, lng) else null
            Place(
                name = name.ifBlank { reversed?.name ?: "Shared place" },
                address = address.ifBlank { reversed?.address.orEmpty() },
                lat = lat, lng = lng,
            )
        }
        return Shared(place, name, address)
    }

    private fun expand(start: String): String {
        var current = start
        repeat(6) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) KeepGoing")
            }
            try {
                val code = conn.responseCode
                val loc = conn.getHeaderField("Location")
                if (code in 300..399 && loc != null) {
                    current = URL(URL(current), loc).toString()
                    if (parseCoords(current) != null) return current
                } else {
                    return current
                }
            } finally {
                conn.disconnect()
            }
        }
        return current
    }

    companion object {
        private val URL_REGEX = Regex("https?://\\S+")
        private val MAPS_URL = Regex("https?://(maps\\.app\\.goo\\.gl|goo\\.gl/maps|(www\\.)?google\\.[a-z.]+/maps|maps\\.google\\.[a-z.]+)\\S*")
        private val PRECISE = Regex("!3d(-?\\d+\\.\\d+)!4d(-?\\d+\\.\\d+)")
        private val AT = Regex("@(-?\\d+\\.\\d+),(-?\\d+\\.\\d+)")
        private val QUERY = Regex("[?&](?:q|ll|query|destination|center)=(-?\\d+\\.\\d+)(?:,|%2C)(-?\\d+\\.\\d+)")

        fun parseCoords(url: String): Pair<Double, Double>? {
            for (r in listOf(PRECISE, AT, QUERY)) {
                val m = r.find(url) ?: continue
                val lat = m.groupValues[1].toDoubleOrNull() ?: continue
                val lng = m.groupValues[2].toDoubleOrNull() ?: continue
                if (lat in -90.0..90.0 && lng in -180.0..180.0) return lat to lng
            }
            return null
        }

        fun parsePlaceName(url: String): String? {
            val seg = Regex("/maps/place/([^/@?]+)").find(url)?.groupValues?.get(1) ?: return null
            return runCatching { URLDecoder.decode(seg, "UTF-8") }.getOrNull()?.replace('+', ' ')
        }
    }
}
