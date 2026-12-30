package com.minimalpulse.music

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.minimalpulse.music.ui.navigation.MinimalPulseAppRoot
import com.minimalpulse.music.ui.theme.MinimalPulseTheme
import com.minimalpulse.music.ui.theme.ThemePreferences
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private var sharedTextState = mutableStateOf<String?>(null)
    private var openOtaState = mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedText(intent)
    }

    private fun extractSharedText(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!shared.isNullOrBlank()) {
                sharedTextState.value = shared
            }
        }
        if (intent?.getBooleanExtra(com.minimalpulse.music.core.update.OtaUpdateHelper.EXTRA_OPEN_OTA_UPDATER, false) == true) {
            openOtaState.value = true
            intent.removeExtra(com.minimalpulse.music.core.update.OtaUpdateHelper.EXTRA_OPEN_OTA_UPDATER)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        lockHighestRefreshRate()
        extractSharedText(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        setContent {
            var themeMode by remember { mutableStateOf(ThemePreferences.getThemeMode(this)) }
            var palette by remember { mutableStateOf(ThemePreferences.getPalette(this)) }
            var oledPureBlack by remember { mutableStateOf(ThemePreferences.getOled(this)) }
            var dynamicSeedArgb by remember { mutableStateOf<Int?>(null) }
            var colorTransitionMs by remember { mutableStateOf(320) }

            MinimalPulseTheme(
                themeMode = themeMode,
                palette = palette,
                oledPureBlack = oledPureBlack,
                dynamicSeedArgb = dynamicSeedArgb,
                colorTransitionMs = colorTransitionMs
            ) {
                val pendingShare by sharedTextState
                MinimalPulseAppRoot(
                    themeMode = themeMode,
                    incomingShareText = pendingShare,
                    onConsumeIncomingShare = { sharedTextState.value = null },
                    openOtaRequested = openOtaState.value,
                    onOtaRequestConsumed = { openOtaState.value = false },
                    palette = palette,
                    oledPureBlack = oledPureBlack,
                    onThemeModeChange = {
                        colorTransitionMs = 320
                        themeMode = it
                        ThemePreferences.setThemeMode(this, it)
                    },
                    onPaletteChange = {
                        colorTransitionMs = 320
                        dynamicSeedArgb = null
                        palette = it
                        ThemePreferences.setPalette(this, it)
                    },
                    onAutoPaletteChange = {
                        colorTransitionMs = 420
                        palette = it
                        ThemePreferences.setPalette(this, it)
                    },
                    onDynamicSeedChange = { seed ->
                        colorTransitionMs = 420
                        dynamicSeedArgb = seed
                    },
                    onOledChange = {
                        colorTransitionMs = 320
                        oledPureBlack = it
                        ThemePreferences.setOled(this, it)
                    }
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun lockHighestRefreshRate() {
        val currentDisplay: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            windowManager.defaultDisplay
        }
        val activeMode = currentDisplay?.mode ?: return
        val bestMode = currentDisplay.supportedModes
            .filter {
                it.physicalWidth == activeMode.physicalWidth &&
                    it.physicalHeight == activeMode.physicalHeight
            }
            .maxByOrNull { it.refreshRate }
            ?: return

        val attrs = window.attributes
        attrs.preferredDisplayModeId = bestMode.modeId
        attrs.preferredRefreshRate = bestMode.refreshRate
        window.attributes = attrs
    }
}
