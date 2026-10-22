package com.loca.app.core.navigation

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loca.app.LocaApplication
import com.loca.app.core.design.*
import com.loca.app.feature.auth.LoginScreen
import com.loca.app.feature.auth.SignupScreen
import com.loca.app.feature.driving.DrivingScreen
import com.loca.app.feature.history.HistoryScreen
import com.loca.app.feature.home.HomeScreen
import com.loca.app.feature.members.MembersScreen
import com.loca.app.feature.notifications.NotificationsScreen
import com.loca.app.feature.places.PlacesScreen
import com.loca.app.feature.safety.SafetyScreen
import com.loca.app.feature.settings.SettingsScreen
import com.loca.app.feature.diagnostics.SensorDiagnosticsScreen

@Composable
fun LocaNavGraph(
    navController: NavHostController = rememberNavController()
) {
    val authRepository = LocaApplication.instance.authRepository
    val isAuthenticated by authRepository.isAuthenticated.collectAsStateWithLifecycle()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination?.route

    val isPrimaryScreen = currentDestination in Screen.bottomNavItems.map { it.route }
    val startDestination = if (isAuthenticated) Screen.Location.route else Screen.Login.route

    LaunchedEffect(isAuthenticated) {
        if (!isAuthenticated && currentDestination != null &&
            currentDestination != Screen.Login.route && currentDestination != Screen.Signup.route) {
            navController.navigate(Screen.Login.route) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.fillMaxSize()
        ) {
            // Authentication Routes
            composable(Screen.Login.route) {
                LoginScreen(
                    onLoginSuccess = {
                        navController.navigate(Screen.Location.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onNavigateToSignup = {
                        navController.navigate(Screen.Signup.route)
                    }
                )
            }

            composable(Screen.Signup.route) {
                SignupScreen(
                    onSignupSuccess = {
                        navController.navigate(Screen.Location.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onNavigateToLogin = {
                        navController.popBackStack()
                    }
                )
            }

            // Main App Routes
            composable(Screen.Location.route) {
                HomeScreen(
                    onNavigateToDriving = { navController.navigate(Screen.Driving.route) },
                    onNavigateToSafety = { navController.navigate(Screen.Safety.route) },
                    onNavigateToMembers = { navController.navigate(Screen.Members.route) },
                    onNavigateToPlaces = { navController.navigate(Screen.Places.route) },
                    onNavigateToHistory = { navController.navigate(Screen.History.route) },
                    onNavigateToNotifications = { navController.navigate(Screen.Notifications.route) },
                    onNavigateToSettings = { navController.navigate(Screen.Settings.route) }
                )
            }

            composable(Screen.Driving.route) {
                DrivingScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToHistory = { navController.navigate(Screen.History.route) }
                )
            }

            composable(Screen.Safety.route) {
                SafetyScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToDiagnostics = { navController.navigate(Screen.SensorDiagnostics.route) },
                    onNavigateToImpactCenter = { navController.navigate(Screen.ImpactCenter.route) }
                )
            }

            composable(Screen.Members.route) {
                MembersScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onMemberClick = {
                        navController.navigate(Screen.Location.route)
                    }
                )
            }

            composable(Screen.Places.route) {
                PlacesScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(Screen.History.route) {
                HistoryScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(Screen.Notifications.route) {
                NotificationsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToDestination = { target ->
                        when (target) {
                            "safety" -> navController.navigate(Screen.Safety.route)
                            "driving" -> navController.navigate(Screen.Driving.route)
                            "places" -> navController.navigate(Screen.Places.route)
                            else -> navController.navigate(Screen.Location.route)
                        }
                    }
                )
            }

            composable(Screen.Settings.route) {
                SettingsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToDiagnostics = { navController.navigate(Screen.SensorDiagnostics.route) },
                    onLogout = {
                        navController.navigate(Screen.Login.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }

            composable(Screen.SensorDiagnostics.route) {
                SensorDiagnosticsScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(Screen.ImpactCenter.route) {
                com.loca.app.feature.safety.ImpactCenterScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }

        // Floating Glass Bottom Navigation Bar (Shown on primary tabs)
        if (isPrimaryScreen) {
            FloatingBottomBar(
                currentRoute = currentDestination ?: Screen.Location.route,
                onItemClick = { screen ->
                    navController.navigate(screen.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp)
            )
        }
    }
}

@Composable
fun FloatingBottomBar(
    currentRoute: String,
    onItemClick: (Screen) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(PillShape)
            .background(LocaColors.GlassSurfaceSheet)
            .border(1.dp, LocaColors.GlassBorderLight, PillShape)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Screen.bottomNavItems.forEach { screen ->
            val isSelected = currentRoute == screen.route
            Row(
                modifier = Modifier
                    .clip(PillShape)
                    .background(if (isSelected) LocaColors.PrimaryBlue else Color.Transparent)
                    .clickable { onItemClick(screen) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                screen.icon?.let { icon ->
                    Icon(
                        imageVector = icon,
                        contentDescription = screen.title,
                        tint = if (isSelected) Color.White else LocaColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (isSelected) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = screen.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = Color.White,
                            fontSize = 13.sp
                        )
                    )
                }
            }
        }
    }
}
