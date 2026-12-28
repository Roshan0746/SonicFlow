package com.minimalpulse.music.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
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
import com.minimalpulse.music.core.update.OtaUpdateInfo
import com.minimalpulse.music.core.update.OtaUpdateHelper
import com.minimalpulse.music.BuildConfig
import com.minimalpulse.music.core.backup.BackupHelper
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import com.minimalpulse.music.core.sync.CloudSyncSession
import com.minimalpulse.music.data.remote.YouTubeNewPipeExtractor
import com.minimalpulse.music.ui.theme.PixelPalette
import com.minimalpulse.music.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Redesigned Pixel Player Settings (M3 Expressive + Geist):
 * - Hero Account & Cloud Sync card right at the top
 * - 4 tightly grouped cards (Appearance, Smart Brain & Audio, Auto-Offline & Library, Playback & Timer)
 * - Collapsible Advanced card (Backend Server URL + JSON Backup)
 */
@Composable
fun PixelSettingsScreen(
    themeMode: ThemeMode,
    palette: PixelPalette,
    oledPureBlack: Boolean,
    isDark: Boolean,
    sleepRemainingSec: Int,
    playlistCount: Int = 0,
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
    onClearAllOffline: () -> Unit = {},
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
    var audioQuality by remember { mutableStateOf(PlayerSettingsPreferences.getAudioQuality(context)) }
    var showClearOfflineStep1 by remember { mutableStateOf(false) }
    var showClearOfflineStep2 by remember { mutableStateOf(false) }
    var otaChecking by remember { mutableStateOf(false) }
    var otaUpdateInfo by remember { mutableStateOf<OtaUpdateInfo?>(null) }
    var otaDownloading by remember { mutableStateOf(false) }
    var otaProgress by remember { mutableFloatStateOf(0f) }
    var btAutoResume by remember { mutableStateOf(PlayerSettingsPreferences.isBluetoothAutoResumeEnabled(context)) }
    var autoDlPlaylist by remember { mutableStateOf(PlayerSettingsPreferences.isAutoDownloadPlaylistEnabled(context)) }
    var autoSave30s by remember { mutableStateOf(PlayerSettingsPreferences.isAutoSave30sEnabled(context)) }
    var autoWifiOnly by remember { mutableStateOf(PlayerSettingsPreferences.isAutoOfflineWifiOnly(context)) }
    var smartAutoplay by remember { mutableStateOf(PlayerSettingsPreferences.isSmartAutoplayEnabled(context)) }
    var crossfadeSec by remember { mutableIntStateOf(PlayerSettingsPreferences.getCrossfadeSec(context)) }
    var backendUrl by remember { mutableStateOf(PlayerSettingsPreferences.getBackendUrl(context)) }
    var pingStatus by remember { mutableStateOf("Not pinged yet") }
    var pingOk by remember { mutableStateOf<Boolean?>(null) }
    var pinging by remember { mutableStateOf(false) }
    var syncUserInput by remember { mutableStateOf("") }
    var syncPinInput by remember { mutableStateOf("") }
    var advancedExpanded by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) { BackupHelper.exportToUri(context, uri) }
                res.onSuccess { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                    .onFailure { Toast.makeText(context, "Backup failed", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) { BackupHelper.importFromUri(context, uri) }
                res.onSuccess { payload ->
                    onBackupRestored()
                    Toast.makeText(
                        context,
                        "Restored ${payload.playlists.size} playlist(s) & ${payload.history.size} history item(s)",
                        Toast.LENGTH_SHORT
                    ).show()
                }.onFailure {
                    Toast.makeText(context, "Invalid backup file", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    BackHandler(enabled = true, onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Compact Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = "Settings",
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Sync, theme, brain & audio",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Text(
                        text = if (syncSession != null) "Synced" else "Local",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // 1. HERO ACCOUNT & CLOUD SYNC CARD (TOP)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                            MaterialTheme.colorScheme.surfaceContainer
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(26.dp)
                )
                .padding(15.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (syncSession == null) {
                    Text(
                        text = "ACCOUNT & CLOUD SYNC",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Sign in with Username + PIN (auto-creates on first login). Syncs playlists, history & Day/Night taste across phones.",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = syncUserInput,
                            onValueChange = { syncUserInput = it },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            label = { Text("Username") },
                            modifier = Modifier.weight(1.35f)
                        )
                        OutlinedTextField(
                            value = syncPinInput,
                            onValueChange = { syncPinInput = it },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            label = { Text("PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.weight(1f)
                        )
                    }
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
                        "Ready to sync"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = syncSession.username.firstOrNull()?.uppercase() ?: "R",
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                            Column {
                                Text(
                                    text = "@${syncSession.username}",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "$syncedText • $playlistCount playlist(s)",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f))
                                .clickable(onClick = onCloudLogout)
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Logout",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error
                            )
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
                            Text(
                                text = if (syncBusy) "Syncing…" else "Sync Now",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Button(
                            enabled = !syncBusy,
                            onClick = onCloudPullNow,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Restore Cloud",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // 2. APPEARANCE
        SettingsCard(
            title = "APPEARANCE",
            trailing = palette.label.uppercase(Locale.getDefault())
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    val selected = mode == themeMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable { onThemeModeChange(mode) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 12.sp,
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
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PixelPalette.entries.forEach { p ->
                    val active = p == palette
                    Box(
                        modifier = Modifier
                            .size(if (active) 38.dp else 32.dp)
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

            SettingsSwitchRow(
                title = "Auto-Match Album Art",
                subtitle = "Shift accent hue per playing song",
                checked = autoMatchArt,
                onCheckedChange = { enabled ->
                    autoMatchArt = enabled
                    PlayerSettingsPreferences.setAutoMatchArtEnabled(context, enabled)
                    onAutoMatchArtChange(enabled)
                }
            )

            SettingsSwitchRow(
                title = "OLED Pure Black",
                subtitle = if (isDark) "True #000000 dark canvas" else "Switch to Dark Mode to enable",
                checked = isDark && oledPureBlack,
                enabled = isDark,
                onCheckedChange = onOledChange
            )
        }

        // 3. SMART BRAIN & AUDIO
        SettingsCard(
            title = "SMART BRAIN & AUDIO",
            trailing = "Reset taste",
            onTrailingClick = onResetTasteProfile
        ) {
            SettingsSwitchRow(
                title = "Smart Autoplay (YT Radio)",
                subtitle = "Synced Day/Night taste picks next song",
                checked = smartAutoplay,
                onCheckedChange = {
                    smartAutoplay = it
                    PlayerSettingsPreferences.setSmartAutoplayEnabled(context, it)
                }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

            SettingsSwitchRow(
                title = "Poweramp EQ / Audio Effects",
                subtitle = if (externalEqEnabled) "Session broadcast active" else "Broadcast paused",
                checked = externalEqEnabled,
                onCheckedChange = {
                    externalEqEnabled = it
                    PlayerSettingsPreferences.setExternalEqEnabled(context, it)
                }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

            SettingsSwitchRow(
                title = "Bluetooth Auto-Resume",
                subtitle = "Resume when earbuds connect",
                checked = btAutoResume,
                onCheckedChange = {
                    btAutoResume = it
                    PlayerSettingsPreferences.setBluetoothAutoResumeEnabled(context, it)
                }
            )
        }

        // 4. AUTO-OFFLINE & LIBRARY
        SettingsCard(title = "AUTO-OFFLINE & LIBRARY") {
            SettingsSwitchRow(
                title = "Auto-download playlist songs",
                subtitle = "Save online tracks when added to playlist",
                checked = autoDlPlaylist,
                onCheckedChange = {
                    autoDlPlaylist = it
                    PlayerSettingsPreferences.setAutoDownloadPlaylistEnabled(context, it)
                }
            )
            SettingsSwitchRow(
                title = "Auto-save played songs (30s)",
                subtitle = "Download online track after 30s playback",
                checked = autoSave30s,
                onCheckedChange = {
                    autoSave30s = it
                    PlayerSettingsPreferences.setAutoSave30sEnabled(context, it)
                    onAutoSave30sChange(it)
                }
            )
            SettingsSwitchRow(
                title = "Wi-Fi only auto-offline",
                subtitle = "Protect mobile data usage",
                checked = autoWifiOnly,
                onCheckedChange = {
                    autoWifiOnly = it
                    PlayerSettingsPreferences.setAutoOfflineWifiOnly(context, it)
                }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

            SettingsSwitchRow(
                title = "Hide short clips (< 30s)",
                subtitle = "Skip voice notes & call recordings",
                checked = hideShortClips,
                onCheckedChange = {
                    hideShortClips = it
                    PlayerSettingsPreferences.setHideShortClipsEnabled(context, it)
                    onHideShortClipsChange(it)
                }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showClearOfflineStep1 = true }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Clear All Offline Downloads",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = "Double-confirmation protected • Local files safe",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Clear",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        // 5. PLAYBACK & SLEEP TIMER
        SettingsCard(
            title = "PLAYBACK & SLEEP TIMER",
            trailing = if (sleepRemainingSec > 0) formatCountdown(sleepRemainingSec) else "Off"
        ) {
            val options = listOf(0, 15, 30, 45, 60)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                options.forEach { min ->
                    val active = (min == 0 && sleepRemainingSec == 0) ||
                        (min > 0 && ((sleepRemainingSec + 59) / 60) == min)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable { onSetSleepTimerMinutes(min) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (min == 0) "Off" else "${min}m",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (active) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Audio quality (YouTube)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = when (audioQuality) {
                        "LOW" -> "~48–64 kbps"
                        "MEDIUM" -> "~96 kbps"
                        else -> "Best available"
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("HIGH" to "High", "MEDIUM" to "Medium", "LOW" to "Low").forEach { (key, label) ->
                    val active = audioQuality == key
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable {
                                audioQuality = key
                                PlayerSettingsPreferences.setAudioQuality(context, key)
                                YouTubeNewPipeExtractor.preferredQuality = key
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (active) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

            SettingsSwitchRow(
                title = "Gapless + Crossfade",
                subtitle = "Smooth transition between tracks",
                checked = gaplessEnabled,
                onCheckedChange = {
                    gaplessEnabled = it
                    PlayerSettingsPreferences.setGaplessEnabled(context, it)
                }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Crossfade duration",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${crossfadeSec}s",
                    fontSize = 12.sp,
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

        // 5b. APP UPDATES (GitHub Releases OTA)
        SettingsCard(
            title = "APP UPDATES",
            trailing = "v${BuildConfig.VERSION_NAME}"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (otaChecking) "Checking GitHub..." else "Pixel Player OTA Updater",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Direct in-place update from GitHub Releases",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable(enabled = !otaChecking && !otaDownloading) {
                            otaChecking = true
                            scope.launch {
                                val res = OtaUpdateHelper.checkForUpdate()
                                otaChecking = false
                                res.onSuccess { info ->
                                    if (info != null) {
                                        otaUpdateInfo = info
                                    } else {
                                        Toast.makeText(context, "You're on the latest version!", Toast.LENGTH_SHORT).show()
                                    }
                                }.onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        "Update check failed: ${err.message ?: "network error"}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (otaChecking) "..." else "Check",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // 6. COLLAPSIBLE ADVANCED (Backend Server + JSON Backup)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(24.dp)
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { advancedExpanded = !advancedExpanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "ADVANCED",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Backend Server & JSON Backup",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Icon(
                    imageVector = if (advancedExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Expand advanced",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = advancedExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                    OutlinedTextField(
                        value = backendUrl,
                        onValueChange = { backendUrl = it },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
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
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            enabled = !pinging,
                            onClick = {
                                val normalized = PlayerSettingsPreferences.normalizeBaseUrl(backendUrl)
                                backendUrl = normalized
                                PlayerSettingsPreferences.setBackendUrl(context, normalized)
                                pinging = true
                                pingStatus = "Pinging…"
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
                                text = if (pinging) "Testing…" else "Save & Ping",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { exportLauncher.launch("pixel_player_backup.json") },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Export JSON", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Restore JSON", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    otaUpdateInfo?.let { info ->
        AlertDialog(
            onDismissRequest = { if (!otaDownloading) otaUpdateInfo = null },
            title = { Text("Update Available: ${info.versionName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(info.notes, fontSize = 12.5.sp)
                    if (otaDownloading) {
                        LinearProgressIndicator(
                            progress = { otaProgress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Downloading ${(otaProgress * 100).toInt()}%...",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !otaDownloading,
                    onClick = {
                        otaDownloading = true
                        otaProgress = 0f
                        scope.launch {
                            val res = OtaUpdateHelper.downloadAndInstall(context, info.apkUrl) { pct ->
                                otaProgress = pct
                            }
                            otaDownloading = false
                            res.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    "OTA failed: ${err.message ?: "error"}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                ) { Text(if (otaDownloading) "Downloading..." else "Download & Update") }
            },
            dismissButton = {
                TextButton(
                    enabled = !otaDownloading,
                    onClick = { otaUpdateInfo = null }
                ) { Text("Later") }
            }
        )
    }

    if (showClearOfflineStep1) {
        AlertDialog(
            onDismissRequest = { showClearOfflineStep1 = false },
            title = { Text("Clear offline downloads?") },
            text = {
                Text("This will delete all downloaded online songs from this phone. Your local device music and playlists won't be deleted.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearOfflineStep1 = false
                        showClearOfflineStep2 = true
                    }
                ) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { showClearOfflineStep1 = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearOfflineStep2) {
        AlertDialog(
            onDismissRequest = { showClearOfflineStep2 = false },
            title = { Text("Final confirmation") },
            text = {
                Text("Are you 100% sure? All downloaded offline audio files will be permanently removed and you'll need to re-download them.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearOfflineStep2 = false
                        onClearAllOffline()
                        Toast.makeText(context, "Offline downloads cleared", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Delete All", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearOfflineStep2 = false }) { Text("Keep Songs") }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    trailing: String? = null,
    onTrailingClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                shape = RoundedCornerShape(24.dp)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (trailing != null) {
                Text(
                    text = trailing,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = if (onTrailingClick != null) {
                        Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onTrailingClick)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    } else {
                        Modifier
                    }
                )
            }
        }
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
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

private fun formatCountdown(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return String.format(Locale.getDefault(), "%02d:%02d", m, s)
}
