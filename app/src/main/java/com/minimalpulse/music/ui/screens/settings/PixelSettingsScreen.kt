package com.minimalpulse.music.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.minimalpulse.music.core.backup.BackupHelper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimalpulse.music.core.audio.AudioEffectSessionHelper
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import com.minimalpulse.music.core.sync.CloudSyncSession
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.minimalpulse.music.ui.theme.PixelPalette
import com.minimalpulse.music.ui.theme.ThemeMode
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun PixelSettingsScreen(
    themeMode: ThemeMode,
    palette: PixelPalette,
    oledPureBlack: Boolean,
    isDark: Boolean,
    sleepRemainingSec: Int,
    onThemeModeChange: (ThemeMode) -> Unit,
    onPaletteChange: (PixelPalette) -> Unit,
    onOledChange: (Boolean) -> Unit,
    onSetSleepTimerMinutes: (Int) -> Unit,
    onAutoMatchArtChange: (Boolean) -> Unit,
    onHideShortClipsChange: (Boolean) -> Unit,
    onAutoSave30sChange: (Boolean) -> Unit = {},
    syncSession: CloudSyncSession? = null,
    syncBusy: Boolean = false,
    onCloudSignIn: (String, String) -> Unit = { _, _ -> },
    onCloudPushNow: () -> Unit = {},
    onCloudPullNow: () -> Unit = {},
    onCloudLogout: () -> Unit = {},
    onResetTasteProfile: () -> Unit = {},
    onBackupRestored: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var autoMatchArt by remember { mutableStateOf(PlayerSettingsPreferences.isAutoMatchArtEnabled(context)) }
    var externalEqEnabled by remember { mutableStateOf(PlayerSettingsPreferences.isExternalEqEnabled(context)) }
    var gaplessEnabled by remember { mutableStateOf(PlayerSettingsPreferences.isGaplessEnabled(context)) }
    var hideShortClips by remember { mutableStateOf(PlayerSettingsPreferences.isHideShortClipsEnabled(context)) }
    var btAutoResume by remember { mutableStateOf(PlayerSettingsPreferences.isBluetoothAutoResumeEnabled(context)) }
    var autoDlPlaylist by remember { mutableStateOf(PlayerSettingsPreferences.isAutoDownloadPlaylistEnabled(context)) }
    var autoSave30s by remember { mutableStateOf(PlayerSettingsPreferences.isAutoSave30sEnabled(context)) }
    var autoWifiOnly by remember { mutableStateOf(PlayerSettingsPreferences.isAutoOfflineWifiOnly(context)) }
    var smartAutoplay by remember { mutableStateOf(PlayerSettingsPreferences.isSmartAutoplayEnabled(context)) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            BackupHelper.exportToUri(context, uri)
                .onSuccess { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, "Backup failed", Toast.LENGTH_SHORT).show() }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            BackupHelper.importFromUri(context, uri)
                .onSuccess { payload ->
                    onBackupRestored()
                    Toast.makeText(
                        context,
                        "Restored ${payload.playlists.size} playlist(s) & ${payload.history.size} history item(s)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                .onFailure { Toast.makeText(context, "Invalid backup file", Toast.LENGTH_SHORT).show() }
        }
    }
    var crossfadeSec by remember { mutableIntStateOf(PlayerSettingsPreferences.getCrossfadeSec(context)) }
    var backendUrl by remember { mutableStateOf(PlayerSettingsPreferences.getBackendUrl(context)) }
    var syncUserInput by remember { mutableStateOf("") }
    var syncPinInput by remember { mutableStateOf("") }
    var pingStatus by remember { mutableStateOf("Not pinged yet") }
    var pingOk by remember { mutableStateOf<Boolean?>(null) }
    var pinging by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header with Back Arrow
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Column {
                Text(
                    text = "Settings",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Theme, Poweramp EQ, playback & backend",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Appearance Card
        SettingsCard(title = "APPEARANCE") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    val selected = mode == themeMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable { onThemeModeChange(mode) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PixelPalette.entries.forEach { p ->
                    val active = p == palette
                    Box(
                        modifier = Modifier
                            .size(if (active) 40.dp else 34.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(p.swatchPrimary, p.swatchContainer)))
                            .border(
                                width = if (active) 2.5.dp else 0.dp,
                                color = if (active) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable { onPaletteChange(p) }
                    )
                }
            }

            SettingsSwitchRow(
                title = "Auto-Match Album Art",
                subtitle = "Shift accent palette per playing song",
                checked = autoMatchArt,
                onCheckedChange = { enabled ->
                    autoMatchArt = enabled
                    PlayerSettingsPreferences.setAutoMatchArtEnabled(context, enabled)
                    onAutoMatchArtChange(enabled)
                }
            )

            SettingsSwitchRow(
                title = "OLED Pure Black",
                subtitle = if (isDark) "True #000000 canvas" else "Switch to Dark Mode to enable",
                checked = isDark && oledPureBlack,
                enabled = isDark,
                onCheckedChange = onOledChange
            )
        }

        // External Equalizer (Poweramp EQ Compatible)
        SettingsCard(title = "EXTERNAL EQUALIZER") {
            SettingsSwitchRow(
                title = "Poweramp EQ / Audio Effects",
                subtitle = "Broadcasts ExoPlayer audio session ID for Poweramp EQ, Wavelet & system EQ",
                checked = externalEqEnabled,
                onCheckedChange = { enabled ->
                    externalEqEnabled = enabled
                    PlayerSettingsPreferences.setExternalEqEnabled(context, enabled)
                    AudioEffectSessionHelper.notifyExternalEqToggle(context, enabled)
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (externalEqEnabled) "Session broadcast active" else "Session broadcast off",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (externalEqEnabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = { AudioEffectSessionHelper.openSystemEqualizer(context) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Text("Open System EQ", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Playback (Gapless + Crossfade)
        SettingsCard(title = "PLAYBACK") {
            SettingsSwitchRow(
                title = "Gapless + Crossfade",
                subtitle = "Smooth transition between consecutive tracks",
                checked = gaplessEnabled,
                onCheckedChange = { enabled ->
                    gaplessEnabled = enabled
                    PlayerSettingsPreferences.setGaplessEnabled(context, enabled)
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Crossfade duration",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${crossfadeSec}s",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = crossfadeSec.toFloat(),
                onValueChange = { crossfadeSec = it.roundToInt() },
                onValueChangeFinished = {
                    PlayerSettingsPreferences.setCrossfadeSec(context, crossfadeSec)
                },
                valueRange = 0f..12f,
                steps = 11,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary
                )
            )
        }

        // Sleep Timer Card
        SettingsCard(title = "SLEEP TIMER") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Smooth 10s volume fade-out before pausing",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (sleepRemainingSec > 0) formatCountdown(sleepRemainingSec) else "Off",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            val options = listOf(0, 15, 30, 45, 60)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { min ->
                    val active = (min == 0 && sleepRemainingSec == 0) ||
                        (min > 0 && ((sleepRemainingSec + 59) / 60) == min)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable { onSetSleepTimerMinutes(min) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (min == 0) "Off" else "${min}m",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (active) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Backend Server URL + Live Ping
        SettingsCard(title = "BACKEND SERVER") {
            OutlinedTextField(
                value = backendUrl,
                onValueChange = { backendUrl = it },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                label = { Text("API Base URL") },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = pingStatus,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = when (pingOk) {
                        true -> MaterialTheme.colorScheme.primary
                        false -> MaterialTheme.colorScheme.error
                        null -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Button(
                    enabled = !pinging,
                    onClick = {
                        val normalized = PlayerSettingsPreferences.normalizeBaseUrl(backendUrl)
                        backendUrl = normalized
                        PlayerSettingsPreferences.setBackendUrl(context, normalized)
                        pinging = true
                        pingStatus = "Pinging..."
                        pingOk = null
                        scope.launch {
                            val result = PlayerSettingsPreferences.pingBackendHealth(normalized)
                            pingOk = result.ok
                            pingStatus = result.message
                            pinging = false
                        }
                    },
                    shape = CircleShape
                ) {
                    Text(
                        text = if (pinging) "Testing..." else "Save & Ping",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Library Cleanup, Bluetooth Resume & JSON Backup Card
        // Account & Cloud Sync (2-user AWS SQLite DB)
        SettingsCard(title = "ACCOUNT & SYNC") {
            if (syncSession == null) {
                Text(
                    text = "Sign in with Username + PIN (auto-creates account on first login). Syncs playlists & play history across phones.",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = syncUserInput,
                    onValueChange = { syncUserInput = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text("Username") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = syncPinInput,
                    onValueChange = { syncPinInput = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text("PIN (4+ chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = !syncBusy && syncUserInput.trim().length >= 2 && syncPinInput.trim().length >= 4,
                    onClick = { onCloudSignIn(syncUserInput, syncPinInput) },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (syncBusy) "Connecting…" else "Sign In / Create Account",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                val syncedText = if (syncSession.lastSyncedMs > 0L) {
                    SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(syncSession.lastSyncedMs))
                } else {
                    "Not synced yet"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "@${syncSession.username}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Last sync: $syncedText",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onCloudLogout) {
                        Text("Logout", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        enabled = !syncBusy,
                        onClick = onCloudPushNow,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (syncBusy) "Syncing…" else "Upload Sync", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        enabled = !syncBusy,
                        onClick = onCloudPullNow,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Restore", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Smart Recommendation Brain (YT Radio + Cloud-Synced Taste Profile)
        SettingsCard(title = "SMART BRAIN") {
            SettingsSwitchRow(
                title = "Smart Autoplay (Radio Brain)",
                subtitle = "Queue similar tracks when your manual queue ends using YT Music Radio & your synced Day/Night taste",
                checked = smartAutoplay,
                onCheckedChange = {
                    smartAutoplay = it
                    PlayerSettingsPreferences.setSmartAutoplayEnabled(context, it)
                }
            )
            TextButton(onClick = onResetTasteProfile) {
                Text(
                    text = "Reset Taste Profile",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        // Killer Feature: Smart Auto-Offline Engine
        SettingsCard(title = "AUTO-OFFLINE") {
            SettingsSwitchRow(
                title = "Auto-download playlist songs",
                subtitle = "Save online tracks offline when added to any playlist",
                checked = autoDlPlaylist,
                onCheckedChange = {
                    autoDlPlaylist = it
                    PlayerSettingsPreferences.setAutoDownloadPlaylistEnabled(context, it)
                }
            )
            SettingsSwitchRow(
                title = "Auto-save played songs (30s)",
                subtitle = "Download online track after playing for 30 seconds",
                checked = autoSave30s,
                onCheckedChange = {
                    autoSave30s = it
                    PlayerSettingsPreferences.setAutoSave30sEnabled(context, it)
                    onAutoSave30sChange(it)
                }
            )
            SettingsSwitchRow(
                title = "Wi-Fi only for auto-offline",
                subtitle = "Avoid using mobile data for automatic downloads",
                checked = autoWifiOnly,
                onCheckedChange = {
                    autoWifiOnly = it
                    PlayerSettingsPreferences.setAutoOfflineWifiOnly(context, it)
                }
            )
        }

        SettingsCard(title = "LIBRARY & BACKUP") {
            SettingsSwitchRow(
                title = "Hide short clips (< 30s)",
                subtitle = "Skip voice notes, ringtones & call recordings",
                checked = hideShortClips,
                onCheckedChange = {
                    hideShortClips = it
                    PlayerSettingsPreferences.setHideShortClipsEnabled(context, it)
                    onHideShortClipsChange(it)
                }
            )
            SettingsSwitchRow(
                title = "Bluetooth & headset auto-resume",
                subtitle = "Resume queued song when earbuds connect",
                checked = btAutoResume,
                onCheckedChange = {
                    btAutoResume = it
                    PlayerSettingsPreferences.setBluetoothAutoResumeEnabled(context, it)
                }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { exportLauncher.launch("pixel-player-backup.json") },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Export JSON", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Restore JSON", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        content()
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.size(10.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

private fun formatCountdown(totalSec: Int): String {
    val safe = totalSec.coerceAtLeast(0)
    return "%d:%02d".format(safe / 60, safe % 60)
}
