package com.loca.app.core.update

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val downloadUrl: String,
    val releaseNotes: String
)

object AppUpdateChecker {
    private const val VERSION_MANIFEST_URL = "https://locaapp.vercel.app/version.json"

    suspend fun checkForUpdate(context: Context): AppUpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(VERSION_MANIFEST_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
            }
            if (conn.responseCode != 200) return@withContext null

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val remoteCode = json.optInt("versionCode", 1)
            val remoteName = json.optString("versionName", "2.4.0")
            val downloadUrl = json.optString("downloadUrl", "https://locaapp.vercel.app/downloads")
            val releaseNotes = json.optString("releaseNotes", "New safety & stability improvements.")

            val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val localCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode
            }

            if (remoteCode > localCode) {
                AppUpdateInfo(remoteName, remoteCode, downloadUrl, releaseNotes)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }
}
