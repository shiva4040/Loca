package com.loca.app.core.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String, val title: String, val icon: ImageVector? = null) {
    // Primary Bottom Navigation Destinations
    data object Location : Screen("location", "Location", Icons.Rounded.LocationOn)
    data object Driving : Screen("driving", "Driving", Icons.Rounded.DirectionsCar)
    data object Safety : Screen("safety", "Safety", Icons.Rounded.Shield)
    data object Members : Screen("members", "Membership", Icons.Rounded.Star)

    // Secondary Full / Modal Destinations
    data object Places : Screen("places", "Saved Places", Icons.Rounded.Place)
    data object History : Screen("history", "Location History", Icons.Rounded.History)
    data object Notifications : Screen("notifications", "Notifications", Icons.Rounded.Notifications)
    data object Settings : Screen("settings", "Settings", Icons.Rounded.Settings)
    data object SensorDiagnostics : Screen("sensor_diagnostics", "Sensor Diagnostics", Icons.Rounded.Speed)
    data object ImpactCenter : Screen("impact_center", "Impact Center", Icons.Rounded.Sensors)

    // Auth Destinations
    data object Login : Screen("login", "Log In", Icons.Rounded.Lock)
    data object Signup : Screen("signup", "Sign Up", Icons.Rounded.PersonAdd)

    companion object {
        val bottomNavItems = listOf(Location, Driving, Safety, Members)
    }
}
