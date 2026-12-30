package com.minimalpulse.music.core.prefs

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

enum class PixelAppIcon(
    val aliasSuffix: String,
    val label: String,
    val subtitle: String
) {
    DARK(".LauncherDark", "Dark", "Espresso"),
    LIGHT(".LauncherLight", "Light", "Warm cream"),
    WARM(".LauncherWarm", "Warm", "Terracotta"),
    ADAPTIVE(".LauncherAdaptive", "M3 You", "Adaptive")
}

object AppIconManager {
    private const val PREFS = "pixel_app_icon_prefs"
    private const val KEY_ICON = "selected_icon"

    fun getSelectedIcon(context: Context): PixelAppIcon {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ICON, PixelAppIcon.DARK.name)
        return PixelAppIcon.entries.firstOrNull { it.name == raw } ?: PixelAppIcon.DARK
    }

    fun applyIcon(context: Context, target: PixelAppIcon) {
        val appCtx = context.applicationContext
        val pm = appCtx.packageManager
        val pkg = appCtx.packageName

        // Enable target FIRST so the app launcher icon never disappears
        val enabledOk = runCatching {
            pm.setComponentEnabledSetting(
                ComponentName(pkg, "$pkg${target.aliasSuffix}"),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        }.isSuccess
        if (!enabledOk) return

        PixelAppIcon.entries.filter { it != target }.forEach { other ->
            runCatching {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, "$pkg${other.aliasSuffix}"),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
        appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ICON, target.name)
            .apply()
    }
}
