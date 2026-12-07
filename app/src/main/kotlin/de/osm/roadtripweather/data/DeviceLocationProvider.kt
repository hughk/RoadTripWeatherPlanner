package de.osm.roadtripweather.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import de.osm.roadtripweather.domain.LatLon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Lightweight Android platform location helper (no Google Play Services required).
 * Resolves the device's current [LatLon] when location permissions are granted.
 */
object DeviceLocationProvider {

  fun hasLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }

  @SuppressLint("MissingPermission")
  suspend fun getCurrentLatLon(context: Context): LatLon? = withContext(Dispatchers.IO) {
    if (!hasLocationPermission(context)) return@withContext null
    val locationManager =
      context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return@withContext null

    val candidateProviders = buildList {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        add(LocationManager.FUSED_PROVIDER)
      }
      add(LocationManager.GPS_PROVIDER)
      add(LocationManager.NETWORK_PROVIDER)
      add(LocationManager.PASSIVE_PROVIDER)
    }.distinct()

    // 1. Prefer a fresh last-known location (< 15 minutes old) for instant startup
    val nowMs = System.currentTimeMillis()
    val maxAgeMs = 15L * 60L * 1000L
    val bestRecent = candidateProviders
      .mapNotNull { provider ->
        runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
      }
      .filter { loc -> (nowMs - loc.time) in 0..maxAgeMs }
      .minByOrNull { it.accuracy }

    if (bestRecent != null) {
      return@withContext LatLon(lat = bestRecent.latitude, lon = bestRecent.longitude)
    }

    // 2. Otherwise request a live location fix from the best enabled provider (7 s timeout)
    val activeProvider = candidateProviders.firstOrNull { provider ->
      provider != LocationManager.PASSIVE_PROVIDER &&
        runCatching { locationManager.isProviderEnabled(provider) }.getOrDefault(false)
    }

    if (activeProvider != null) {
      val liveFix = withTimeoutOrNull(7_000L) {
        awaitSingleLocation(context, locationManager, activeProvider)
      }
      if (liveFix != null) {
        return@withContext LatLon(lat = liveFix.latitude, lon = liveFix.longitude)
      }
    }

    // 3. Fallback to any cached last-known location if live GPS timed out indoors
    val anyCached = candidateProviders
      .mapNotNull { provider ->
        runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
      }
      .maxByOrNull { it.time }

    anyCached?.let { LatLon(lat = it.latitude, lon = it.longitude) }
  }

  @SuppressLint("MissingPermission")
  private suspend fun awaitSingleLocation(
    context: Context,
    locationManager: LocationManager,
    provider: String,
  ): Location? = suspendCancellableCoroutine { cont ->
    val cancelSignal = CancellationSignal()
    cont.invokeOnCancellation { cancelSignal.cancel() }

    runCatching {
      LocationManagerCompat.getCurrentLocation(
        locationManager,
        provider,
        cancelSignal,
        ContextCompat.getMainExecutor(context),
      ) { location ->
        if (cont.isActive) {
          cont.resume(location)
        }
      }
    }.onFailure {
      if (cont.isActive) {
        cont.resume(null)
      }
    }
  }
}
