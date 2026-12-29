package com.minimalpulse.music.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.minimalpulse.music.core.util.TrackLyrics
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsOverlaySheet(
    title: String,
    artist: String,
    lyrics: TrackLyrics?,
    isLoading: Boolean,
    positionMs: Long,
    onSeekTo: (Long) -> Unit,
    onDismiss: () -> Unit,
    artworkUrl: String? = null
) {
    val listState = rememberLazyListState()

    val activeIndex = remember(lyrics, positionMs) {
        if (lyrics == null || !lyrics.isSynced) -1
        else {
            val lines = lyrics.lines
            var idx = -1
            for (i in lines.indices) {
                if (lines[i].timeMs <= positionMs + 250L) idx = i else break
            }
            idx
        }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && lyrics?.isSynced == true) {
            runCatching {
                listState.animateScrollToItem(index = activeIndex, scrollOffset = -200)
            }
        }
    }

    val sheetBg = Color(0xFF121014)
    val accent = MaterialTheme.colorScheme.primary

    InWindowBottomSheet(
        onDismiss = onDismiss,
        containerColor = sheetBg
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp, max = 680.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(sheetBg)
        ) {
            // 1. Rich ambient blurred album art backdrop
            if (!artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(56.dp)
                        .graphicsLayer {
                            scaleX = 1.25f
                            scaleY = 1.25f
                            alpha = 0.48f
                        }
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                sheetBg.copy(alpha = 0.62f),
                                sheetBg.copy(alpha = 0.46f),
                                sheetBg.copy(alpha = 0.80f)
                            )
                        )
                    )
            )

            // 2. Main content column
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp)
                    .padding(top = 6.dp, bottom = 14.dp)
            ) {
                // Sleek header with thumbnail + title + synced badge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!artworkUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = artworkUrl,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(accent.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lyrics,
                                contentDescription = "Lyrics",
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = artist,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (lyrics != null) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (lyrics.isSynced) "Synced" else "Plain",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (lyrics.isSynced) Color.White else Color.White.copy(alpha = 0.78f)
                            )
                        }
                    }
                }

                when {
                    isLoading -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(30.dp),
                            strokeWidth = 2.5.dp,
                            color = Color.White
                        )
                    }
                    lyrics == null || lyrics.lines.isEmpty() -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Lyrics not found for this song yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.66f)
                        )
                    }
                    else -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 340.dp, max = 560.dp)
                    ) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(top = 84.dp, bottom = 140.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            itemsIndexed(lyrics.lines, key = { idx, line -> "${idx}_${line.timeMs}" }) { index, line ->
                                val synced = lyrics.isSynced
                                val distance = if (synced && activeIndex >= 0) abs(index - activeIndex) else 0
                                val isActive = synced && index == activeIndex

                                val targetBlur = when {
                                    !synced -> 0.dp
                                    distance == 0 -> 0.dp
                                    distance == 1 -> 0.9.dp
                                    distance == 2 -> 2.0.dp
                                    else -> 3.4.dp
                                }
                                val targetAlpha = when {
                                    !synced -> 0.92f
                                    distance == 0 -> 1f
                                    distance == 1 -> 0.56f
                                    distance == 2 -> 0.34f
                                    else -> 0.18f
                                }
                                val targetScale = when {
                                    !synced -> 1f
                                    isActive -> 1.03f
                                    distance == 1 -> 0.96f
                                    else -> 0.92f
                                }
                                val targetFontSize = when {
                                    !synced -> 19.sp
                                    isActive -> 28.sp
                                    distance == 1 -> 20.sp
                                    distance == 2 -> 17.sp
                                    else -> 15.sp
                                }
                                val targetLineHeight = when {
                                    !synced -> 26.sp
                                    isActive -> 36.sp
                                    distance == 1 -> 27.sp
                                    distance == 2 -> 23.sp
                                    else -> 21.sp
                                }

                                val blurDp by animateDpAsState(
                                    targetValue = targetBlur,
                                    animationSpec = tween(260),
                                    label = "lyricBlur"
                                )
                                val alphaVal by animateFloatAsState(
                                    targetValue = targetAlpha,
                                    animationSpec = tween(260),
                                    label = "lyricAlpha"
                                )
                                val scaleVal by animateFloatAsState(
                                    targetValue = targetScale,
                                    animationSpec = spring(stiffness = Spring.StiffnessLow),
                                    label = "lyricScale"
                                )
                                val textColor by animateColorAsState(
                                    targetValue = if (isActive) Color.White else Color.White.copy(alpha = 0.9f),
                                    animationSpec = tween(220),
                                    label = "lyricColor"
                                )

                                val textStyle = TextStyle(
                                    fontSize = targetFontSize,
                                    lineHeight = targetLineHeight,
                                    fontWeight = if (isActive) FontWeight.ExtraBold else if (distance == 1) FontWeight.SemiBold else FontWeight.Medium,
                                    color = textColor,
                                    shadow = if (isActive) {
                                        Shadow(
                                            color = accent.copy(alpha = 0.55f),
                                            offset = Offset.Zero,
                                            blurRadius = 22f
                                        )
                                    } else {
                                        null
                                    }
                                )

                                Text(
                                    text = line.text,
                                    style = textStyle,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = synced) {
                                            onSeekTo(line.timeMs)
                                        }
                                        .graphicsLayer {
                                            alpha = alphaVal
                                            scaleX = scaleVal
                                            scaleY = scaleVal
                                            transformOrigin = TransformOrigin(0f, 0.5f)
                                        }
                                        .then(
                                            if (blurDp > 0.dp) Modifier.blur(blurDp) else Modifier
                                        )
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }

                        // Top & bottom soft fade masks so lines melt into blurred backdrop
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            sheetBg.copy(alpha = 0.85f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            sheetBg.copy(alpha = 0.90f)
                                        )
                                    )
                                )
                        )
                    }
                }
            }
        }
    }
}
