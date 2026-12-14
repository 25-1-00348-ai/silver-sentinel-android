package com.dasaka.sentri.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

sealed interface LocationResult {
    data class Fix(val location: ReportLocation) : LocationResult

    /** Location permission has not been granted yet. */
    data object NoPermission : LocationResult

    /** GPS or network location is off or did not return a fix in time. */
    data object Unavailable : LocationResult
}

/**
 * Single-shot phone location for checking proximity when a rider submits a report.
 * Coordinates are never stored or logged. Tests fake this.
 */
interface LocationSource {
    suspend fun current(): LocationResult
}

/** Reads one fix through Android's LocationManager without starting continuous tracking. */
class AndroidLocationSource(
    private val context: Context,
    private val timeoutMillis: Long = 8_000L
) : LocationSource {
    override suspend fun current(): LocationResult {
        if (!hasLocationPermission()) return LocationResult.NoPermission
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return LocationResult.Unavailable
        val provider = pickProvider(manager) ?: return LocationResult.Unavailable
        val location = withTimeoutOrNull(timeoutMillis) { requestOnce(manager, provider) }
            ?: lastRecentFix(manager, provider)
            ?: return LocationResult.Unavailable
        return LocationResult.Fix(
            ReportLocation(
                latitude = location.latitude,
                longitude = location.longitude,
                accuracyM = location.accuracy.toDouble()
            )
        )
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun pickProvider(manager: LocationManager): String? = when {
        manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
        manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
            LocationManager.NETWORK_PROVIDER
        else -> null
    }

    @SuppressLint("MissingPermission")
    private fun lastRecentFix(manager: LocationManager, provider: String): Location? {
        val fix = manager.getLastKnownLocation(provider) ?: return null
        val ageMillis = System.currentTimeMillis() - fix.time
        return if (ageMillis in 0..120_000L) fix else null
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestOnce(manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { cont ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                manager.getCurrentLocation(
                    provider,
                    signal,
                    context.mainExecutor
                ) { location ->
                    if (cont.isActive) cont.resume(location)
                }
            } else {
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        manager.removeUpdates(this)
                        if (cont.isActive) cont.resume(location)
                    }
                }
                cont.invokeOnCancellation { manager.removeUpdates(listener) }
                @Suppress("DEPRECATION")
                manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            }
        }
}
