package com.loca.app.data.network

object NetworkConfig {
    const val PORT = 4000
    const val PRODUCTION_HOST = "loca-fm4y.onrender.com"
    const val CLOUD_BASE_URL = "https://$PRODUCTION_HOST/api"

    // Candidates: Render production backend, LAN IPs, Android emulator loopback, adb reverse
    val CANDIDATE_HOSTS = listOf(
        PRODUCTION_HOST,
        "192.168.31.74",
        "192.168.1.1",
        "10.0.2.2",
        "127.0.0.1"
    )

    @Volatile
    var activeHost: String = PRODUCTION_HOST

    private val isTlsHost: Boolean
        get() = activeHost == PRODUCTION_HOST || activeHost.endsWith(".onrender.com")

    val isCloud: Boolean
        get() = isTlsHost

    val apiBaseUrl: String
        get() = if (isTlsHost) "https://$activeHost/api" else "http://$activeHost:$PORT/api"

    val httpBaseUrl: String
        get() = if (isTlsHost) "https://$activeHost/api/v1" else "http://$activeHost:$PORT/api/v1"

    val wsUrl: String
        get() = if (isTlsHost) "wss://$activeHost/ws" else "ws://$activeHost:$PORT/ws"
}
