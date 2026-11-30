package com.mozammil.verieon.ui.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Deck skin preview (Stage 3 fidelity pass) — a miniature of
 * Deck's Home hero for the Appearance switcher: three fanned
 * cards on felt, the top card gold-bordered with the gold play
 * button. No real artwork or data: the cards are violet-grey
 * faces with a gold top edge. The coordinator wires this into
 * the switcher at merge; this file only defines the miniature.
 *
 * Own code only.
 */
@Composable
fun DeckSkinPreview(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DeckTokens.Felt)
            .semantics { contentDescription = "Preview for Deck" },
        contentAlignment = Alignment.Center,
    ) {
        // The fan: three mini cards, fanned like the Home hand.
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 62.dp)
                .offset(x = (-26).dp, y = 4.dp)
                .graphicsLayer { rotationZ = -10f }
                .clip(RoundedCornerShape(6.dp))
                .background(DeckTokens.CardSurface, RoundedCornerShape(6.dp))
                .border(1.dp, DeckTokens.CardBorder, RoundedCornerShape(6.dp)),
        )
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 62.dp)
                .offset(x = 0.dp, y = (-2).dp)
                .graphicsLayer { rotationZ = 2f }
                .clip(RoundedCornerShape(6.dp))
                .background(DeckTokens.CardSurfaceTop, RoundedCornerShape(6.dp))
                .border(1.dp, DeckTokens.CardBorder, RoundedCornerShape(6.dp)),
        )
        // Top card: gold border + gold play button.
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 62.dp)
                .offset(x = 26.dp, y = 4.dp)
                .graphicsLayer { rotationZ = 10f }
                .clip(RoundedCornerShape(6.dp))
                .background(DeckTokens.CardSurface, RoundedCornerShape(6.dp))
                .border(1.5.dp, DeckTokens.Gold, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.BottomEnd,
        ) {
            Box(
                modifier = Modifier
                    .offset(x = (-4).dp, y = (-4).dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(DeckTokens.Gold, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}
