package com.minimalpulse.music.ui.components

import android.app.Activity
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimalpulse.music.core.auth.GoogleAuthResult
import com.minimalpulse.music.core.auth.GoogleSignInHelper
import com.minimalpulse.music.core.prefs.FavoritesStore
import com.minimalpulse.music.core.prefs.PlaylistStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

object PixelLoginPrefs {
    private const val PREFS_NAME = "pixel_login_flow_prefs"
    private const val KEY_SKIPPED = "login_skipped_guest"

    fun shouldShow(context: Context, isLoggedIn: Boolean): Boolean {
        if (isLoggedIn) return false
        return !context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SKIPPED, false)
    }

    fun markSkipped(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SKIPPED, true).apply()
    }

    fun reset(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().remove(KEY_SKIPPED).apply()
    }
}

private enum class LoginStage { LOGIN, SYNCING, SUCCESS }

/**
 * Full-screen Material 3 Expressive post-splash Login & Sync flow:
 *  - Stage 1: Trust-first login page with YT Music <-> Pixel Player visual bridge,
 *             bento unlock cards, expandable permission bottom sheet, and simple English copy.
 *  - Stage 2: Orbital equalizer syncing animation with live progress & checklist.
 *  - Stage 3: Particle celebration burst, checkmark draw-in, count-up stats, and smooth exit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PixelLoginFlowOverlay(
    onGoogleSignInComplete: (GoogleAuthResult) -> Unit,
    onSkip: () -> Unit,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme

    var stage by remember { mutableStateOf(LoginStage.LOGIN) }
    var showTrustSheet by remember { mutableStateOf(false) }
    var isLaunchingGoogle by remember { mutableStateOf(false) }
    var signedInName by remember { mutableStateOf("Friend") }

    val playlistCount = remember { PlaylistStore.load(context).size }
    val likedCount = remember { FavoritesStore.load(context).trackIds.size }
    val artistCount = remember { FavoritesStore.load(context).artists.size }

    val okColor = Color(0xFF1E9E62)
    val okBg = okColor.copy(alpha = 0.14f)
    val okBorder = okColor.copy(alpha = 0.28f)

    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = exitAlpha.value
                scaleX = exitScale.value
                scaleY = exitScale.value
            }
            .background(scheme.background)
            .pointerInput(Unit) { /* Consume stray background taps */ }
    ) {
        // Subtle ambient M3 tonal mesh background
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(scheme.primary.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(size.width * 0.15f, size.height * 0.08f),
                    radius = size.width * 0.75f
                ),
                radius = size.width * 0.75f,
                center = Offset(size.width * 0.15f, size.height * 0.08f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(scheme.tertiary.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.22f),
                    radius = size.width * 0.65f
                ),
                radius = size.width * 0.65f,
                center = Offset(size.width * 0.88f, size.height * 0.22f)
            )
        }

        AnimatedContent(
            targetState = stage,
            transitionSpec = {
                (fadeIn(tween(340, easing = FastOutSlowInEasing)) +
                    slideInVertically(tween(360, easing = FastOutSlowInEasing)) { it / 14 } +
                    scaleIn(initialScale = 0.98f, animationSpec = tween(340))) togetherWith
                    fadeOut(tween(220, easing = FastOutSlowInEasing))
            },
            label = "loginStageTransition",
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) { currentStage ->
            when (currentStage) {
                LoginStage.LOGIN -> LoginLandingStage(
                    isBusy = isLaunchingGoogle,
                    okColor = okColor,
                    okBg = okBg,
                    okBorder = okBorder,
                    onOpenTrust = { showTrustSheet = true },
                    onGoogleClick = {
                        if (isLaunchingGoogle) return@LoginLandingStage
                        val activity = context as? Activity
                        if (activity == null) {
                            Toast.makeText(context, "Could not open Google Sign-In.", Toast.LENGTH_SHORT).show()
                            return@LoginLandingStage
                        }
                        isLaunchingGoogle = true
                        scope.launch {
                            GoogleSignInHelper.signIn(activity)
                                .onSuccess { auth ->
                                    signedInName = auth.displayName
                                        .trim()
                                        .substringBefore(" ")
                                        .ifBlank { "Friend" }
                                    onGoogleSignInComplete(auth)
                                    stage = LoginStage.SYNCING
                                }
                                .onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        err.message ?: "Sign-in did not finish. Please try again.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            isLaunchingGoogle = false
                        }
                    },
                    onSkip = {
                        PixelLoginPrefs.markSkipped(context)
                        onSkip()
                    }
                )

                LoginStage.SYNCING -> SyncingProgressStage(
                    okColor = okColor,
                    okBorder = okBorder,
                    onDone = { stage = LoginStage.SUCCESS }
                )

                LoginStage.SUCCESS -> SuccessBurstStage(
                    firstName = signedInName,
                    playlistCount = playlistCount,
                    likedCount = likedCount,
                    artistCount = artistCount,
                    okColor = okColor,
                    okBg = okBg,
                    okBorder = okBorder,
                    onAutoOpen = {
                        scope.launch {
                            launch { exitScale.animateTo(1.04f, tween(300, easing = FastOutSlowInEasing)) }
                            exitAlpha.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
                            onFinished()
                        }
                    }
                )
            }
        }
    }

    if (showTrustSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTrustSheet = false },
            sheetState = sheetState,
            containerColor = scheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            TrustDetailsSheetContent(
                okColor = okColor,
                okBg = okBg,
                onDismiss = { showTrustSheet = false }
            )
        }
    }
}

