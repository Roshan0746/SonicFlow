package com.minimalpulse.music.ui.theme

import android.content.Context

object ThemePreferences {
    private const val PREFS_NAME = "pixel_player_prefs"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_PALETTE = "pixel_palette"
    private const val KEY_OLED = "oled_pure_black"
    private const val KEY_ADAPTIVE_COLOR = "adaptive_album_color"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getThemeMode(context: Context): ThemeMode {
        val raw = prefs(context).getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        return ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
    }

    fun setThemeMode(context: Context, mode: ThemeMode) {
        prefs(context).edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun getPalette(context: Context): PixelPalette {
        val raw = prefs(context).getString(KEY_PALETTE, PixelPalette.GRAPHITE.name)
        return PixelPalette.entries.firstOrNull { it.name == raw } ?: PixelPalette.GRAPHITE
    }

    fun setPalette(context: Context, palette: PixelPalette) {
        prefs(context).edit().putString(KEY_PALETTE, palette.name).apply()
    }

    fun getAdaptiveColor(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ADAPTIVE_COLOR, true)

    fun setAdaptiveColor(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ADAPTIVE_COLOR, enabled).apply()
    }

    fun getOled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_OLED, false)

    fun setOled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_OLED, enabled).apply()
    }
}
