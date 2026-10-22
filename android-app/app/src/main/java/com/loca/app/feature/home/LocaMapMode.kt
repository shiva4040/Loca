package com.loca.app.feature.home

import com.google.maps.android.compose.MapType

enum class LocaMapMode {
    NORMAL,
    SATELLITE,
    TERRAIN,
    HYBRID,
    STREET_VIEW;

    val asMapType: MapType?
        get() = when (this) {
            NORMAL -> MapType.NORMAL
            SATELLITE -> MapType.SATELLITE
            TERRAIN -> MapType.TERRAIN
            HYBRID -> MapType.HYBRID
            STREET_VIEW -> null
        }

    val title: String
        get() = when (this) {
            NORMAL -> "Normal"
            SATELLITE -> "Satellite"
            TERRAIN -> "Terrain"
            HYBRID -> "Hybrid"
            STREET_VIEW -> "Street View"
        }

    companion object {
        fun fromMapType(mapType: MapType): LocaMapMode = when (mapType) {
            MapType.NORMAL -> NORMAL
            MapType.SATELLITE -> SATELLITE
            MapType.TERRAIN -> TERRAIN
            MapType.HYBRID -> HYBRID
            else -> NORMAL
        }
    }
}