@Composable
private fun LoginLandingStage(
    isBusy: Boolean,
    okColor: Color,
    okBg: Color,
    okBorder: Color,
    onOpenTrust: () -> Unit,
    onGoogleClick: () -> Unit,
    onSkip: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val scroll = rememberScrollState()

    val enter1 = remember { Animatable(0f) }
    val enter2 = remember { Animatable(0f) }
    val enter3 = remember { Animatable(0f) }
    val enter4 = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch { delay(60L); enter1.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) }
        launch { delay(130L); enter2.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) }
        launch { delay(200L); enter3.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) }
        launch { delay(270L); enter4.animateTo(1f, spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        // Top pill header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = CircleShape,
                color = scheme.surfaceContainerHigh.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    MiniFourBars(
                        barColors = listOf(
                            scheme.primary.copy(alpha = 0.78f),
                            scheme.primary,
                            scheme.tertiary,
                            scheme.secondary
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "PIXEL PLAYER",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp
                        ),
                        color = scheme.onSurface
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = scheme.primaryContainer
            ) {
                Text(
                    text = "Safe & Private",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = scheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Animated YouTube Music <-> Pixel Player Sync Bridge Hero
        SyncBridgeHero(okColor = okColor)

        Spacer(modifier = Modifier.height(18.dp))

        // Simple, clear headline
        Text(
            text = "Your music,\nall in one place.",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.8).sp,
                lineHeight = 32.sp
            ),
            color = scheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Sign in with Google to bring your playlists and get better song picks.",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Bento unlock cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BentoFeatureCard(
                icon = Icons.Rounded.LibraryMusic,
                title = "Your Playlists",
                subtitle = "Keep all your saved playlists ready here.",
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        alpha = enter1.value
                        translationY = (1f - enter1.value) * 26f
                    }
            )
            BentoFeatureCard(
                icon = Icons.Rounded.AutoAwesome,
                title = "Better Picks",
                subtitle = "Smart suggestions from your likes.",
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        alpha = enter2.value
                        translationY = (1f - enter2.value) * 26f
                    }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Wide Offline Safe highlight card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = scheme.surfaceContainerLow,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = enter3.value
                    translationY = (1f - enter3.value) * 24f
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadForOffline,
                        contentDescription = null,
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Offline Safe",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = scheme.onSurface
                    )
                    Text(
                        text = "Your downloads stay safely on your phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = scheme.primaryContainer
                ) {
                    Text(
                        text = "On Phone",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = scheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Expandable Trust & Safety Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = okBg,
            border = BorderStroke(1.dp, okBorder),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = enter4.value
                    translationY = (1f - enter4.value) * 20f
                }
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onOpenTrust)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(okColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = okColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Your account is safe",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = okColor
                    )
                    Text(
                        text = "Read-only only • Remove access anytime",
                        style = MaterialTheme.typography.labelSmall,
                        color = okColor.copy(alpha = 0.9f)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = okColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "Details",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = okColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.height(18.dp))

        // Primary Google Sign-In CTA
        Button(
            onClick = onGoogleClick,
            enabled = !isBusy,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = scheme.primary,
                contentColor = scheme.onPrimary
            ),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            GoogleColorBadge(modifier = Modifier.size(26.dp))
            Spacer(modifier = Modifier.width(11.dp))
            Text(
                text = if (isBusy) "Opening Google…" else "Continue with Google",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        TextButton(
            onClick = onSkip,
            enabled = !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
        ) {
            Text(
                text = "Skip for now",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SyncBridgeHero(okColor: Color) {
    val scheme = MaterialTheme.colorScheme
    val inf = rememberInfiniteTransition(label = "bridgeHero")
    val floatY by inf.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "floatY"
    )
    val dashOffset by inf.animateFloat(
        initialValue = 0f,
        targetValue = 36f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
        label = "dashOffset"
    )
    val pulse by inf.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(152.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // Subtle dot grid & animated dashed sync arc
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 18.dp.toPx()
                val dotColor = scheme.primary.copy(alpha = 0.14f)
                var x = step / 2f
                while (x < size.width) {
                    var y = step / 2f
                    while (y < size.height) {
                        drawCircle(dotColor, radius = 1.4.dp.toPx(), center = Offset(x, y))
                        y += step
                    }
                    x += step
                }

                val arcPath = Path().apply {
                    moveTo(size.width * 0.34f, size.height * 0.50f)
                    quadraticBezierTo(
                        size.width * 0.50f,
                        size.height * 0.24f,
                        size.width * 0.66f,
                        size.height * 0.50f
                    )
                }
                drawPath(
                    path = arcPath,
                    color = scheme.primary.copy(alpha = 0.55f),
                    style = Stroke(
                        width = 2.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), -dashOffset)
                    )
                )
            }

            // Floating mini feature chips
            FloatingChip("Playlists", Modifier.align(Alignment.TopStart).padding(12.dp).offset(y = (floatY * 0.4f).dp))
            FloatingChip("Artists", Modifier.align(Alignment.TopEnd).padding(12.dp).offset(y = (-floatY * 0.4f).dp))
            FloatingChip("Liked", Modifier.align(Alignment.BottomStart).padding(12.dp).offset(y = (-floatY * 0.35f).dp))
            FloatingChip("Offline", Modifier.align(Alignment.BottomEnd).padding(12.dp).offset(y = (floatY * 0.35f).dp))

            // Left node: Music/YouTube Music
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.White,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .offset(x = (-48).dp, y = floatY.dp)
                    .size(66.dp)
                    .graphicsLayer { rotationZ = -6f }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF0033)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .border(1.8.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Right node: Pixel Player
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = scheme.primary,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .offset(x = 48.dp, y = (-floatY).dp)
                    .size(66.dp)
                    .graphicsLayer { rotationZ = 6f }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    MiniFourBars(
                        barColors = listOf(
                            scheme.onPrimary.copy(alpha = 0.72f),
                            scheme.onPrimary,
                            scheme.onPrimary.copy(alpha = 0.9f),
                            scheme.onPrimary.copy(alpha = 0.65f)
                        ),
                        scale = 1.65f
                    )
                }
            }

            // Center encrypted shield badge
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                    }
                    .clip(CircleShape)
                    .background(okColor)
                    .border(3.dp, scheme.surfaceContainerLow, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun FloatingChip(text: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = scheme.surface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            ),
            color = scheme.onSurface,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun BentoFeatureCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = scheme.onPrimaryContainer,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = scheme.onSurface
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp),
                color = scheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MiniFourBars(barColors: List<Color>, scale: Float = 1f) {
    val heights = listOf(7.dp, 14.dp, 10.dp, 5.dp)
    Row(
        horizontalArrangement = Arrangement.spacedBy((2.4 * scale).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        heights.forEachIndexed { i, h ->
            Box(
                modifier = Modifier
                    .width((2.6 * scale).dp)
                    .height(h * scale)
                    .clip(CircleShape)
                    .background(barColors.getOrElse(i) { Color.White })
            )
        }
    }
}

@Composable
private fun GoogleColorBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(5.dp)) {
            val strokeWidth = size.minDimension * 0.22f
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(inset, inset)
            val s = Stroke(width = strokeWidth, cap = StrokeCap.Butt)

            drawArc(Color(0xFFEA4335), startAngle = 210f, sweepAngle = 115f, useCenter = false, topLeft = topLeft, size = arcSize, style = s)
            drawArc(Color(0xFFFBBC05), startAngle = 140f, sweepAngle = 72f, useCenter = false, topLeft = topLeft, size = arcSize, style = s)
            drawArc(Color(0xFF34A853), startAngle = 42f, sweepAngle = 100f, useCenter = false, topLeft = topLeft, size = arcSize, style = s)
            drawArc(Color(0xFF4285F4), startAngle = -10f, sweepAngle = 55f, useCenter = false, topLeft = topLeft, size = arcSize, style = s)
            drawLine(
                color = Color(0xFF4285F4),
                start = Offset(size.width * 0.50f, size.height * 0.50f),
                end = Offset(size.width - inset, size.height * 0.50f),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Butt
            )
        }
    }
}

