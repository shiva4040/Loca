package com.loca.app.feature.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.maps.model.LatLng

object RealLocationHelper {

    private const val TAG = "RealLocationHelper"
    private val activeListeners = java.util.concurrent.CopyOnWriteArrayList<LocationListener>()

    fun hasLocationPermission(context: Context): Boolean {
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

    fun getBatteryInfo(context: Context): Pair<Int, Boolean> {
        return try {
            val batteryStatus = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else 100
            val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            Pair(batteryPct, isCharging)
        } catch (_: Exception) {
            Pair(100, false)
        }
    }

    fun getLastKnownLocation(context: Context): Location? {
        if (!hasLocationPermission(context)) return null
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        var best: Location? = null
        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                val loc = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                if (loc != null) best = loc
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                val netLoc = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                if (netLoc != null && (best == null || netLoc.time > best.time)) {
                    best = netLoc
                }
            }
        } catch (_: SecurityException) {}
        return best
    }

    /**
     * Starts continuous real-time GPS tracking from the device's hardware sensors.
     * Streams every real GPS position to [onLocationChanged].
     * Returns the registered [LocationListener] for targeted cancellation.
     */
    fun startContinuousLocationTracking(
        context: Context,
        intervalMs: Long = 10000L,
        minDistanceMeters: Float = 5.0f,
        onLocationChanged: (Location) -> Unit
    ): LocationListener? {
        if (!hasLocationPermission(context)) {
            Log.w(TAG, "Cannot start tracking: Location permission not granted")
            return null
        }

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null

        // Dispatch immediate cached location if available
        getLastKnownLocation(context)?.let { cached ->
            onLocationChanged(cached)
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                onLocationChanged(location)
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        activeListeners.add(listener)

        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    intervalMs,
                    minDistanceMeters,
                    listener,
                    Looper.getMainLooper()
                )
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    (intervalMs * 1.5).toLong().coerceAtLeast(intervalMs),
                    minDistanceMeters * 1.5f,
                    listener,
                    Looper.getMainLooper()
                )
            }
            Log.i(TAG, "Continuous tracking registered (Interval: ${intervalMs}ms, MinDisplacement: ${minDistanceMeters}m)")
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException registering GPS listeners: ${e.message}")
            activeListeners.remove(listener)
            return null
        }
        return listener
    }

    fun stopLocationTracking(context: Context, listener: LocationListener?) {
        if (listener == null) return
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        try {
            locationManager?.removeUpdates(listener)
        } catch (_: SecurityException) {}
        activeListeners.remove(listener)
        Log.i(TAG, "Targeted GPS tracking stopped")
    }

    fun stopContinuousLocationTracking(context: Context) {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        for (listener in activeListeners) {
            try {
                locationManager?.removeUpdates(listener)
            } catch (_: SecurityException) {}
        }
        activeListeners.clear()
        Log.i(TAG, "All continuous GPS tracking stopped")
    }

    /**
     * Single-shot real location fetch for initial view or explicit button click.
     */
    fun requestRealLocation(
        context: Context,
        onLocationReceived: (LatLng) -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        if (!hasLocationPermission(context)) {
            onUnavailable("PERMISSION_REQUIRED")
            return
        }

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (locationManager == null) {
            onUnavailable("Location service is not available on this device.")
            return
        }

        val isGpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        val isNetworkEnabled = locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)

        if (!isGpsEnabled && !isNetworkEnabled) {
            onUnavailable("Location services are disabled. Please enable GPS in device Settings.")
            return
        }

        val bestLocation = getLastKnownLocation(context)
        if (bestLocation != null) {
            val ageMs = System.currentTimeMillis() - bestLocation.time
            if (ageMs < 120_000) {
                onLocationReceived(LatLng(bestLocation.latitude, bestLocation.longitude))
                return
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val provider = if (isGpsEnabled) LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
            try {
                locationManager.getCurrentLocation(
                    provider,
                    null,
                    context.mainExecutor
                ) { location ->
                    if (location != null) {
                        onLocationReceived(LatLng(location.latitude, location.longitude))
                    } else if (bestLocation != null) {
                        onLocationReceived(LatLng(bestLocation.latitude, bestLocation.longitude))
                    } else {
                        onUnavailable("Unable to acquire GPS fix. Please ensure location is enabled.")
                    }
                }
            } catch (_: SecurityException) {
                if (bestLocation != null) {
                    onLocationReceived(LatLng(bestLocation.latitude, bestLocation.longitude))
                } else {
                    onUnavailable("Location permission error.")
                }
            }
        } else {
            val provider = if (isGpsEnabled) LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
            var received = false
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (!received) {
                        received = true
                        locationManager.removeUpdates(this)
                        onLocationReceived(LatLng(location.latitude, location.longitude))
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
                override fun onProviderEnabled(p: String) {}
                override fun onProviderDisabled(p: String) {}
            }
            try {
                locationManager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
                if (bestLocation != null) {
                    onLocationReceived(LatLng(bestLocation.latitude, bestLocation.longitude))
                }
            } catch (_: SecurityException) {
                if (bestLocation != null) {
                    onLocationReceived(LatLng(bestLocation.latitude, bestLocation.longitude))
                } else {
                    onUnavailable("Location permission error.")
                }
            }
        }
    }
}
