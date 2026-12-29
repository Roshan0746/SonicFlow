package com.minimalpulse.music.ui.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

@Stable
class TourTargets {
    val rects = mutableStateMapOf<String, Rect>()

    fun set(key: String, rect: Rect) {
        if (rect.width > 1f && rect.height > 1f) {
            val prev = rects[key]
            if (prev == null ||
                kotlin.math.abs(prev.left - rect.left) > 1f ||
                kotlin.math.abs(prev.top - rect.top) > 1f ||
                kotlin.math.abs(prev.width - rect.width) > 1f ||
                kotlin.math.abs(prev.height - rect.height) > 1f
            ) {
                rects[key] = rect
            }
        }
    }

    fun get(key: String): Rect? = rects[key]
}

val LocalTourTargets = compositionLocalOf<TourTargets?> { null }

fun Modifier.tourTarget(key: String): Modifier = composed {
    val targets = LocalTourTargets.current
    if (targets == null) {
        this
    } else {
        this.onGloballyPositioned { coords ->
            if (coords.isAttached) {
                targets.set(key, coords.boundsInRoot())
            }
        }
    }
}