@Composable
private fun TrustDetailsSheetContent(
    okColor: Color,
    okBg: Color,
    onDismiss: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val noColor = scheme.error
    val noBg = scheme.errorContainer.copy(alpha = 0.55f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp)
            .padding(bottom = 26.dp)
    ) {
        Text(
            text = "What we can see",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = scheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Read-only access directly from your phone to Google. No extra server.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PermissionColumnCard(
                title = "Allowed",
                items = listOf("Playlists", "Liked songs", "Followed artists", "Name & photo"),
                icon = Icons.Rounded.Check,
                tint = okColor,
                container = okBg,
                modifier = Modifier.weight(1f)
            )
            PermissionColumnCard(
                title = "Never seen",
                items = listOf("Password", "Watch history", "Gmail / Drive", "Edit or delete"),
                icon = Icons.Rounded.Close,
                tint = noColor,
                container = noBg,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = scheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "You can remove access anytime in Settings or your Google Account.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = onDismiss,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = scheme.primary,
                contentColor = scheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Got it", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PermissionColumnCard(
    title: String,
    items: List<String>,
    icon: ImageVector,
    tint: Color,
    container: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = container,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(13.dp)) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp
                ),
                color = tint
            )
            Spacer(modifier = Modifier.height(8.dp))
            items.forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 3.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = item,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = tint
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncingProgressStage(
    okColor: Color,
    okBorder: Color,
    onDone: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val progress = remember { Animatable(0.08f) }
    var activeStep by remember { mutableIntStateOf(0) }

    val inf = rememberInfiniteTransition(label = "syncOrb")
    val spinOuter by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1150, easing = LinearEasing)),
        label = "spinOuter"
    )
    val spinInner by inf.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing)),
        label = "spinInner"
    )

    LaunchedEffect(Unit) {
        launch { progress.animateTo(0.38f, tween(520, easing = FastOutSlowInEasing)) }
        delay(560L)
        activeStep = 1
        launch { progress.animateTo(0.74f, tween(600, easing = FastOutSlowInEasing)) }
        delay(680L)
        activeStep = 2
        launch { progress.animateTo(1f, tween(540, easing = FastOutSlowInEasing)) }
        delay(640L)
        activeStep = 3
        delay(300L)
        onDone()
    }

    val statusText = when (activeStep) {
        0 -> "Checking your Google account…"
        1 -> "Reading playlists & likes…"
        2 -> "Setting up song picks…"
        else -> "All ready!"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(modifier = Modifier.size(132.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val outerStroke = 4.dp.toPx()
                drawArc(
                    color = scheme.primaryContainer,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(outerStroke)
                )
                drawArc(
                    color = scheme.primary,
                    startAngle = spinOuter,
                    sweepAngle = 110f,
                    useCenter = false,
                    style = Stroke(outerStroke, cap = StrokeCap.Round)
                )
                val inset = 14.dp.toPx()
                drawArc(
                    color = scheme.secondary.copy(alpha = 0.45f),
                    startAngle = spinInner,
                    sweepAngle = 220f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - inset * 2f, size.height - inset * 2f),
                    style = Stroke(
                        2.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f))
                    )
                )
            }
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(scheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                MiniFourBars(
                    barColors = listOf(scheme.primary.copy(alpha = 0.75f), scheme.primary, scheme.tertiary, scheme.secondary),
                    scale = 1.9f
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Setting up your music",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = scheme.onBackground
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Smooth linear progress bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(scheme.primaryContainer)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(scheme.primary, scheme.tertiary)))
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${(progress.value * 100f).roundToInt()}%",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = scheme.primary
        )

        Spacer(modifier = Modifier.height(22.dp))

        val steps = listOf(
            Icons.Rounded.VerifiedUser to "Checking your Google account",
            Icons.Rounded.LibraryMusic to "Reading playlists & likes",
            Icons.Rounded.AutoAwesome to "Setting up song picks"
        )
        steps.forEachIndexed { idx, (icon, label) ->
            val done = activeStep > idx
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (done) scheme.surfaceContainerHigh else scheme.surfaceContainerLow,
                border = BorderStroke(1.dp, if (done) okBorder else scheme.outlineVariant.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .graphicsLayer { alpha = if (done) 1f else 0.52f }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(scheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (done) okColor else scheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center
                    ) {
                        if (done) {
                            Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuccessBurstStage(
    firstName: String,
    playlistCount: Int,
    likedCount: Int,
    artistCount: Int,
    okColor: Color,
    okBg: Color,
    okBorder: Color,
    onAutoOpen: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val badgeScale = remember { Animatable(0.35f) }
    val checkDraw = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    val countAnim = remember { Animatable(0f) }
    val openBar = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch { badgeScale.animateTo(1f, spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMediumLow)) }
        launch { delay(120L); burst.animateTo(1f, tween(850, easing = FastOutSlowInEasing)) }
        launch { delay(180L); checkDraw.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
        launch { countAnim.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
        launch { openBar.animateTo(1f, tween(1650, easing = LinearEasing)) }
        delay(1700L)
        onAutoOpen()
    }

    val particleColors = remember(scheme.primary, scheme.tertiary, scheme.secondary, okColor) {
        listOf(scheme.primary, okColor, scheme.tertiary, scheme.secondary, scheme.primary, okColor, scheme.tertiary)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(modifier = Modifier.size(148.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val progress = burst.value
                val alpha = (1f - progress).coerceIn(0f, 1f)
                val center = Offset(size.width / 2f, size.height / 2f)
                val angles = listOf(0f, 52f, 108f, 160f, 212f, 265f, 315f)
                angles.forEachIndexed { idx, deg ->
                    val rad = Math.toRadians(deg.toDouble())
                    val dist = (28.dp.toPx() + 44.dp.toPx() * progress)
                    val pt = Offset(
                        center.x + (cos(rad) * dist).toFloat(),
                        center.y + (sin(rad) * dist).toFloat()
                    )
                    drawCircle(
                        color = particleColors[idx % particleColors.size].copy(alpha = alpha),
                        radius = (5.dp.toPx() * (1f - progress * 0.35f)),
                        center = pt
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(104.dp)
                    .graphicsLayer {
                        scaleX = badgeScale.value
                        scaleY = badgeScale.value
                    }
                    .clip(RoundedCornerShape(34.dp))
                    .background(okBg)
                    .border(2.dp, okBorder, RoundedCornerShape(34.dp)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(50.dp)) {
                    val p = checkDraw.value
                    val w = size.width
                    val h = size.height
                    val x1 = w * 0.22f
                    val y1 = h * 0.52f
                    val x2 = w * 0.42f
                    val y2 = h * 0.72f
                    val x3 = w * 0.78f
                    val y3 = h * 0.30f

                    val path = Path().apply {
                        moveTo(x1, y1)
                        if (p <= 0.4f) {
                            val t = (p / 0.4f).coerceIn(0f, 1f)
                            lineTo(x1 + (x2 - x1) * t, y1 + (y2 - y1) * t)
                        } else {
                            lineTo(x2, y2)
                            val t = ((p - 0.4f) / 0.6f).coerceIn(0f, 1f)
                            lineTo(x2 + (x3 - x2) * t, y2 + (y3 - y2) * t)
                        }
                    }
                    drawPath(
                        path = path,
                        color = okColor,
                        style = Stroke(width = 4.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "You're all set, $firstName!",
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp
            ),
            color = scheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Signed in safely • Opening Home…",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(22.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatPill("${(playlistCount * countAnim.value).roundToInt()}", "Playlists", Modifier.weight(1f))
            StatPill("${(likedCount * countAnim.value).roundToInt()}", "Liked", Modifier.weight(1f))
            StatPill("${(artistCount * countAnim.value).roundToInt()}", "Artists", Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(24.dp))

        Box(
            modifier = Modifier
                .width(148.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(scheme.primaryContainer)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(openBar.value.coerceIn(0f, 1f))
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(scheme.primary)
            )
        }
    }
}

@Composable
private fun StatPill(value: String, label: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 13.dp, horizontal = 8.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = scheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onSurfaceVariant
            )
        }
    }
}
