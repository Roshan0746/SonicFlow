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
            var adaptiveColorEnabled by remember { mutableStateOf(ThemePreferences.getAdaptiveColor(this)) }
            var dominantHue by remember { mutableStateOf<Float?>(null) }
            var oledPureBlack by remember { mutableStateOf(ThemePreferences.getOled(this)) }
            var colorTransitionMs by remember { mutableStateOf(360) }

            MinimalPulseTheme(
                themeMode = themeMode,
                palette = palette,
                adaptiveColorEnabled = adaptiveColorEnabled,
                dominantHue = dominantHue,
                oledPureBlack = oledPureBlack,
                colorTransitionMs = colorTransitionMs
            ) {
                val pendingShare by sharedTextState
                MinimalPulseAppRoot(
                    themeMode = themeMode,
                    incomingShareText = pendingShare,
                    onConsumeIncomingShare = { sharedTextState.value = null },
                    palette = palette,
                    adaptiveColorEnabled = adaptiveColorEnabled,
                    oledPureBlack = oledPureBlack,
                    onThemeModeChange = {
                        colorTransitionMs = 300
                        themeMode = it
                        ThemePreferences.setThemeMode(this, it)
                    },
                    onPaletteChange = {
                        colorTransitionMs = 300
                        palette = it
                        ThemePreferences.setPalette(this, it)
                    },
                    onAutoPaletteChange = {
                        colorTransitionMs = 520
                        palette = it
                    },
                    onAdaptiveColorChange = {
                        colorTransitionMs = 320
                        adaptiveColorEnabled = it
                        ThemePreferences.setAdaptiveColor(this, it)
                    },
                    onDominantHueChange = { hue ->
                        colorTransitionMs = 520
                        dominantHue = hue
                    },
                    onOledChange = {
                        colorTransitionMs = 300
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
