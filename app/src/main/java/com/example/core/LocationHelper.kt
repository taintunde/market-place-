package com.example.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.example.BuildConfig
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

object LocationHelper {

    fun isMapsApiKeyConfigured(): Boolean {
        val key = BuildConfig.GOOGLE_MAPS_API_KEY
        return key.isNotBlank() &&
            !key.startsWith("YOUR_", ignoreCase = true) &&
            !key.contains("your_maps_key", ignoreCase = true)
    }

    fun hasForegroundLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentDeviceLocation(
        context: Context,
        states: List<NigeriaState>,
    ): Result<ResolvedLocation> {
        if (!hasForegroundLocationPermission(context)) {
            return Result.failure(SecurityException("Location permission not granted."))
        }
        return runCatching {
            val client = LocationServices.getFusedLocationProviderClient(context)
            val cts = CancellationTokenSource()
            val location = try {
                client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token).await()
                    ?: client.lastLocation.await()
            } finally {
                cts.cancel()
            } ?: throw IllegalStateException("Could not determine GPS location. Ensure device location is turned on.")

            val lat = location.latitude
            val lng = location.longitude
            val geocoded = reverseGeocode(context, lat, lng)
            val nearest = NigeriaLocations.nearestState(lat, lng, states)

            val resolvedState = geocoded?.first?.takeIf { it.isNotBlank() }?.let { rawState ->
                NigeriaLocations.findState(rawState, states)?.name ?: nearest.name
            } ?: nearest.name
            val resolvedArea = geocoded?.second?.takeIf { it.isNotBlank() }
                ?: if (NigeriaLocations.isWithinNigeria(lat, lng)) nearest.capital else "Current GPS Location"

            ResolvedLocation(
                displayLabel = NigeriaLocations.formatLabel(resolvedArea, resolvedState),
                area = resolvedArea,
                state = resolvedState,
                latitude = lat,
                longitude = lng,
                isGpsResolved = true,
            )
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun reverseGeocode(
        context: Context,
        latitude: Double,
        longitude: Double,
    ): Pair<String?, String?>? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        val geocoder = Geocoder(context, Locale.forLanguageTag("en-NG"))
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(latitude, longitude, 1) { addresses ->
                        val addr = addresses.firstOrNull()
                        if (cont.isActive) {
                            cont.resume(
                                addr?.let {
                                    it.adminArea to (it.subLocality ?: it.locality ?: it.subAdminArea)
                                }
                            )
                        }
                    }
                }
            } else {
                val addr = geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                addr?.let { it.adminArea to (it.subLocality ?: it.locality ?: it.subAdminArea) }
            }
        }.getOrNull()
    }

    /** Opens Google Maps (or browser fallback) pinned at the given coordinates and label. */
    fun openInGoogleMaps(
        context: Context,
        latitude: Double,
        longitude: Double,
        label: String,
    ) {
        val encodedLabel = Uri.encode(label)
        val geoUri = "geo:$latitude,$longitude?q=$latitude,$longitude($encodedLabel)".toUri()
        val mapIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            setPackage("com.google.android.apps.maps")
        }
        try {
            context.startActivity(mapIntent)
        } catch (_: ActivityNotFoundException) {
            val webUri = "https://www.google.com/maps/search/?api=1&query=$latitude,$longitude".toUri()
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
            }
        }
    }

    /** Launches Google Maps turn-by-turn directions between two Nigerian locations/addresses. */
    fun openDirectionsInGoogleMaps(
        context: Context,
        originQuery: String,
        destinationQuery: String,
    ) {
        val orig = Uri.encode(if (originQuery.contains("Nigeria", ignoreCase = true)) originQuery else "$originQuery, Nigeria")
        val dest = Uri.encode(if (destinationQuery.contains("Nigeria", ignoreCase = true)) destinationQuery else "$destinationQuery, Nigeria")
        val webUri = "https://www.google.com/maps/dir/?api=1&origin=$orig&destination=$dest&travelmode=driving".toUri()
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
        }
    }
}
