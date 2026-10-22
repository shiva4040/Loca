package com.loca.app.data.network

object NetworkConfig {
    const val PORT = 4000

    // Candidates: Host Wi-Fi LAN IP, Ethernet LAN IP, Android emulator loopback, adb reverse
    val CANDIDATE_HOSTS = listOf(
        "192.168.31.74",
        "192.168.1.1",
        "10.0.2.2",
        "127.0.0.1"
    )

    @Volatile
    var activeHost: String = "192.168.31.74"

    val apiBaseUrl: String
        get() = "http://$activeHost:$PORT/api"

    val httpBaseUrl: String
        get() = "http://$activeHost:$PORT/api/v1"

    val wsUrl: String
        get() = "ws://$activeHost:$PORT"
}
