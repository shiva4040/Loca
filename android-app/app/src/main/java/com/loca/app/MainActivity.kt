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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import com.loca.app.core.design.LocaTheme
import com.loca.app.core.navigation.LocaNavGraph
import com.loca.app.core.update.AppUpdateChecker
import com.loca.app.core.update.AppUpdateInfo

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

                LaunchedEffect(Unit) {
                    updateInfo = AppUpdateChecker.checkForUpdate(this@MainActivity)
                }

                LocaNavGraph()

                updateInfo?.let { info ->
                    AlertDialog(
                        onDismissRequest = { updateInfo = null },
                        title = { Text("Update Available (v${info.versionName})") },
                        text = { Text(info.releaseNotes) },
                        confirmButton = {
                            Button(onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadUrl))
                                startActivity(intent)
                                updateInfo = null
                            }) {
                                Text("Update Now")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { updateInfo = null }) {
                                Text("Later")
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
