package com.loca.app.data.network

object NetworkConfig {
    /**
     * Paste your Render backend URL here (e.g. "https://loca-backend.onrender.com").
     * When set, the app connects directly to Render via secure HTTPS and WSS (WebSockets).
     * Leave empty ("") to use local LAN / emulator auto-discovery.
     */
    const val CLOUD_BASE_URL: String = "https://loca-backend-hkhk.onrender.com"

    const val PORT = 4000

    // Candidates: Host Wi-Fi LAN IP, Ethernet LAN IP, Android emulator loopback, adb reverse
    val CANDIDATE_HOSTS = listOf(
        "127.0.0.1",
        "10.34.119.252",
        "10.0.2.2",
        "192.168.31.74"
    )

    @Volatile
    var activeHost: String = "127.0.0.1"

    val isCloud: Boolean
        get() = CLOUD_BASE_URL.isNotBlank()

    val apiBaseUrl: String
        get() = if (isCloud) {
            "${CLOUD_BASE_URL.trimEnd('/')}/api"
        } else {
            "http://$activeHost:$PORT/api"
        }

    val httpBaseUrl: String
        get() = if (isCloud) {
            "${CLOUD_BASE_URL.trimEnd('/')}/api/v1"
        } else {
            "http://$activeHost:$PORT/api/v1"
        }

    val wsUrl: String
        get() = if (isCloud) {
            val trimmed = CLOUD_BASE_URL.trimEnd('/')
            when {
                trimmed.startsWith("https://") -> trimmed.replaceFirst("https://", "wss://")
                trimmed.startsWith("http://") -> trimmed.replaceFirst("http://", "ws://")
                else -> "wss://$trimmed"
            }
        } else {
            "ws://$activeHost:$PORT"
        }
}
