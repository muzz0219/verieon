package com.mozammil.verieon.ui.concert

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Concert Stage skin preview (Stage 4) — a miniature of
 * Concert's player for the Appearance switcher: amber and purple
 * stage-light beams over dark red, the gold-framed poster with
 * the glowing amber ring play button, and the crowd silhouette
 * along the bottom. No real artwork or data: the poster is a
 * red/amber gradient face inside its gold frame. The coordinator
 * wires this into the switcher at merge; this file only defines
 * the miniature.
 *
 * Own code only.
 */
@Composable
fun ConcertSkinPreview(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ConcertTokens.Background)
            .semantics { contentDescription = "Preview for Concert Stage" },
        contentAlignment = Alignment.Center,
    ) {
        // Stage-light beams: amber from top-left, purple from top-right.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        0f to ConcertTokens.Amber.copy(alpha = 0.35f),
                        0.6f to Color.Transparent,
                        start = Offset(0f, 0f),
                        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        0f to ConcertTokens.PurpleBeam.copy(alpha = 0.30f),
                        0.6f to Color.Transparent,
                        start = Offset(Float.POSITIVE_INFINITY, 0f),
                        end = Offset(0f, Float.POSITIVE_INFINITY),
                    ),
                ),
        )
        // Gold-framed poster.
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 68.dp)
                .offset(y = (-8).dp)
                .graphicsLayer { rotationZ = -2f }
                .clip(RoundedCornerShape(6.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            ConcertTokens.Red.copy(alpha = 0.85f),
                            ConcertTokens.SurfaceTop,
                        ),
                    ),
                    RoundedCornerShape(6.dp),
                )
                .border(2.dp, ConcertTokens.GoldFrame, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            // Glowing amber ring play button.
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                    .border(2.dp, ConcertTokens.Amber, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
        // Crowd silhouette along the bottom.
        Canvas(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(16.dp),
        ) {
            val headR = size.height * 0.22f
            val step = size.width / 7f
            for (i in 0 until 7) {
                val cx = step * (i + 0.5f)
                drawCircle(
                    color = Color.Black,
                    radius = headR,
                    center = Offset(cx, headR * 1.1f),
                )
                drawRoundRect(
                    color = Color.Black,
                    topLeft = Offset(cx - headR * 1.6f, headR * 1.9f),
                    size = androidx.compose.ui.geometry.Size(
                        headR * 3.2f,
                        size.height,
                    ),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                        headR,
                        headR,
                    ),
                )
            }
        }
    }
}
