package com.dasaka.sentri.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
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
        val hasFine = hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        val hasCoarse = hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (!hasFine && !hasCoarse) return LocationResult.NoPermission

        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return LocationResult.Unavailable
        val providers = providersFor(manager, hasFine)
        if (providers.isEmpty()) return LocationResult.Unavailable

        // Try providers in priority order (e.g., Fused -> GPS -> Network) so indoor GPS timeouts
        // can fall back to network location without crashing on approximate-only permission.
        val perProviderTimeout = (timeoutMillis / providers.size).coerceAtLeast(3_000L)
        for (provider in providers) {
            val location = try {
                withTimeoutOrNull(perProviderTimeout) { requestOnce(manager, provider) }
                    ?: lastRecentFix(manager, provider)
            } catch (_: SecurityException) {
                return LocationResult.NoPermission
            } catch (_: IllegalArgumentException) {
                null
            }
            if (location != null) {
                return LocationResult.Fix(
                    ReportLocation(
                        latitude = location.latitude,
                        longitude = location.longitude,
                        accuracyM = location.accuracy.toDouble()
                    )
                )
            }
        }
        return LocationResult.Unavailable
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun providersFor(manager: LocationManager, hasFine: Boolean): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            manager.hasProvider(LocationManager.FUSED_PROVIDER) &&
            manager.isProviderEnabled(LocationManager.FUSED_PROVIDER)
        ) {
            add(LocationManager.FUSED_PROVIDER)
        }
        // GPS_PROVIDER requires ACCESS_FINE_LOCATION; requesting it with coarse-only throws SecurityException.
        if (hasFine && manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            add(LocationManager.GPS_PROVIDER)
        }
        if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            add(LocationManager.NETWORK_PROVIDER)
        }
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
                // Override all callbacks explicitly because LocationListener methods were not default
                // on Android 8–9 (API 26–28) and omitting them causes AbstractMethodError.
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        manager.removeUpdates(this)
                        if (cont.isActive) cont.resume(location)
                    }

                    @Deprecated("Required on API 26-28")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

                    override fun onProviderEnabled(provider: String) {}

                    override fun onProviderDisabled(provider: String) {
                        manager.removeUpdates(this)
                        if (cont.isActive) cont.resume(null)
                    }
                }
                cont.invokeOnCancellation { manager.removeUpdates(listener) }
                @Suppress("DEPRECATION")
                manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            }
        }
}
