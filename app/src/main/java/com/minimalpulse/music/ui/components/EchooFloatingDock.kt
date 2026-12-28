package com.minimalpulse.music.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp
import com.minimalpulse.music.ui.navigation.AppTab
import com.minimalpulse.music.ui.theme.LocalAmbientColors
import com.minimalpulse.music.ui.theme.LocalIsDarkTheme

/**
 * ECHOO-style floating translucent capsule bottom dock.
 * Strictly 3 tabs: Home, Search, Library.
 */
@Composable
fun EchooFloatingDock(
    currentTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val ambient = LocalAmbientColors.current
    val isDark = LocalIsDarkTheme.current
    val tabs = AppTab.entries
    val selectedIndex = tabs.indexOf(currentTab).coerceAtLeast(0)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .width(236.dp)
                .height(60.dp)
                .shadow(
                    elevation = if (isDark) 18.dp else 12.dp,
                    shape = CircleShape,
                    ambientColor = ambient.accent.copy(alpha = 0.25f),
                    spotColor = ambient.accent.copy(alpha = 0.25f)
                )
                .clip(CircleShape)
                .background(ambient.dockBg)
                .border(1.dp, ambient.glassBorder, CircleShape)
                .padding(horizontal = 8.dp, vertical = 7.dp)
        ) {
            val slotWidth = maxWidth / tabs.size
            val indicatorOffset by animateDpAsState(
                targetValue = slotWidth * selectedIndex,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                label = "dockIndicatorSlide"
            )

            Box(
                modifier = Modifier
                    .width(slotWidth)
                    .fillMaxHeight()
                    .graphicsLayer { translationX = indicatorOffset.toPx() }
                    .padding(horizontal = 6.dp)
                    .clip(CircleShape)
                    .background(ambient.accent)
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                tabs.forEach { tab ->
                    val selected = currentTab == tab
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) ambient.onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(180),
                        label = "dockIconTint"
                    )
                    val popScale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 0.96f,
                        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
                        label = "dockIconPop"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .bouncyPress(
                                scale = 0.92f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = { onSelectTab(tab) }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = iconTint,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = popScale
                                    scaleY = popScale
                                }
                        )
                    }
                }
            }
        }
    }
}
