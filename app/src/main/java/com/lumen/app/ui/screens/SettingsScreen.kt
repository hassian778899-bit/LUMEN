package com.lumen.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumen.app.BuildConfig
import com.lumen.app.core.RuntimeEnvironment
import com.lumen.app.core.SafetyPolicy
import com.lumen.app.ui.theme.JetBrainsMono
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenError
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenReady
import com.lumen.app.ui.theme.LumenSurface
import com.lumen.app.ui.theme.LumenText
import com.lumen.app.update.AppUpdateParser
import com.lumen.app.update.AppUpdateService
import com.lumen.app.update.UpdateCheckResult
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    updateService: AppUpdateService,
    onBack: () -> Unit
) {
    val runtime = remember { RuntimeEnvironment.detect() }
    val updateState by updateService.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun openSafeUrl(url: String) {
        if (AppUpdateParser.isSafeHttpsUrl(url)) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("settings_back_button")
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = LumenMuted)
            }
            Text("Settings", style = MaterialTheme.typography.titleLarge)
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = LumenSurface),
            border = BorderStroke(1.dp, LumenBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("App Updates", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Installed: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                )
                Text(
                    "Channel: GitHub Releases (${updateService.repoSlug})",
                    style = MaterialTheme.typography.bodySmall,
                    color = LumenMuted
                )

                when (val state = updateState) {
                    UpdateCheckResult.Idle -> {
                        Text("Checks automatically on launch.", style = MaterialTheme.typography.bodySmall)
                    }
                    UpdateCheckResult.Checking -> {
                        Text("Checking GitHub Releases…", style = MaterialTheme.typography.bodySmall, color = LumenPurple)
                    }
                    is UpdateCheckResult.UpToDate -> {
                        Text("● Up to date (v${state.currentVersion})", style = MaterialTheme.typography.bodySmall, color = LumenReady)
                    }
                    UpdateCheckResult.NoReleasesYet -> {
                        Text(
                            "No GitHub Release published yet. Push a tag like v1.0.1 to publish an automatic update.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LumenMuted
                        )
                    }
                    is UpdateCheckResult.UpdateAvailable -> {
                        Text(
                            "● Update available: ${state.release.versionTag}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LumenPurple
                        )
                        Text(state.release.releaseNotes, style = MaterialTheme.typography.bodySmall)
                        Button(
                            onClick = { openSafeUrl(state.release.downloadUrl) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_download_update_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = LumenPurple)
                        ) {
                            Icon(Icons.Outlined.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (state.release.isDirectApk) "Download Update (APK)" else "Open Release Page")
                        }
                    }
                    is UpdateCheckResult.Error -> {
                        Text(state.message, style = MaterialTheme.typography.bodySmall, color = LumenError)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = updateState !is UpdateCheckResult.Checking,
                        onClick = { scope.launch { updateService.checkForUpdates() } },
                        modifier = Modifier.testTag("settings_check_updates_button")
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, tint = LumenText, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Check Now", color = LumenText)
                    }
                    OutlinedButton(
                        onClick = { openSafeUrl(updateService.releasesPageUrl) },
                        modifier = Modifier.testTag("settings_open_releases_button")
                    ) {
                        Text("Releases", color = LumenText)
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = LumenSurface),
            border = BorderStroke(1.dp, LumenBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("LUMEN ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
                Text("Beyond the limits of light.", style = MaterialTheme.typography.bodySmall)
                Text("Package: ${BuildConfig.APPLICATION_ID} · Type: ${BuildConfig.BUILD_TYPE}", style = MaterialTheme.typography.bodySmall)
                Text(
                    "Runtime: ${runtime.environmentLabel} (${runtime.primaryAbi}, API ${runtime.sdkInt})",
                    style = MaterialTheme.typography.bodySmall,
                    color = LumenPurple
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = LumenSurface),
            border = BorderStroke(1.dp, LumenBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Safety & Scientific Policy", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Safety thresholds: ${SafetyPolicy.MAX_SAFE_BATTERY_TEMP_C}°C battery cutoff · ${SafetyPolicy.MIN_SAFE_BATTERY_PERCENT}% minimum charge · ${SafetyPolicy.MAX_SINGLE_PULSE_MS} ms pulse limit.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Software cannot convert a smartphone LED flashlight into a full-color video projector.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}
