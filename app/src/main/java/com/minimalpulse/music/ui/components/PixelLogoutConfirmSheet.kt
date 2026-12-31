package com.minimalpulse.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class LogoutStep { SUMMARY, SLIDE_GUARD, SIGNING_OUT, DONE }

/**
 * Flagship Material 3 Expressive Double-Confirm Log Out bottom sheet:
 *  - Step 1: Clear summary showing what stays safe on the phone.
 *  - Step 2: Interactive Slide-to-Log-Out guard against accidental taps.
 *  - Step 3: Smooth sign-out animation -> completion check -> runs onConfirmLogout().
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PixelLogoutConfirmSheet(
    displayName: String,
    accountSubtitle: String,
    onDismiss: () -> Unit,
    onConfirmLogout: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var step by remember { mutableStateOf(LogoutStep.SUMMARY) }

    val okColor = Color(0xFF1E9E62)
    val okBg = okColor.copy(alpha = 0.14f)
    val okBorder = okColor.copy(alpha = 0.28f)

    ModalBottomSheet(
        onDismissRequest = {
            if (step != LogoutStep.SIGNING_OUT && step != LogoutStep.DONE) onDismiss()
        },
        sheetState = sheetState,
        containerColor = scheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                    slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 10 }) togetherWith
                    fadeOut(tween(160))
            },
            label = "logoutStep",
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 26.dp)
        ) { current ->
            when (current) {
                LogoutStep.SUMMARY -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Log out of Pixel Player?",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = scheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Check what stays safe before you leave.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = scheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(scheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "P",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = scheme.onPrimaryContainer
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = displayName.ifBlank { "Pixel Player Account" },
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = scheme.onSurface
                                    )
                                    Text(
                                        text = accountSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = okBg,
                            border = BorderStroke(1.dp, okBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = okColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Stays safe on your phone",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = okColor
                                    )
                                    Text(
                                        text = "Downloaded songs, playlists, theme and settings won't be deleted.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = okColor.copy(alpha = 0.92f)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = scheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Pauses until you sign in again",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = scheme.onSurface
                                )
                                Text(
                                    text = "Your Google profile photo and sync will unlink.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Button(
                            onClick = onDismiss,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text("Keep me signed in", fontWeight = FontWeight.Bold)
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = { step = LogoutStep.SLIDE_GUARD },
                            shape = CircleShape,
                            border = BorderStroke(1.2.dp, scheme.error.copy(alpha = 0.36f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.error),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Text("Yes, log me out", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                LogoutStep.SLIDE_GUARD -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(scheme.error.copy(alpha = 0.12f))
                                .border(1.dp, scheme.error.copy(alpha = 0.28f), RoundedCornerShape(20.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                tint = scheme.error,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "One last check",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = scheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Slide across to log out safely.\nThis stops accidental taps.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        SlideToLogoutBar(
                            onConfirmed = { step = LogoutStep.SIGNING_OUT }
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        TextButton(
                            onClick = { step = LogoutStep.SUMMARY },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Cancel — go back", color = scheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                LogoutStep.SIGNING_OUT -> {
                    LaunchedEffect(Unit) {
                        delay(950L)
                        step = LogoutStep.DONE
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(56.dp),
                            color = scheme.error,
                            trackColor = scheme.error.copy(alpha = 0.18f),
                            strokeWidth = 4.dp
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = "Signing out safely…",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = scheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Keeping your downloaded songs safe",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }

                LogoutStep.DONE -> {
                    val popScale = remember { Animatable(0.45f) }
                    LaunchedEffect(Unit) {
                        popScale.animateTo(1f, spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMediumLow))
                        delay(1150L)
                        onConfirmLogout()
                        onDismiss()
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(78.dp)
                                .graphicsLayer {
                                    scaleX = popScale.value
                                    scaleY = popScale.value
                                }
                                .clip(RoundedCornerShape(26.dp))
                                .background(okBg)
                                .border(1.5.dp, okBorder, RoundedCornerShape(26.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = okColor,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "You're logged out",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = scheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "All downloaded songs are still right here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SlideToLogoutBar(
    onConfirmed: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val thumbSizeDp = 48.dp
    val padDp = 5.dp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(CircleShape)
            .background(scheme.error.copy(alpha = 0.12f))
            .border(1.4.dp, scheme.error.copy(alpha = 0.28f), CircleShape)
    ) {
        val maxOffsetPx = remember(maxWidth) {
            with(density) { (maxWidth - thumbSizeDp - padDp * 2).toPx().coerceAtLeast(10f) }
        }
        val dragOffset = remember { Animatable(0f) }
        var completed by remember { mutableStateOf(false) }
        val progress = (dragOffset.value / maxOffsetPx).coerceIn(0f, 1f)

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth((progress * 0.85f + 0.14f).coerceIn(0f, 1f))
                .clip(CircleShape)
                .background(scheme.error.copy(alpha = 0.16f))
        )

        Box(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Slide to log out",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.5.sp
                ),
                color = scheme.error.copy(alpha = (1f - progress * 1.4f).coerceIn(0f, 1f))
            )
        }

        Box(
            modifier = Modifier
                .padding(padDp)
                .offset { IntOffset(dragOffset.value.roundToInt(), 0) }
                .size(thumbSizeDp)
                .clip(CircleShape)
                .background(scheme.error)
                .pointerInput(maxOffsetPx) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (completed) return@detectHorizontalDragGestures
                            scope.launch {
                                if (dragOffset.value >= maxOffsetPx * 0.90f) {
                                    completed = true
                                    dragOffset.animateTo(maxOffsetPx, tween(120))
                                    onConfirmed()
                                } else {
                                    dragOffset.animateTo(
                                        0f,
                                        spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMediumLow)
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            if (!completed) {
                                scope.launch { dragOffset.animateTo(0f, spring(dampingRatio = 0.6f)) }
                            }
                        },
                        onHorizontalDrag = { _, delta ->
                            if (!completed) {
                                scope.launch {
                                    val target = (dragOffset.value + delta).coerceIn(0f, maxOffsetPx)
                                    dragOffset.snapTo(target)
                                }
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = scheme.onError,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}
