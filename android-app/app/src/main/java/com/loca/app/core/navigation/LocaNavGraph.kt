package com.loca.app.core.navigation

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import com.loca.app.feature.settings.SettingsScreen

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
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                fadeIn(animationSpec = tween(220)) + slideInHorizontally(animationSpec = tween(260)) { it / 6 }
            },
            exitTransition = {
                fadeOut(animationSpec = tween(180)) + slideOutHorizontally(animationSpec = tween(220)) { -it / 8 }
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(220)) + slideInHorizontally(animationSpec = tween(260)) { -it / 6 }
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(180)) + slideOutHorizontally(animationSpec = tween(220)) { it / 6 }
            }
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
                    onNavigateBack = { navController.popBackStack() }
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
                    onLogout = {
                        navController.navigate(Screen.Login.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }
        }

        // Life360 Docked Bottom Navigation Bar (Shown on primary tabs)
        if (isPrimaryScreen) {
            Life360BottomBar(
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
                    .fillMaxWidth()
            )
        }
    }
}

@Composable
fun Life360BottomBar(
    currentRoute: String,
    onItemClick: (Screen) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.Transparent,
        shadowElevation = 14.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(neuConvexBrush(topColor = Color(0xFFFFFFFF), bottomColor = Color(0xFFF1F5F9)))
                .navigationBarsPadding()
        ) {
            // Skeuomorphic Chrome/Specular Chamfer Top Edge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.2.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(Color.White, Color(0xAAFFFFFF), Color(0xFFCBD5E1))
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Screen.bottomNavItems.forEach { screen ->
                    val isSelected = currentRoute == screen.route
                    val itemColor = if (isSelected) LocaColors.Life360Purple else Color(0xFF64748B)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null
                            ) { onItemClick(screen) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        // Tactile Icon Container (Extruded pill when selected)
                        Box(
                            modifier = if (isSelected) {
                                Modifier
                                    .shadow(2.dp, RoundedCornerShape(10.dp), ambientColor = NeuColors.PurpleShadow, spotColor = NeuColors.PurpleShadow)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFEDE9FE))
                                    .border(BorderStroke(0.8.dp, Color(0x66DDD6FE)), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 14.dp, vertical = 4.dp)
                            } else {
                                Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            },
                            contentAlignment = Alignment.Center
                        ) {
                            screen.icon?.let { icon ->
                                Icon(
                                    imageVector = icon,
                                    contentDescription = screen.title,
                                    tint = itemColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(3.dp))

                        Text(
                            text = screen.title,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = itemColor,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        )
                    }
                }
            }
        }
    }
}
