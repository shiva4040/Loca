package com.loca.app

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.maps.MapsInitializer
import com.loca.app.core.preferences.LocaPreferences
import com.loca.app.core.security.SecureTokenStorage
import com.loca.app.data.repository.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class LocaApplication : Application() {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var secureTokenStorage: SecureTokenStorage
        private set
    lateinit var locaPreferences: LocaPreferences
        private set

    lateinit var locationRepository: LocationRepository
        private set
    lateinit var memberRepository: MemberRepository
        private set
    lateinit var circleRepository: CircleRepository
        private set
    lateinit var tripRepository: TripRepository
        private set
    lateinit var safetyRepository: SafetyRepository
        private set
    lateinit var impactRepository: ImpactRepository
        private set
    lateinit var alertAudioPlayer: com.loca.app.core.audio.AlertAudioPlayer
        private set
    lateinit var alertVibrator: com.loca.app.core.audio.AlertVibrator
        private set
    lateinit var emergencyRepository: EmergencyRepository
        private set
    lateinit var placeRepository: PlaceRepository
        private set
    lateinit var timelineRepository: TimelineRepository
        private set
    lateinit var notificationRepository: NotificationRepository
        private set
    lateinit var authRepository: AuthRepository
        private set
    lateinit var networkService: com.loca.app.data.network.LocaNetworkService
        private set
    var focusedMember: com.loca.app.data.model.Member? = null

    override fun onCreate() {
        super.onCreate()
        instance = this

        // 1. Initialize Google Maps with the latest high-performance vector renderer
        try {
            MapsInitializer.initialize(this, MapsInitializer.Renderer.LATEST) { renderer ->
                when (renderer) {
                    MapsInitializer.Renderer.LATEST -> Log.i(TAG, "Google Maps initialized with LATEST vector renderer.")
                    MapsInitializer.Renderer.LEGACY -> Log.w(TAG, "Google Maps initialized with LEGACY renderer.")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing Google Maps SDK: ${e.message}")
        }

        // 2. Storage & Preferences
        secureTokenStorage = SecureTokenStorage(this)
        locaPreferences = LocaPreferences(this)

        // 3. Notification channels
        com.loca.app.core.notification.LocaNotificationHelper.createNotificationChannels(this)

        // 4. Network service with secure storage hooks
        networkService = com.loca.app.data.network.LocaNetworkService(
            coroutineScope = applicationScope,
            tokenProvider = { secureTokenStorage.getAccessToken() },
            refreshTokenProvider = { secureTokenStorage.getRefreshToken() },
            onTokenRefreshed = { newAccessToken, newRefreshToken ->
                secureTokenStorage.saveTokens(newAccessToken, newRefreshToken)
            },
            onAuthExpired = { reason ->
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                val isScreenOn = pm?.isInteractive ?: true
                if (!isScreenOn) {
                    Log.w(TAG, "Auth expired while screen off: $reason")
                    authRepository.onSessionExpired(reason)
                } else {
                    Log.w(TAG, "Ignored background auth expiry while screen is ON: $reason")
                }
            }
        )

        // 5. Repositories
        authRepository = RealAuthRepository(
            context = this,
            networkService = networkService,
            secureStorage = secureTokenStorage,
            locaPreferences = locaPreferences,
            coroutineScope = applicationScope
        )
        locationRepository = RealLocationRepository(networkService)
        memberRepository = RealMemberRepository(networkService, authRepository, applicationScope)
        circleRepository = RealCircleRepository(networkService, authRepository, locaPreferences, applicationScope)
        tripRepository = RealTripRepository(networkService, applicationScope)
        safetyRepository = RealSafetyRepository(networkService, applicationScope)
        alertAudioPlayer = com.loca.app.core.audio.LocaAlertAudioPlayer(this)
        alertVibrator = com.loca.app.core.audio.LocaAlertVibrator(this)
        impactRepository = RealImpactRepository(
            context = this,
            networkService = networkService,
            coroutineScope = applicationScope,
            alertAudioPlayer = alertAudioPlayer,
            alertVibrator = alertVibrator
        )
        emergencyRepository = RealEmergencyRepository(networkService, applicationScope, locaPreferences)
        placeRepository = RealPlaceRepository(networkService, applicationScope)
        timelineRepository = RealTimelineRepository(networkService, applicationScope)
        notificationRepository = RealNotificationRepository(networkService, applicationScope)

        // 6. Automatically start impact sensor monitoring whenever accident protection is enabled
        applicationScope.launch {
            safetyRepository.accidentProtectionActive.collect { active ->
                locaPreferences.isAccidentProtectionEnabled = active
                if (active) {
                    impactRepository.startMonitoring()
                    com.loca.app.core.sensor.LocaSafetyMonitoringService.start(this@LocaApplication)
                } else {
                    impactRepository.stopMonitoring()
                    com.loca.app.core.sensor.LocaSafetyMonitoringService.stop(this@LocaApplication)
                }
            }
        }

        // 7. Auto-logout ONLY when the device screen turns OFF (ACTION_SCREEN_OFF)
        val screenOffReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF && authRepository.isAuthenticated.value) {
                    Log.i(TAG, "Screen turned OFF -> logging out user so next open starts at Login screen.")
                    applicationScope.launch(Dispatchers.Main) {
                        authRepository.logout()
                    }
                }
            }
        }
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    companion object {
        private const val TAG = "LocaApplication"
        lateinit var instance: LocaApplication
            private set
    }
}
