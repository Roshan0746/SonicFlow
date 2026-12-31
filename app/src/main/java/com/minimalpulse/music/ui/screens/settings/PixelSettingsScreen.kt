package com.minimalpulse.music.ui.screens.settings

import android.widget.Toast
import android.net.Uri
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimalpulse.music.BuildConfig
import com.minimalpulse.music.ui.components.AccountSettingsAvatar
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import android.app.Activity
import com.minimalpulse.music.core.auth.GoogleSignInHelper
import com.minimalpulse.music.core.backup.BackupHelper
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import com.minimalpulse.music.core.prefs.SavedOfflineStore
import com.minimalpulse.music.core.prefs.PlayHistoryStore
import com.minimalpulse.music.core.sync.CloudSyncSession
import com.minimalpulse.music.core.sync.CloudSyncClient
import com.minimalpulse.music.core.update.OtaUpdateHelper
import com.minimalpulse.music.core.update.OtaUpdateInfo
import com.minimalpulse.music.core.update.ReleaseChangelogItem
import com.minimalpulse.music.data.download.OfflineStorageCleaner
import com.minimalpulse.music.data.remote.YouTubeNewPipeExtractor
import com.minimalpulse.music.ui.components.OtaUpdateDialog
import com.minimalpulse.music.ui.components.bouncyPress
import com.minimalpulse.music.ui.theme.PixelPalette
import com.minimalpulse.music.ui.theme.PixelShapes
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
 * - Tightly grouped tonal cards with sliding pill selectors & calibrated haptics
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
    offlineOnly: Boolean = false,
    onOfflineOnlyChange: (Boolean) -> Unit = {},
    offlineStorageCapMb: Int = 0,
    onOfflineStorageCapChange: (Int) -> Unit = {},
    syncSession: CloudSyncSession? = null,
    syncBusy: Boolean = false,
    onCloudSignIn: (String, String, String) -> Unit = { _, _, _ -> },
    onGoogleSignIn: (String, String, String, String?) -> Unit = { _, _, _, _ -> },
    onCloudPushNow: () -> Unit = {},
    onCloudPullNow: () -> Unit = {},
    onCloudLogout: () -> Unit = {},
    onReplayTour: () -> Unit = {},
    onResetTasteProfile: () -> Unit = {},
    onClearAllOffline: () -> Unit = {},
    onBackupRestored: () -> Unit,
    onBack: () -> Unit,
    hazeState: HazeState? = null
) {
    val context = LocalContext.current
    var settingsPage by remember { mutableStateOf("hub") }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var autoMatchArt by remember { mutableStateOf(PlayerSettingsPreferences.isAutoMatchArtEnabled(context)) }
    var externalEqEnabled by remember { mutableStateOf(PlayerSettingsPreferences.isExternalEqEnabled(context)) }
    var gaplessEnabled by remember { mutableStateOf(PlayerSettingsPreferences.isGaplessEnabled(context)) }
    var hideShortClips by remember { mutableStateOf(PlayerSettingsPreferences.isHideShortClipsEnabled(context)) }
    var audioQuality by remember { mutableStateOf(PlayerSettingsPreferences.getAudioQuality(context)) }
    var downloadNotifMode by remember { mutableStateOf(PlayerSettingsPreferences.getDownloadNotifMode(context)) }
    var devTapCount by remember { mutableStateOf(0) }
    var devModeUnlocked by remember { mutableStateOf(false) }
    val usedOfflineBytes by produceState(initialValue = 0L, offlineStorageCapMb) {
        value = OfflineStorageCleaner.getOfflineAudioBytes(context)
    }
    var showClearOfflineStep1 by remember { mutableStateOf(false) }
    var showClearOfflineStep2 by remember { mutableStateOf(false) }
    var otaChecking by remember { mutableStateOf(false) }
    var otaUpdateInfo by remember { mutableStateOf<OtaUpdateInfo?>(null) }
    var otaDownloading by remember { mutableStateOf(false) }
    var otaProgress by remember { mutableFloatStateOf(0f) }
    var otaDownloadedBytes by remember { mutableLongStateOf(0L) }
    var otaTotalBytes by remember { mutableLongStateOf(0L) }
    var showChangelogDialog by remember { mutableStateOf(false) }
    var changelogLoading by remember { mutableStateOf(false) }
    var changelogItems by remember { mutableStateOf<List<ReleaseChangelogItem>>(emptyList()) }
    var changelogError by remember { mutableStateOf<String?>(null) }
    var btAutoResume by remember { mutableStateOf(PlayerSettingsPreferences.isBluetoothAutoResumeEnabled(context)) }
    var autoDlPlaylist by remember { mutableStateOf(PlayerSettingsPreferences.isAutoDownloadPlaylistEnabled(context)) }
    var autoSave30s by remember { mutableStateOf(PlayerSettingsPreferences.isAutoSave30sEnabled(context)) }
    var autoWifiOnly by remember { mutableStateOf(PlayerSettingsPreferences.isAutoOfflineWifiOnly(context)) }
    var smartAutoplay by remember { mutableStateOf(PlayerSettingsPreferences.isSmartAutoplayEnabled(context)) }
    var crossfadeSec by remember { mutableIntStateOf(PlayerSettingsPreferences.getCrossfadeSec(context)) }
    var automixMode by remember { mutableStateOf(PlayerSettingsPreferences.getAutomixMode(context)) }
    var backendUrl by remember { mutableStateOf(PlayerSettingsPreferences.getBackendUrl(context)) }
    var pingStatus by remember { mutableStateOf("Checking server…") }
    var pingOk by remember { mutableStateOf<Boolean?>(null) }
    var pinging by remember { mutableStateOf(false) }
    var syncNameInput by remember { mutableStateOf("") }
    var syncPhoneInput by remember { mutableStateOf("") }
    var syncPinInput by remember { mutableStateOf("") }
    var advancedExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val url = PlayerSettingsPreferences.normalizeBaseUrl(backendUrl)
        pinging = true
        val result = PlayerSettingsPreferences.pingBackendHealth(url)
        pingOk = result.ok
        pingStatus = result.message
        pinging = false
    }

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

    LaunchedEffect(settingsPage) { scrollState.scrollTo(0) }
    BackHandler(enabled = true) {
        if (settingsPage != "hub") settingsPage = "hub" else onBack()
    }

    val syncDotColor by animateColorAsState(
        targetValue = if (syncSession != null) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
        animationSpec = tween(220),
        label = "syncDotColor"
    )
    val chevronRotationState = animateFloatAsState(
        targetValue = if (advancedExpanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
        label = "advancedChevronRot"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (hazeState != null) Modifier.haze(state = hazeState) else Modifier)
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
                        .bouncyPress(
                            scale = 0.90f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = {
                                if (settingsPage != "hub") settingsPage = "hub" else onBack()
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
                val headerTitle = when (settingsPage) {
                    "appearance" -> "Appearance"
                    "playback" -> "Playback"
                    "storage" -> "Downloads & Storage"
                    "server" -> "Backup & Local Data"
                    "replay" -> "Your Replay"
                    "about" -> "About"
                    else -> "Settings"
                }
                val headerSub = when (settingsPage) {
                    "appearance" -> "Theme, adaptive color & OLED"
                    "playback" -> "Crossfade, quality & EQ"
                    "storage" -> "Auto-save, offline & alerts"
                    "server" -> "Live backend & JSON backup"
                    "replay" -> "Most played songs & artists"
                    "about" -> "Creator, links & open-source stack"
                    else -> "Sync, updates & preferences"
                }
                Column {
                    Text(
                        text = headerTitle,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = headerSub,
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
                            .background(syncDotColor)
                    )
                    Text(
                        text = if (syncSession != null) "Synced" else "Local",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = syncDotColor
                    )
                }
            }
        }

        AnimatedContent(
            targetState = settingsPage,
            transitionSpec = {
                val goingForward = targetState != "hub"
                val slideIn = slideInHorizontally(
                    animationSpec = tween(220)
                ) { width -> if (goingForward) width / 3 else -width / 3 }
                val slideOut = slideOutHorizontally(
                    animationSpec = tween(200)
                ) { width -> if (goingForward) -width / 4 else width / 3 }
                (slideIn + fadeIn(animationSpec = tween(200))) togetherWith
                    (slideOut + fadeOut(animationSpec = tween(160)))
            },
            label = "settingsPageTransition"
        ) { activePage ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
        // 1. HERO ACCOUNT & CLOUD SYNC CARD (TOP)
        if (activePage == "hub") {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(PixelShapes.HeroCard)
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f),
                            MaterialTheme.colorScheme.surfaceContainer
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                    shape = PixelShapes.HeroCard
                )
                .padding(16.dp)
        ) {
            AnimatedContent(
                targetState = syncSession,
                transitionSpec = {
                    (fadeIn(tween(240)) + slideInVertically(tween(260)) { it / 6 })
                        .togetherWith(fadeOut(tween(160)) + slideOutVertically(tween(180)) { -it / 8 })
                },
                label = "accountCardTransition"
            ) { session ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (session == null) {
                    val googleInteraction = remember { MutableInteractionSource() }
                    val googlePressed by googleInteraction.collectIsPressedAsState()
                    val googleScale by animateFloatAsState(
                        targetValue = if (googlePressed) 0.96f else 1f,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
                        label = "googleBtnScale"
                    )
                    Text(
                        text = "ACCOUNT & CLOUD SYNC",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "One-tap Google Sign-In to auto-sync your playlists, offline songs & listening history across phones. Playback works without login too.",
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        enabled = !syncBusy,
                        interactionSource = googleInteraction,
                        onClick = {
                            val activity = context as? Activity
                            if (activity == null) {
                                Toast.makeText(context, "Unable to open Google Sign-In.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            scope.launch {
                                GoogleSignInHelper.signIn(activity)
                                    .onSuccess { auth ->
                                        onGoogleSignIn(auth.idToken, auth.email, auth.displayName, auth.photoUrl)
                                    }
                                    .onFailure { err ->
                                        Toast.makeText(context, err.message ?: "Google Sign-In failed.", Toast.LENGTH_SHORT).show()
                                    }
                            }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .graphicsLayer {
                                scaleX = googleScale
                                scaleY = googleScale
                            }
                    ) {
                        if (syncBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Signing in…", fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "G",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF4285F4)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Continue with Google", fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    val syncedText = if (session.lastSyncedMs > 0L) {
                        SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(session.lastSyncedMs))
                    } else {
                        "Ready to sync"
                    }
                    val shownName = session.displayName.takeIf { it.isNotBlank() } ?: "@${session.username}"
                    val subLine = when {
                        session.email.isNotBlank() -> "${session.email} • $syncedText"
                        session.phone.isNotBlank() -> "${session.phone} • $syncedText"
                        else -> "$syncedText • $playlistCount playlist(s)"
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
                            AccountSettingsAvatar(
                                userDisplayName = shownName,
                                photoUrl = session.photoUrl,
                                onClick = {},
                                size = 46.dp
                            )
                            Column {
                                Text(
                                    text = shownName,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = subLine,
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        }

                    }

                    val syncPending = CloudSyncClient.isPending(context)
                    val offlineCount = remember(syncSession?.lastSyncedMs, playlistCount) {
                        SavedOfflineStore.load(context).size
                    }
                    val historyCount = remember(syncSession?.lastSyncedMs, playlistCount) {
                        PlayHistoryStore.load(context).size
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (syncPending) Color(0xFFFFB74D) else Color(0xFF66BB6A))
                            )
                            Text(
                                text = "$playlistCount playlists",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "$offlineCount offline",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$historyCount history",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            }
        }

        }

        // HUB MENU (Clean drill-down categories + App Updates directly visible on Hub)
        if (activePage == "hub") {
            val hubReplay = remember { PlayHistoryStore.load(context) }
            val hubTotalPlays = remember(hubReplay) { hubReplay.sumOf { it.playCount } }
            val hubEstMin = remember(hubReplay) {
                hubReplay.sumOf { entry ->
                    val dMin = if (entry.track.durationMs > 0L) (entry.track.durationMs / 60_000.0) else 3.5
                    (dMin * entry.playCount).toInt()
                }.coerceAtLeast(if (hubReplay.isNotEmpty()) 1 else 0)
            }
            val hubTopArtist = remember(hubReplay) {
                hubReplay
                    .groupBy { it.track.artist.substringBefore(",").substringBefore("&").trim().ifBlank { "Unknown" } }
                    .maxByOrNull { (_, list) -> list.sumOf { it.playCount } }
                    ?.key ?: "Start listening"
            }

            SettingsNavRowCard(
                icon = Icons.Rounded.GraphicEq,
                title = "Your Replay",
                subtitle = if (hubReplay.isNotEmpty()) "$hubTotalPlays plays • ~${hubEstMin}m • Top: $hubTopArtist" else "Play songs to unlock stats",
                onClick = { settingsPage = "replay" }
            )

            Text(
                text = "PREFERENCES",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp, top = 2.dp)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PixelShapes.Card)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            ) {
                SettingsNavItem(
                    icon = Icons.Rounded.Palette,
                    title = "Appearance",
                    subtitle = "${themeMode.name.lowercase().replaceFirstChar { it.uppercase() }} • Adaptive album colors",
                    onClick = { settingsPage = "appearance" }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bouncyPress(
                            scale = 0.98f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = {
                                onThemeModeChange(if (isDark) ThemeMode.LIGHT else ThemeMode.DARK)
                            }
                        )
                        .padding(horizontal = 15.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(PixelShapes.RowArt)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DarkMode,
                            contentDescription = "Dark Mode",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Dark Mode",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isDark) "On • Switch to light theme" else "Off • Switch to dark theme",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = isDark,
                        onCheckedChange = { wantDark ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onThemeModeChange(if (wantDark) ThemeMode.DARK else ThemeMode.LIGHT)
                        }
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
                SettingsNavItem(
                    icon = Icons.Rounded.Equalizer,
                    title = "Playback & Crossfade",
                    subtitle = if (gaplessEnabled && crossfadeSec > 0) "Gapless • ${crossfadeSec}s crossfade" else "Gapless • Audio quality & EQ",
                    onClick = { settingsPage = "playback" }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
                SettingsNavItem(
                    icon = Icons.Rounded.Download,
                    title = "Downloads & Storage",
                    subtitle = if (offlineOnly) "Offline-Only active" else "Auto-save 30s • Limits & alerts",
                    onClick = { settingsPage = "storage" }
                )
            }
        }

        // 2. APPEARANCE (Clean 3-control card — zero manual swatches)
        if (activePage == "appearance") {
        SettingsCard(
            title = "APPEARANCE",
            trailing = if (autoMatchArt) "ADAPTIVE" else if (isDark) "GRAPHITE" else "LIGHT"
        ) {
            SlidingPillSelector(
                labels = ThemeMode.entries.map { it.label },
                selectedIndex = ThemeMode.entries.indexOf(themeMode).coerceAtLeast(0),
                containerShape = CircleShape,
                onSelect = { idx ->
                    ThemeMode.entries.getOrNull(idx)?.let(onThemeModeChange)
                }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            SettingsSwitchRow(
                title = "Adaptive Album Color",
                subtitle = if (autoMatchArt) {
                    "Shift Material You palette per playing song"
                } else {
                    "Static neutral Graphite dark / minimal Light"
                },
                checked = autoMatchArt,
                onCheckedChange = { enabled ->
                    autoMatchArt = enabled
                    PlayerSettingsPreferences.setAutoMatchArtEnabled(context, enabled)
                    onAutoMatchArtChange(enabled)
                    if (!enabled) onPaletteChange(PixelPalette.GRAPHITE)
                }
            )

            SettingsSwitchRow(
                title = "OLED Pure Black",
                subtitle = if (isDark) "True #000000 dark canvas" else "Switch to Dark Mode to enable",
                checked = isDark && oledPureBlack,
                enabled = isDark,
                onCheckedChange = onOledChange
            )

            // V105: In-app Launcher Icon Picker (Dark / Light / Warm / M3 Adaptive)
            var selectedIcon by remember {
                mutableStateOf(com.minimalpulse.music.core.prefs.AppIconManager.getSelectedIcon(context))
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PixelShapes.Card)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 15.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "App Icon",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Matches your splash screen. M3 You uses wallpaper colors on Android 12+.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    com.minimalpulse.music.core.prefs.PixelAppIcon.entries.forEach { iconOpt ->
                        val isSelected = selectedIcon == iconOpt
                        val previewBg = when (iconOpt) {
                            com.minimalpulse.music.core.prefs.PixelAppIcon.DARK -> androidx.compose.ui.graphics.Color(0xFF1B1412)
                            com.minimalpulse.music.core.prefs.PixelAppIcon.LIGHT -> androidx.compose.ui.graphics.Color(0xFFFBF6F3)
                            com.minimalpulse.music.core.prefs.PixelAppIcon.WARM -> androidx.compose.ui.graphics.Color(0xFFC9734B)
                            com.minimalpulse.music.core.prefs.PixelAppIcon.ADAPTIVE -> MaterialTheme.colorScheme.primaryContainer
                        }
                        val barCols = when (iconOpt) {
                            com.minimalpulse.music.core.prefs.PixelAppIcon.DARK -> listOf(
                                androidx.compose.ui.graphics.Color(0xFFF4BFA3),
                                androidx.compose.ui.graphics.Color(0xFFFFDBCA),
                                androidx.compose.ui.graphics.Color(0xFFE6946B),
                                androidx.compose.ui.graphics.Color(0xFFB5613A)
                            )
                            com.minimalpulse.music.core.prefs.PixelAppIcon.LIGHT -> listOf(
                                androidx.compose.ui.graphics.Color(0xFFD98A65),
                                androidx.compose.ui.graphics.Color(0xFFB5613A),
                                androidx.compose.ui.graphics.Color(0xFFC9734B),
                                androidx.compose.ui.graphics.Color(0xFF8F4A2A)
                            )
                            com.minimalpulse.music.core.prefs.PixelAppIcon.WARM -> listOf(
                                androidx.compose.ui.graphics.Color(0xFFFFEADF),
                                androidx.compose.ui.graphics.Color(0xFFFFFFFF),
                                androidx.compose.ui.graphics.Color(0xFFFFF2EA),
                                androidx.compose.ui.graphics.Color(0xFFF4C7AE)
                            )
                            com.minimalpulse.music.core.prefs.PixelAppIcon.ADAPTIVE -> listOf(
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                                MaterialTheme.colorScheme.onPrimaryContainer,
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.56f)
                            )
                        }
                        val borderColor = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(PixelShapes.RowArt)
                                .background(MaterialTheme.colorScheme.surface)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = borderColor,
                                    shape = PixelShapes.RowArt
                                )
                                .bouncyPress(
                                    scale = 0.94f,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    onClick = {
                                        if (selectedIcon != iconOpt) {
                                            selectedIcon = iconOpt
                                            com.minimalpulse.music.core.prefs.AppIconManager.applyIcon(context, iconOpt)
                                            android.widget.Toast.makeText(
                                                context,
                                                "App icon set to ${iconOpt.label}",
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                )
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(previewBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    listOf(10.dp, 22.dp, 16.dp, 7.dp).forEachIndexed { idx, h ->
                                        Box(
                                            modifier = Modifier
                                                .width(4.dp)
                                                .height(h)
                                                .clip(CircleShape)
                                                .background(barCols[idx])
                                        )
                                    }
                                }
                            }
                            Text(
                                text = iconOpt.label,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        }

        // 3. SMART BRAIN & AUDIO
        if (activePage == "playback") {
        SettingsCard(
            title = "SMART BRAIN & AUDIO",
            trailing = "Reset taste",
            onTrailingClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onResetTasteProfile()
            }
        ) {
            SettingsSwitchRow(
                title = "Autoplay",
                subtitle = "Synced Day/Night taste picks next song",
                checked = smartAutoplay,
                onCheckedChange = {
                    smartAutoplay = it
                    PlayerSettingsPreferences.setSmartAutoplayEnabled(context, it)
                }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            SettingsSwitchRow(
                title = "Poweramp EQ / Audio Effects",
                subtitle = if (externalEqEnabled) "Session broadcast active" else "Broadcast paused",
                checked = externalEqEnabled,
                onCheckedChange = {
                    externalEqEnabled = it
                    PlayerSettingsPreferences.setExternalEqEnabled(context, it)
                }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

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

        }

        // 4. AUTO-OFFLINE & LIBRARY
        if (activePage == "storage") {
        SettingsCard(title = "AUTO-OFFLINE & LIBRARY") {
            SettingsSwitchRow(
                title = "Offline-Only Mode",
                subtitle = "Play only local & downloaded songs",
                checked = offlineOnly,
                onCheckedChange = onOfflineOnlyChange
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            val usedLabel = if (usedOfflineBytes >= 1024L * 1024L * 1024L) {
                String.format(Locale.US, "%.2f GB used", usedOfflineBytes / (1024.0 * 1024.0 * 1024.0))
            } else {
                String.format(Locale.US, "%.1f MB used", usedOfflineBytes / (1024.0 * 1024.0))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Smart Storage Cap",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = usedLabel,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                )
            }
            val capOptions = listOf(2048 to "2 GB", 5120 to "5 GB", 10240 to "10 GB", 0 to "Unlimited")
            val selectedCapIdx = capOptions.indexOfFirst { it.first == offlineStorageCapMb }.let { if (it >= 0) it else 3 }
            SlidingPillSelector(
                labels = capOptions.map { it.second },
                selectedIndex = selectedCapIdx,
                containerShape = PixelShapes.RowArt,
                onSelect = { idx ->
                    capOptions.getOrNull(idx)?.first?.let(onOfflineStorageCapChange)
                }
            )
            Text(
                text = "Removes oldest Auto downloads when full • Saved & phone songs stay safe",
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            SettingsSwitchRow(
                title = "Auto-download playlist songs",
                subtitle = "Download songs when added to playlist",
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PixelShapes.Input)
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

        }

        // 5. YOUR REPLAY (Audio Stats)
        if (activePage == "replay") {
        val replayEntries = remember {
            com.minimalpulse.music.core.prefs.PlayHistoryStore.load(context)
        }
        if (replayEntries.isNotEmpty()) {
            val totalPlays = remember(replayEntries) { replayEntries.sumOf { it.playCount } }
            val estMinutes = remember(replayEntries) {
                replayEntries.sumOf { entry ->
                    val dMin = if (entry.track.durationMs > 0L) (entry.track.durationMs / 60_000.0) else 3.5
                    (dMin * entry.playCount).toInt()
                }.coerceAtLeast(1)
            }
            val topTracks = remember(replayEntries) {
                replayEntries.sortedByDescending { it.playCount }.take(5)
            }
            val topArtists = remember(replayEntries) {
                replayEntries
                    .groupBy { it.track.artist.substringBefore(",").substringBefore("&").trim().ifBlank { "Unknown" } }
                    .mapValues { (_, list) -> list.sumOf { it.playCount } }
                    .entries.sortedByDescending { it.value }
                    .take(3)
            }
            SettingsCard(
                title = "YOUR REPLAY",
                trailing = "$totalPlays plays • ~${estMinutes}m"
            ) {
                topTracks.forEachIndexed { idx, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${idx + 1}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.track.title,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.track.artist,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${item.playCount}×",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                        )
                    }
                }
                if (topArtists.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        topArtists.forEach { (artist, plays) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$artist • $plays",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        } else {
            SettingsCard(
                title = "YOUR REPLAY",
                trailing = "0 plays"
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 22.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Text(
                        text = "Your Replay awaits",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Play a few songs and your top tracks, artists, and listening minutes will appear here.",
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = { settingsPage = "hub" },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Text(
                            text = "Back to Settings",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        }

        // 6. PLAYBACK & CROSSFADE (Sleep Timer moved to Now Playing 3-dot menu)
        if (activePage == "playback") {
        SettingsCard(
            title = "PLAYBACK & CROSSFADE",
            trailing = if (gaplessEnabled && crossfadeSec > 0) "Gapless • ${crossfadeSec}s" else if (gaplessEnabled) "Gapless" else "Off"
        ) {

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
                AnimatedContent(
                    targetState = when (audioQuality) {
                        "LOW" -> "~48–64 kbps"
                        "MEDIUM" -> "~96 kbps"
                        else -> "Best available"
                    },
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                    label = "qualityHint"
                ) { hint ->
                    Text(
                        text = hint,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                    )
                }
            }

            val qualityOptions = listOf("HIGH" to "High", "MEDIUM" to "Medium", "LOW" to "Low")
            val selectedQualityIdx = qualityOptions.indexOfFirst { it.first == audioQuality }.coerceAtLeast(0)
            SlidingPillSelector(
                labels = qualityOptions.map { it.second },
                selectedIndex = selectedQualityIdx,
                containerShape = PixelShapes.RowArt,
                onSelect = { idx ->
                    val chosenKey = qualityOptions[idx].first
                    audioQuality = chosenKey
                    PlayerSettingsPreferences.setAudioQuality(context, chosenKey)
                    YouTubeNewPipeExtractor.preferredQuality = chosenKey
                }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            SettingsSwitchRow(
                title = "Gapless + Crossfade",
                subtitle = "Smooth gapless fade between songs",
                checked = gaplessEnabled,
                onCheckedChange = {
                    gaplessEnabled = it
                    PlayerSettingsPreferences.setGaplessEnabled(context, it)
                }
            )
            AnimatedVisibility(
                visible = gaplessEnabled,
                enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(180)),
                exit = shrinkVertically(spring(dampingRatio = 0.90f, stiffness = Spring.StiffnessMedium)) + fadeOut(tween(120))
            ) {
                Column {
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
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                        )
                    }
                    Slider(
                        value = crossfadeSec.toFloat(),
                        onValueChange = { raw ->
                            val rounded = raw.roundToInt()
                            if (rounded != crossfadeSec) {
                                crossfadeSec = rounded
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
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
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Vocal-safe Automix mode",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "AUTO" to "Auto",
                            "FAST" to "Fast 3s",
                            "SMOOTH" to "Smooth 7s"
                        ).forEach { (key, label) ->
                            val selected = automixMode == key
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceContainerHighest
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                        CircleShape
                                    )
                                    .clickable {
                                        automixMode = key
                                        PlayerSettingsPreferences.setAutomixMode(context, key)
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        }

        // 5a. OFFLINE ALERTS (Silent by default — no shade spam)
        if (activePage == "storage") {
        SettingsCard(
            title = "OFFLINE ALERTS",
            trailing = when (downloadNotifMode) {
                "OFF" -> "SILENT"
                "ALL" -> "ALL"
                else -> "ERRORS ONLY"
            }
        ) {
            SlidingPillSelector(
                labels = listOf("Errors", "Silent", "All"),
                selectedIndex = when (downloadNotifMode) {
                    "OFF" -> 1
                    "ALL" -> 2
                    else -> 0
                },
                containerShape = CircleShape,
                onSelect = { idx ->
                    val next = when (idx) {
                        1 -> "OFF"
                        2 -> "ALL"
                        else -> "ERRORS_ONLY"
                    }
                    downloadNotifMode = next
                    PlayerSettingsPreferences.setDownloadNotifMode(context, next)
                }
            )
            Text(
                text = when (downloadNotifMode) {
                    "OFF" -> "Silent background saving. Check Downloads inside app."
                    "ALL" -> "Shows a notification for every saved song and any failure."
                    else -> "Zero spam on success; alerts only if a download fails."
                },
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        }

        // 5b. APP UPDATES (GitHub Releases OTA — directly visible on Settings Hub!)
        if (activePage == "hub") {
        SettingsCard(
            title = "APP UPDATES",
            trailing = "v${BuildConfig.VERSION_NAME}"
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PixelShapes.Input)
                        .clickable {
                            devTapCount += 1
                            if (!devModeUnlocked) {
                                val left = 7 - devTapCount
                                if (left <= 0) {
                                    devModeUnlocked = true
                                    Toast.makeText(context, "Developer server settings unlocked", Toast.LENGTH_SHORT).show()
                                } else if (left <= 3) {
                                    Toast.makeText(context, "$left taps left to unlock Dev URL", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                ) {
                    Text(
                        text = if (otaChecking) "Checking GitHub..." else "Pixel Player Updater",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Direct updates from GitHub Releases",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .bouncyPress(
                            scale = 0.92f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = {
                                showChangelogDialog = true
                                changelogLoading = true
                                changelogError = null
                                scope.launch {
                                    val res = OtaUpdateHelper.fetchRecentChangelogs(10)
                                    changelogLoading = false
                                    res.onSuccess { items -> changelogItems = items }
                                        .onFailure { err -> changelogError = err.message ?: "Failed to load" }
                                }
                            }
                        )
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "What's new",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .bouncyPress(
                            scale = 0.92f,
                            enabled = !otaChecking && !otaDownloading,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = {
                                otaChecking = true
                                scope.launch {
                                    val res = OtaUpdateHelper.checkForUpdate(context)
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
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = otaChecking,
                        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
                        label = "otaCheckBtn"
                    ) { checking ->
                        if (checking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text(
                                text = "Check update",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
                }
            }
        }

        }

        if (activePage == "hub") {
            Text(
                text = "SYSTEM",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp, top = 2.dp)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PixelShapes.Card)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            ) {
                SettingsNavItem(
                    icon = Icons.Rounded.Cloud,
                    title = "Backup & Local Data",
                    subtitle = "Save or restore your JSON backup",
                    onClick = { settingsPage = "server" }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
                SettingsNavItem(
                    icon = Icons.Rounded.Explore,
                    title = "Replay App Tour",
                    subtitle = "Walk through the 7-step spotlight guide",
                    onClick = onReplayTour
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
                SettingsNavItem(
                    icon = Icons.Rounded.Info,
                    title = "About Pixel Player",
                    subtitle = "Creator • Open-source stack • Updates",
                    badgeText = "v${com.minimalpulse.music.BuildConfig.VERSION_NAME}",
                    onClick = { settingsPage = "about" }
                )
            }

            if (syncSession != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PixelShapes.Card)
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.10f))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.24f),
                            shape = PixelShapes.Card
                        )
                        .bouncyPress(scale = 0.96f, onClick = { showLogoutConfirm = true })
                        .padding(vertical = 15.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = "Log Out",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Log Out",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (showLogoutConfirm && syncSession != null) {
                com.minimalpulse.music.ui.components.PixelLogoutConfirmSheet(
                    displayName = syncSession.displayName.ifBlank { syncSession.username },
                    accountSubtitle = syncSession.email.ifBlank { "Google account connected" },
                    onDismiss = { showLogoutConfirm = false },
                    onConfirmLogout = onCloudLogout
                )
            }
        }

        // 6. COLLAPSIBLE ADVANCED (Backend Server + JSON Backup)
        if (activePage == "server") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(PixelShapes.Card)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                    shape = PixelShapes.Card
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PixelShapes.Input)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        advancedExpanded = !advancedExpanded
                    },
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
                        text = if (devModeUnlocked) "Dev Server & JSON Backup" else "JSON Backup & Status",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Expand advanced",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer {
                        rotationZ = chevronRotationState.value
                    }
                )
            }

            AnimatedVisibility(
                visible = advancedExpanded,
                enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(180)),
                exit = shrinkVertically(spring(dampingRatio = 0.90f, stiffness = Spring.StiffnessMedium)) + fadeOut(tween(120))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    if (devModeUnlocked) {
                        OutlinedTextField(
                            value = backendUrl,
                            onValueChange = { backendUrl = it },
                            singleLine = true,
                            shape = PixelShapes.Input,
                            label = { Text("API Base URL") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = if (pingOk == false) "Server: Checking..." else "Server: Connected",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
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
                                text = if (pinging) "Checking…" else if (devModeUnlocked) "Save & Ping" else "Refresh",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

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

        }

        // 7. ABOUT SUB-PAGE
        if (activePage == "about") {
            PixelAboutSection(context = context)
        }

            }
        }
        Spacer(modifier = Modifier.height(108.dp))
    }

    if (showChangelogDialog) {
        AlertDialog(
            onDismissRequest = { showChangelogDialog = false },
            shape = PixelShapes.Dialog,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Recent Changelogs", fontWeight = FontWeight.Bold) },
            text = {
                Box(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                    when {
                        changelogLoading -> {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("Loading release notes...", fontSize = 12.5.sp)
                            }
                        }
                        changelogError != null -> {
                            Text(
                                text = "Could not load changelogs: ${changelogError}",
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        changelogItems.isEmpty() -> {
                            Text("No releases found yet.", fontSize = 12.5.sp)
                        }
                        else -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                for (item in changelogItems) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                            .padding(11.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = item.name,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            if (item.publishedDate.isNotBlank()) {
                                                Text(
                                                    text = item.publishedDate,
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(
                                            text = item.notes,
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showChangelogDialog = false }) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    otaUpdateInfo?.let { info ->
        OtaUpdateDialog(
            info = info,
            isDownloading = otaDownloading,
            progress = otaProgress,
            downloadedBytes = otaDownloadedBytes,
            totalBytes = otaTotalBytes,
            onDismiss = { otaUpdateInfo = null },
            onUpdateClick = {
                otaDownloading = true
                otaProgress = 0f
                otaDownloadedBytes = 0L
                otaTotalBytes = info.sizeBytes
                scope.launch {
                    val res = OtaUpdateHelper.downloadAndInstall(context, info.apkUrl) { pct, dl, tot ->
                        otaProgress = pct
                        otaDownloadedBytes = dl
                        otaTotalBytes = tot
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
        )
    }

    if (showClearOfflineStep1) {
        AlertDialog(
            onDismissRequest = { showClearOfflineStep1 = false },
            shape = PixelShapes.Dialog,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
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
            shape = PixelShapes.Dialog,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Final confirmation") },
            text = {
                Text("Are you 100% sure? All downloaded offline audio files will be permanently removed and you'll need to re-download them.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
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

/**
 * 120Hz sliding pill selector using BoxWithConstraints + graphicsLayer translationX.
 */
@Composable
private fun SlidingPillSelector(
    labels: List<String>,
    selectedIndex: Int,
    containerShape: Shape,
    onSelect: (Int) -> Unit
) {
    if (labels.isEmpty()) return
    val clampedIdx = selectedIndex.coerceIn(0, labels.lastIndex)
    val thumbProgressState = animateFloatAsState(
        targetValue = clampedIdx.toFloat(),
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
        label = "slidingPillIndex"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(containerShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(3.dp)
    ) {
        val count = labels.size
        val slotWidth = maxWidth / count

        // Sliding active pill translated strictly in graphicsLayer
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(slotWidth)
                .graphicsLayer {
                    translationX = thumbProgressState.value * slotWidth.toPx()
                }
                .clip(containerShape)
                .background(MaterialTheme.colorScheme.primary)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            labels.forEachIndexed { idx, label ->
                val selected = idx == clampedIdx
                val textColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface,
                    animationSpec = tween(160),
                    label = "pillLabelColor"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(containerShape)
                        .bouncyPress(
                            scale = 0.94f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            showRipple = false,
                            onClick = { onSelect(idx) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = textColor,
                        maxLines = 1
                    )
                }
            }
        }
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
            .clip(PixelShapes.Card)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                shape = PixelShapes.Card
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
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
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
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PixelShapes.Input)
            .clickable(
                enabled = enabled,
                role = Role.Switch
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
            .padding(vertical = 2.dp),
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
            onCheckedChange = null, // Handled cleanly by whole-row clickable with Role.Switch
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


@Composable
private fun SettingsNavRowCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PixelShapes.Card)
            .background(MaterialTheme.colorScheme.surfaceContainer)
    ) {
        SettingsNavItem(icon = icon, title = title, subtitle = subtitle, onClick = onClick)
    }
}

@Composable
private fun SettingsNavItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bouncyPress(scale = 0.98f, haptic = HapticFeedbackType.TextHandleMove, onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(PixelShapes.RowArt)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!badgeText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = badgeText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PixelAboutSection(context: android.content.Context) {
    val openUrl: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PixelShapes.HeroCard)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 18.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(PixelShapes.CardArt)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = "Pixel Player",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(30.dp)
            )
        }
        Text(
            text = "Pixel Player",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f))
                .padding(horizontal = 11.dp, vertical = 4.dp)
        ) {
            Text(
                text = "v${com.minimalpulse.music.BuildConfig.VERSION_NAME}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Text(
            text = "Clean, ad-free Material 3 Expressive music player built for smooth 120Hz listening.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp)
        )
    }

    Text(
        text = "CREATOR & LINKS",
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, top = 2.dp)
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PixelShapes.Card)
            .background(MaterialTheme.colorScheme.surfaceContainer)
    ) {
        SettingsNavItem(
            icon = Icons.Rounded.Code,
            title = "Made by Roshan Sagvekar",
            subtitle = "github.com/Roshan0746/PixelPlayer-Releases",
            onClick = { openUrl("https://github.com/Roshan0746/PixelPlayer-Releases") }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
        SettingsNavItem(
            icon = Icons.Rounded.BugReport,
            title = "Report a Bug / Feedback",
            subtitle = "Open GitHub Issues",
            onClick = { openUrl("https://github.com/Roshan0746/PixelPlayer-Releases/issues") }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(PixelShapes.RowArt)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Privacy",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Privacy",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Zero ads • Zero trackers • Google Sync only",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    Text(
        text = "OPEN-SOURCE STACK",
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, top = 2.dp)
    )
    val stack = listOf("Jetpack Compose", "Material 3", "Media3 ExoPlayer", "Haze Blur", "Coil 3", "Room", "Hilt")
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PixelShapes.Card)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        stack.forEach { lib ->
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text(
                    text = lib,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }

    Text(
        text = "com.minimalpulse.music • Android 8.0+ (120Hz)",
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center
    )
}
