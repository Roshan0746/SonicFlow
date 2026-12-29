package com.minimalpulse.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class TourStep(
    val targetKey: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val padDp: Float = 6f,
    val cornerDp: Float = 20f,
    val forceCircle: Boolean = false
)

/**
 * First-launch 7-step Spotlight App Tour using real measured boundsInRoot()
 * coordinates with animated cutout morphing and non-overlapping tooltip placement.
 */
@Composable
fun AppTourOverlay(
    targets: TourTargets,
    onDismiss: () -> Unit,
    onOpenSettingsForUpdates: () -> Unit = {}
) {
    val steps = remember {
        listOf(
            TourStep(
                targetKey = "account_avatar",
                title = "Account & Settings",
                description = "Tap top-right circle for 1-tap Google Sign-In, real profile DP, themes, crossfade & cloud sync.",
                icon = Icons.Rounded.Person,
                padDp = 6f,
                cornerDp = 99f,
                forceCircle = true
            ),
            TourStep(
                targetKey = "made_for_you",
                title = "Made for you",
                description = "Personalized picks based on what you play. Tap the 3-dot icon to Save offline, Play Next or set Sleep Timer.",
                icon = Icons.Rounded.AutoAwesome,
                padDp = 8f,
                cornerDp = 20f
            ),
            TourStep(
                targetKey = "search_bar",
                title = "Quick Search",
                description = "Search songs, artists, or albums across YouTube, JioSaavn & your offline library in one place.",
                icon = Icons.Rounded.Search,
                padDp = 5f,
                cornerDp = 99f
            ),
            TourStep(
                targetKey = "quick_picks",
                title = "Suggestions Quick Picks",
                description = "Compact 2-column grid for 1-tap instant play right on Home — clean and clutter-free.",
                icon = Icons.Rounded.GraphicEq,
                padDp = 8f,
                cornerDp = 20f
            ),
            TourStep(
                targetKey = "mini_player",
                title = "Floating Mini Player",
                description = "Stays visible on Home, Search, Library & Settings. Tap to expand Now Playing or swipe left/right to skip.",
                icon = Icons.Rounded.PlayCircle,
                padDp = 4f,
                cornerDp = 99f
            ),
            TourStep(
                targetKey = "bottom_dock",
                title = "Home, Library & Search",
                description = "Find Offline Downloads, Device music & Playlists in Library. Right circle opens Search anytime.",
                icon = Icons.Rounded.LibraryMusic,
                padDp = 6f,
                cornerDp = 99f
            ),
            TourStep(
                targetKey = "account_avatar",
                title = "Check App Updates",
                description = "Open top-right Account/Settings → App Updates → Check to install new Pixel Player releases right inside the app.",
                icon = Icons.Rounded.SystemUpdate,
                padDp = 6f,
                cornerDp = 99f,
                forceCircle = true
            )
        )
    }

    var currentIndex by remember { mutableIntStateOf(0) }
    val step = steps[currentIndex]
    val isLast = currentIndex == steps.lastIndex
    val density = LocalDensity.current

    val pulseTransition = rememberInfiniteTransition(label = "tourPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tourPulseScale"
    )

    val accent = MaterialTheme.colorScheme.primaryContainer
    val onAccent = MaterialTheme.colorScheme.onPrimaryContainer

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {}
            )
    ) {
        val screenH = with(density) { maxHeight.toPx() }
        val screenW = with(density) { maxWidth.toPx() }
        val rawRect: Rect? = targets.get(step.targetKey)
        val hasMeasuredTarget = rawRect != null &&
            rawRect.bottom > 0f &&
            rawRect.top < screenH &&
            rawRect.width > 4f &&
            rawRect.height > 4f

        val padPx = with(density) { step.padDp.dp.toPx() }
        val targetLeft = if (hasMeasuredTarget && rawRect != null) {
            (rawRect.left - padPx).coerceAtLeast(4f)
        } else screenW / 2f
        val targetTop = if (hasMeasuredTarget && rawRect != null) {
            (rawRect.top - padPx).coerceAtLeast(4f)
        } else screenH / 2f
        val targetW = if (hasMeasuredTarget && rawRect != null) {
            (rawRect.width + padPx * 2f).coerceAtMost(screenW - 8f)
        } else 0f
        val targetH = if (hasMeasuredTarget && rawRect != null) {
            (rawRect.height + padPx * 2f).coerceAtMost(screenH - 8f)
        } else 0f

        val morphSpec = spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        )
        val animLeft by animateFloatAsState(targetLeft, morphSpec, label = "tourLeft")
        val animTop by animateFloatAsState(targetTop, morphSpec, label = "tourTop")
        val animW by animateFloatAsState(targetW, morphSpec, label = "tourW")
        val animH by animateFloatAsState(targetH, morphSpec, label = "tourH")

        val cardAtBottom = if (hasMeasuredTarget && rawRect != null) {
            rawRect.center.y < screenH * 0.52f
        } else false

        // Dimmed spotlight backdrop with exact measured cutout
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.74f))

            if (hasMeasuredTarget && animW > 8f && animH > 8f) {
                val rPx = if (step.forceCircle) {
                    minOf(animW, animH) / 2f
                } else {
                    minOf(step.cornerDp.dp.toPx(), minOf(animW, animH) / 2f)
                }

                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(animLeft, animTop),
                    size = Size(animW, animH),
                    cornerRadius = CornerRadius(rPx, rPx),
                    blendMode = BlendMode.Clear
                )

                val glowPad = pulseScale * 4.dp.toPx()
                drawRoundRect(
                    color = accent.copy(alpha = 0.94f),
                    topLeft = Offset(animLeft - glowPad, animTop - glowPad),
                    size = Size(animW + glowPad * 2f, animH + glowPad * 2f),
                    cornerRadius = CornerRadius(rPx + glowPad, rPx + glowPad),
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }
        }

        // Smart tooltip card placed strictly away from the highlighted control
        Box(
            modifier = Modifier
                .align(
                    when {
                        !hasMeasuredTarget -> Alignment.Center
                        cardAtBottom -> Alignment.BottomCenter
                        else -> Alignment.TopCenter
                    }
                )
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            AnimatedContent(
                targetState = currentIndex,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "tourCardAnim"
            ) { idx ->
                val cur = steps[idx]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF1F1718))
                        .border(
                            width = 1.dp,
                            color = accent.copy(alpha = 0.36f),
                            shape = RoundedCornerShape(24.dp)
                        )
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = cur.icon,
                                    contentDescription = null,
                                    tint = onAccent,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Text(
                                text = "STEP ${idx + 1} OF ${steps.size}",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                                letterSpacing = 0.6.sp
                            )
                        }
                        TextButton(onClick = onDismiss) {
                            Text(
                                text = "Skip",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }

                    Text(
                        text = cur.title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = cur.description,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = Color.White.copy(alpha = 0.82f)
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            steps.indices.forEach { d ->
                                Box(
                                    modifier = Modifier
                                        .height(6.dp)
                                        .width(if (d == idx) 18.dp else 6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (d == idx) accent
                                            else Color.White.copy(alpha = 0.28f)
                                        )
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (idx > 0) {
                                OutlinedButton(
                                    onClick = { currentIndex = idx - 1 },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                ) {
                                    Text("Back", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Button(
                                onClick = {
                                    if (isLast) {
                                        onDismiss()
                                        onOpenSettingsForUpdates()
                                    } else {
                                        currentIndex = idx + 1
                                    }
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent,
                                    contentColor = onAccent
                                )
                            ) {
                                Text(
                                    text = if (isLast) "Open Updates" else "Next",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
