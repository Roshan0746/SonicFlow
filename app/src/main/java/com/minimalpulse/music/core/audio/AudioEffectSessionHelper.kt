package com.minimalpulse.music.core.audio

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.widget.Toast

/**
 * Broadcasts ExoPlayer's active audio session ID to third-party equalizers
 * such as Poweramp Equalizer, Wavelet, JamesDSP, and system audio effects.
 */
object AudioEffectSessionHelper {
    const val ACTION_TOGGLE_EXTERNAL_EQ = "com.minimalpulse.music.action.TOGGLE_EXTERNAL_EQ"
    const val EXTRA_ENABLED = "extra_enabled"
    const val EXTRA_AUDIO_SESSION_ID = "extra_audio_session_id"

    fun openSession(context: Context, audioSessionId: Int) {
        if (audioSessionId <= 0) return
        val intent = Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
        }
        context.sendBroadcast(intent)
    }

    fun closeSession(context: Context, audioSessionId: Int) {
        if (audioSessionId <= 0) return
        val intent = Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
        }
        context.sendBroadcast(intent)
    }

    fun notifyExternalEqToggle(context: Context, enabled: Boolean) {
        context.sendBroadcast(
            Intent(ACTION_TOGGLE_EXTERNAL_EQ).apply {
                setPackage(context.packageName)
                putExtra(EXTRA_ENABLED, enabled)
            }
        )
    }

    fun openSystemEqualizer(context: Context, audioSessionId: Int = 0) {
        val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            if (audioSessionId > 0) {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                context,
                "No equalizer app found. Install Poweramp Equalizer to tune audio.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
