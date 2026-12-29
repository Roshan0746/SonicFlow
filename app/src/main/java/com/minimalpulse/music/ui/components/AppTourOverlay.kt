package com.minimalpulse.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class TourStep(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val targetTopFraction: Float,
    val targetLeftFraction: Float,
    val targetWidthFraction: Float,
    val targetHeightFraction: Float,
    val cornerDp: Float,
    val cardAtBottom: Boolean
)

/**
 * First-launch 7-step Spotlight App Tour pointing to exact UI areas
 * (including Settings -> App Updates -> Check).
 */
@Composable
fun AppTourOverlay(
    onDismiss: () -> Unit,
    onOpenSettingsForUpdates: () -> Unit = {}
) {
    val steps = remember {
        listOf(
            TourStep(
                title = "Account & Settings",
                description = "Tap top-right circle for 1-tap Google Sign-In, real profile DP, themes, crossfade & cloud sync.",
                icon = Icons.Rounded.Person,
                targetTopFraction = 0.052f,
                targetLeftFraction = 0.82f,
                targetWidthFraction = 0.145f,
                targetHeightFraction = 0.072f,
                cornerDp = 40f,
                cardAtBottom = false
            ),
            TourStep(
                title = "Made for you",
                description = "Personalized picks based on what you play. Tap the 3-dot icon to Save offline, Play Next or set Sleep Timer.",
                icon = Icons.Rounded.AutoAwesome,
                targetTopFraction = 0.14f,
                targetLeftFraction = 0.03f,
                targetWidthFraction = 0.94f,
                targetHeightFraction = 0.22f,
                cornerDp = 20f,
                cardAtBottom = true
            ),
            TourStep(
                title = "Quick Search",
                description = "Search songs, artists, or albums across YouTube, JioSaavn & your offline library in one place.",
                icon = Icons.Rounded.Search,
                targetTopFraction = 0.37f,
                targetLeftFraction = 0.03f,
                targetWidthFraction = 0.94f,
                targetHeightFraction = 0.075f,
                cornerDp = 40f,
                cardAtBottom = true
            ),
            TourStep(
                title = "Suggestions Quick Picks",
                description = "Compact 2-column grid for 1-tap instant play right on Home — clean and clutter-free.",
                icon = Icons.Rounded.GraphicEq,
                targetTopFraction = 0.47f,
                targetLeftFraction = 0.03f,
                targetWidthFraction = 0.94f,
                targetHeightFraction = 0.25f,
                cornerDp = 20f,
                cardAtBottom = false
            ),
            TourStep(
                title = "Floating Mini Player",
                description = "Stays visible on Home, Search, Library & Settings. Tap to expand Now Playing or swipe left/right to skip.",
                icon = Icons.Rounded.PlayCircle,
                targetTopFraction = 0.805f,
                targetLeftFraction = 0.03f,
                targetWidthFraction = 0.94f,
                targetHeightFraction = 0.088f,
                cornerDp = 40f,
                cardAtBottom = false
            ),
            TourStep(
                title = "Home, Library & Search",
                description = "Find Offline Downloads, Device music & Playlists in Library. Right circle opens Search anytime.",
                icon = Icons.Rounded.LibraryMusic,
                targetTopFraction = 0.90f,
                targetLeftFraction = 0.15f,
                targetWidthFraction = 0.70f,
                targetHeightFraction = 0.082f,
                cornerDp = 40f,
                cardAtBottom = false
            ),
            TourStep(
                title = "Check App Updates",
                description = "Open top-right Account/Settings → App Updates → Check to install new Pixel Player releases right inside the app.",
                icon = Icons.Rounded.SystemUpdate,
                targetTopFraction = 0.052f,
                targetLeftFraction = 0.82f,
                targetWidthFraction = 0.145f,
                targetHeightFraction = 0.072f,
                cornerDp = 40f,
                cardAtBottom = true
            )
        )
    }

    var currentIndex by remember { mutableIntStateOf(0) }
    val step = steps[currentIndex]
    val isLast = currentIndex == steps.lastIndex

    val pulseTransition = rememberInfiniteTransition(label = "tourPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.045f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tourPulseScale"
    )

    val accent = MaterialTheme.colorScheme.primaryContainer
    val onAccent = MaterialTheme.colorScheme.onPrimaryContainer

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {}
            )
    ) {
        // Dimmed spotlight backdrop with rounded cutout
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.72f))

            val rectW = size.width * step.targetWidthFraction
            val rectH = size.height * step.targetHeightFraction
            val rectX = size.width * step.targetLeftFraction
            val rectY = size.height * step.targetTopFraction
            val rPx = step.cornerDp.dp.toPx()

            drawRoundRect(
                color = Color.Transparent,
                topLeft = Offset(rectX, rectY),
                size = Size(rectW, rectH),
                cornerRadius = CornerRadius(rPx, rPx),
                blendMode = BlendMode.Clear
            )

            // Crisp glowing accent border around cutout
            val pad = (pulseScale - 1f) * 14f
            drawRoundRect(
                color = accent.copy(alpha = 0.92f),
                topLeft = Offset(rectX - pad, rectY - pad),
                size = Size(rectW + pad * 2f, rectH + pad * 2f),
                cornerRadius = CornerRadius(rPx + pad, rPx + pad),
                style = Stroke(width = 2.5.dp.toPx())
            )
        }

        // Tooltip Card positioned cleanly away from the highlighted control
        Box(
            modifier = Modifier
                .align(if (step.cardAtBottom) Alignment.BottomCenter else Alignment.Center)
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 28.dp)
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
                        // Step dots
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
