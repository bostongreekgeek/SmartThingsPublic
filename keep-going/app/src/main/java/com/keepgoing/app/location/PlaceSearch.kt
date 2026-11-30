package com.keepgoing.app.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.keepgoing.app.data.Place
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/** Place lookup using the platform Geocoder (no API key needed) and the fused location provider. */
class PlaceSearch(private val context: Context) {

    private val geocoder by lazy { Geocoder(context, Locale.getDefault()) }

    val isAvailable: Boolean get() = Geocoder.isPresent()

    suspend fun search(query: String, nearLat: Double? = null, nearLng: Double? = null): List<Place> {
        if (query.isBlank() || !isAvailable) return emptyList()
        // Prefer results around the current map position, then fall back to a global search.
        val nearby = if (nearLat != null && nearLng != null) {
            val d = 0.35
            fromName(query, nearLat - d, nearLng - d, nearLat + d, nearLng + d)
        } else emptyList()
        val results = nearby.ifEmpty { fromName(query, null, null, null, null) }
        return results.mapNotNull { it.toPlace(query) }.distinctBy { "%.5f,%.5f".format(it.lat, it.lng) }
    }

    suspend fun reverse(lat: Double, lng: Double): Place? {
        if (!isAvailable) return null
        val list: List<Address> = withTimeoutOrNull(6000) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(lat, lng, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) { cont.resume(addresses) }
                        override fun onError(errorMessage: String?) { cont.resume(emptyList()) }
                    })
                }
            } else {
                withContext(Dispatchers.IO) {
                    @Suppress("DEPRECATION")
                    runCatching { geocoder.getFromLocation(lat, lng, 1) }.getOrNull().orEmpty()
                }
            }
        }.orEmpty()
        val a = list.firstOrNull() ?: return null
        return Place(name = a.shortName(), address = a.fullLine(), lat = lat, lng = lng)
    }

    @SuppressLint("MissingPermission")
    suspend fun currentLocation(): Pair<Double, Double>? = runCatching {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val cts = CancellationTokenSource()
        val loc = withTimeoutOrNull(10_000) {
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
        } ?: client.lastLocation.await()
        loc?.let { it.latitude to it.longitude }
    }.getOrNull()

    private suspend fun fromName(
        q: String, llLat: Double?, llLng: Double?, urLat: Double?, urLng: Double?,
    ): List<Address> = withTimeoutOrNull(8000) {
        val bounded = llLat != null && llLng != null && urLat != null && urLng != null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                val listener = object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) { cont.resume(addresses) }
                    override fun onError(errorMessage: String?) { cont.resume(emptyList()) }
                }
                if (bounded) geocoder.getFromLocationName(q, 8, llLat!!, llLng!!, urLat!!, urLng!!, listener)
                else geocoder.getFromLocationName(q, 8, listener)
            }
        } else {
            withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                runCatching {
                    if (bounded) geocoder.getFromLocationName(q, 8, llLat!!, llLng!!, urLat!!, urLng!!)
                    else geocoder.getFromLocationName(q, 8)
                }.getOrNull().orEmpty()
            }
        }
    }.orEmpty()

    private fun Address.toPlace(query: String): Place? {
        if (!hasLatitude() || !hasLongitude()) return null
        val name = featureName?.takeIf { it.isNotBlank() && !it.matches(Regex("^\\d+[A-Za-z]?$")) }
            ?: shortName().ifBlank { query }
        return Place(name = name, address = fullLine(), lat = latitude, lng = longitude)
    }
}

internal fun Address.fullLine(): String =
    (0..maxAddressLineIndex).mapNotNull { getAddressLine(it) }.joinToString(", ")
        .ifBlank { listOfNotNull(thoroughfare, locality, adminArea, countryName).joinToString(", ") }

internal fun Address.shortName(): String {
    val street = listOfNotNull(subThoroughfare, thoroughfare).joinToString(" ")
    return when {
        street.isNotBlank() -> street
        !locality.isNullOrBlank() -> locality
        !subAdminArea.isNullOrBlank() -> subAdminArea
        else -> fullLine().substringBefore(",")
    }
}
