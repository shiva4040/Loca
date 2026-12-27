package com.loca.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.loca.app.core.design.LocaTheme
import com.loca.app.core.navigation.LocaNavGraph
import com.loca.app.core.update.AppUpdateChecker
import com.loca.app.core.update.AppUpdateInfo
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                triggerAutoLogoutIfEnabled("Screen turned off")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        setContent {
            LocaTheme {
                var updateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
                var isDownloadingUpdate by remember { mutableStateOf(false) }
                var downloadProgress by remember { mutableIntStateOf(0) }
                var downloadError by remember { mutableStateOf<String?>(null) }
                val updateScope = rememberCoroutineScope()

                LaunchedEffect(Unit) {
                    updateInfo = AppUpdateChecker.checkForUpdate(this@MainActivity)
                }

                LocaNavGraph()

                updateInfo?.let { info ->
                    AlertDialog(
                        onDismissRequest = { if (!isDownloadingUpdate) updateInfo = null },
                        containerColor = com.loca.app.core.design.LocaColors.ObsidianSurface,
                        titleContentColor = com.loca.app.core.design.LocaColors.TextPrimary,
                        textContentColor = com.loca.app.core.design.LocaColors.TextSecondary,
                        title = { Text("Update Available (v${info.versionName})") },
                        text = {
                            Column {
                                Text(info.releaseNotes)
                                if (isDownloadingUpdate) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    LinearProgressIndicator(
                                        progress = { downloadProgress / 100f },
                                        color = com.loca.app.core.design.LocaColors.VioletCore,
                                        trackColor = com.loca.app.core.design.LocaColors.ObsidianElevated,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text("Downloading loca.apk ($downloadProgress%)...")
                                }
                                downloadError?.let { err ->
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(err, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                enabled = !isDownloadingUpdate,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = com.loca.app.core.design.LocaColors.VioletCore,
                                    contentColor = androidx.compose.ui.graphics.Color.White
                                ),
                                onClick = {
                                    isDownloadingUpdate = true
                                    downloadError = null
                                    updateScope.launch {
                                        AppUpdateChecker.downloadAndInstallApk(
                                            context = this@MainActivity,
                                            downloadUrl = info.downloadUrl,
                                            onProgress = { pct -> downloadProgress = pct },
                                            onError = { msg ->
                                                isDownloadingUpdate = false
                                                downloadError = msg
                                            }
                                        )
                                        isDownloadingUpdate = false
                                    }
                                }
                            ) {
                                Text(if (isDownloadingUpdate) "Downloading..." else "Download & Install")
                            }
                        },
                        dismissButton = {
                            if (!isDownloadingUpdate) {
                                TextButton(onClick = { updateInfo = null }) {
                                    Text("Later", color = com.loca.app.core.design.LocaColors.TextSecondary)
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (isFinishing) {
            triggerAutoLogoutIfEnabled("App closed")
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOffReceiver) }
        triggerAutoLogoutIfEnabled("App destroyed")
        super.onDestroy()
    }

    private fun triggerAutoLogoutIfEnabled(reason: String) {
        val app = LocaApplication.instance
        if (app.locaPreferences.autoLogoutOnScreenOff && app.authRepository.isAuthenticated.value) {
            app.secureTokenStorage.clearCredentials()
            app.authRepository.onSessionExpired(reason)
        }
    }
}
