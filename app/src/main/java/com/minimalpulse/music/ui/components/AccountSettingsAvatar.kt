package com.minimalpulse.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.minimalpulse.music.ui.components.bouncyPress

/**
 * Shared top-right Account / Settings circle button shown on Home, Search, and Library.
 * Fallback chain:
 * 1. Signed in with photoUrl -> real Google profile picture (disk-cached via Coil)
 * 2. Signed in without photoUrl (or load error) -> uppercase first letter of user's name
 * 3. Signed out -> clean Person icon (never a hardcoded initial)
 */
@Composable
fun AccountSettingsAvatar(
    userDisplayName: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    photoUrl: String? = null,
    size: Dp = 40.dp
) {
    val context = LocalContext.current
    val initial = userDisplayName
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.first()
        ?.uppercaseChar()
        ?.toString()
    val cleanPhoto = photoUrl?.trim()?.takeIf { it.isNotEmpty() }
    var photoFailed by remember(cleanPhoto) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                shape = CircleShape
            )
            .bouncyPress(
                scale = 0.90f,
                haptic = HapticFeedbackType.TextHandleMove,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        when {
            cleanPhoto != null && !photoFailed -> {
                AsyncImage(
                    model = remember(cleanPhoto) {
                        ImageRequest.Builder(context)
                            .data(cleanPhoto)
                            .crossfade(200)
                            .build()
                    },
                    contentDescription = "Account & Settings",
                    contentScale = ContentScale.Crop,
                    onError = { photoFailed = true },
                    modifier = Modifier.fillMaxSize()
                )
            }
            initial != null -> {
                Text(
                    text = initial,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = "Account & Settings",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
