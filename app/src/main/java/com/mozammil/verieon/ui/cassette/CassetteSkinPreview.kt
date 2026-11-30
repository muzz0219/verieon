package com.mozammil.verieon.ui.cassette

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Retro Cassette skin preview (redesign Stage 4) — a miniature
 * of Cassette's Home hero for the Appearance switcher: an orange
 * tape shell with a cream "SIDE A" label, the dark window with
 * two cream reels, and the orange play button. No real artwork or
 * data. The coordinator wires this into the switcher at merge;
 * this file only defines the miniature.
 *
 * Own code only.
 */
@Composable
fun CassetteSkinPreview(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CassetteTokens.Background)
            .semantics { contentDescription = "Preview for Retro Cassette" },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Mini tape shell.
            Box(
                modifier = Modifier
                    .size(width = 96.dp, height = 60.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(CassetteTokens.ShellOrange, RoundedCornerShape(6.dp))
                    .border(1.dp, CassetteTokens.Cream.copy(alpha = 0.4f), RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "SIDE A",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.sp,
                        ),
                        color = CassetteTokens.Cream,
                        modifier = Modifier
                            .align(Alignment.Start)
                            .size(width = 96.dp, height = 16.dp)
                            .background(
                                CassetteTokens.Cream.copy(alpha = 0.9f),
                                RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp),
                            )
                            .wrapContentHeight(Alignment.CenterVertically)
                            .padding(start = 8.dp),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    // Window with two reels.
                    Box(
                        modifier = Modifier
                            .size(width = 72.dp, height = 20.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF1A1208), RoundedCornerShape(4.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(CassetteTokens.Cream, CircleShape),
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(CassetteTokens.Cream, CircleShape),
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            // Orange play button under the tape.
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(CassetteTokens.Orange, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
