package com.loca.app.core.preferences

import android.content.Context
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.MapType

class LocaPreferences(context: Context) {

    companion object {
        private const val PREFS_NAME = "loca_app_preferences"
        private const val KEY_SELECTED_CIRCLE_ID = "selected_circle_id"
        private const val KEY_MAP_TYPE = "selected_map_type"
        private const val KEY_TRAFFIC_ENABLED = "is_traffic_enabled"
        private const val KEY_CAMERA_LAT = "last_camera_lat"
        private const val KEY_CAMERA_LNG = "last_camera_lng"
        private const val KEY_CAMERA_ZOOM = "last_camera_zoom"
        private const val KEY_CACHED_CIRCLES = "cached_circles_json"

        private const val KEY_IS_SHARING_LOCATION = "is_sharing_location"
        private const val KEY_IS_SHARING_PAUSED = "is_sharing_paused"
        private const val KEY_TRACKING_MODE = "tracking_mode"
        private const val KEY_LAST_GPS_FIX = "last_gps_fix_time"
        private const val KEY_LAST_SERVER_UPLOAD = "last_server_upload_time"
        private const val KEY_LAST_TRACKING_ERROR = "last_tracking_error"

        // Default to a sensible default if never panned
        const val DEFAULT_LAT = 12.9716
        const val DEFAULT_LNG = 77.5946
        const val DEFAULT_ZOOM = 15.0f
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isSharingLocation: Boolean
        get() = prefs.getBoolean(KEY_IS_SHARING_LOCATION, true)
        set(value) = prefs.edit().putBoolean(KEY_IS_SHARING_LOCATION, value).apply()

    var isSharingPaused: Boolean
        get() = prefs.getBoolean(KEY_IS_SHARING_PAUSED, false)
        set(value) = prefs.edit().putBoolean(KEY_IS_SHARING_PAUSED, value).apply()

    var trackingMode: String
        get() = prefs.getString(KEY_TRACKING_MODE, "BALANCED") ?: "BALANCED"
        set(value) = prefs.edit().putString(KEY_TRACKING_MODE, value).apply()

    var lastGpsFixTimestamp: Long
        get() = prefs.getLong(KEY_LAST_GPS_FIX, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_GPS_FIX, value).apply()

    var lastSuccessfulUploadTimestamp: Long
        get() = prefs.getLong(KEY_LAST_SERVER_UPLOAD, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_SERVER_UPLOAD, value).apply()

    var lastTrackingError: String?
        get() = prefs.getString(KEY_LAST_TRACKING_ERROR, null)
        set(value) = prefs.edit().putString(KEY_LAST_TRACKING_ERROR, value).apply()

    var selectedCircleId: String?
        get() = prefs.getString(KEY_SELECTED_CIRCLE_ID, null)?.takeIf { it.isNotBlank() }
        set(value) = prefs.edit().putString(KEY_SELECTED_CIRCLE_ID, value).apply()

    var selectedMapType: MapType
        get() {
            val name = prefs.getString(KEY_MAP_TYPE, MapType.NORMAL.name) ?: MapType.NORMAL.name
            return runCatching { MapType.valueOf(name) }.getOrDefault(MapType.NORMAL)
        }
        set(value) = prefs.edit().putString(KEY_MAP_TYPE, value.name).apply()

    var isTrafficEnabled: Boolean
        get() = prefs.getBoolean(KEY_TRAFFIC_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_TRAFFIC_ENABLED, value).apply()

    fun saveLastCameraPosition(target: LatLng, zoom: Float) {
        prefs.edit()
            .putFloat(KEY_CAMERA_LAT, target.latitude.toFloat())
            .putFloat(KEY_CAMERA_LNG, target.longitude.toFloat())
            .putFloat(KEY_CAMERA_ZOOM, zoom)
            .apply()
    }

    fun getLastCameraPosition(): Pair<LatLng, Float> {
        val lat = prefs.getFloat(KEY_CAMERA_LAT, DEFAULT_LAT.toFloat()).toDouble()
        val lng = prefs.getFloat(KEY_CAMERA_LNG, DEFAULT_LNG.toFloat()).toDouble()
        val zoom = prefs.getFloat(KEY_CAMERA_ZOOM, DEFAULT_ZOOM)
        return Pair(LatLng(lat, lng), zoom)
    }

    var cachedCirclesJson: String?
        get() = prefs.getString(KEY_CACHED_CIRCLES, null)
        set(value) = prefs.edit().putString(KEY_CACHED_CIRCLES, value).apply()

    fun clearLocalPreferences() {
        prefs.edit().clear().apply()
    }
}
