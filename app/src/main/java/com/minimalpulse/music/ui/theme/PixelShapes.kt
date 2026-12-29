package com.minimalpulse.music.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * Shared corner-radius tokens for a consistent Material 3 Expressive visual rhythm.
 */
object PixelShapes {
    val RowArt = RoundedCornerShape(12.dp)
    val CardArt = RoundedCornerShape(16.dp)
    val HeroArt = RoundedCornerShape(20.dp)
    val NowPlayingArt = RoundedCornerShape(32.dp)

    val Input = RoundedCornerShape(14.dp)
    val SmallCard = RoundedCornerShape(16.dp)
    val MediumCard = RoundedCornerShape(20.dp)
    val Card = RoundedCornerShape(24.dp)
    val HeroCard = RoundedCornerShape(28.dp)

    val Dialog = RoundedCornerShape(28.dp)
    val Sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val DragRow = RoundedCornerShape(16.dp)
}
