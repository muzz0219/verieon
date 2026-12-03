package com.mozammil.verieon.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.ui.aurora.AuroraTokens
import com.mozammil.verieon.ui.cassette.CassetteTokens
import com.mozammil.verieon.ui.cleanlight.CleanLightTokens
import com.mozammil.verieon.ui.concert.ConcertTokens
import com.mozammil.verieon.ui.deck.DeckTokens
import com.mozammil.verieon.ui.frost.FrostTokens
import com.mozammil.verieon.ui.neon.NeonTokens
import com.mozammil.verieon.ui.orbit.OrbitTokens
import com.mozammil.verieon.ui.skin.LocalSkin
import com.mozammil.verieon.ui.vinyl.VinylTokens
import com.mozammil.verieon.ui.waveform.WaveformTokens
import kotlin.math.abs

/**
 * Echo-style Home hero carousel (Dec 2026).
 *
 * A horizontal swipe row of large vertical artwork cards. The
 * centred card is full size; the neighbours peek in from both
 * edges, squeezed smaller and dimmed, and grow as they are swiped
 * to the centre. The row snaps to the centred card. One shared
 * component for every skin — the card shape, play button and title
 * type come from [heroCarouselStyleFor], keyed by the active skin,
 * so the carousel reads as each skin's own hero instead of a
 * pasted-in widget.
 *
 * Own code only; the swipe-card idea is Echo's Home top,
 * reimplemented with LazyRow + snap fling (no pager dependency, so
 * the APK stays under the 25 MiB cap). Data is always real
 * recommendations ([heroes]) — an empty list renders nothing and
 * the caller falls back to its search prompt.
 */
data class HeroCarouselStyle(
    val cardShape: Shape,
    val playShape: Shape,
    val playColor: Color,
    val playTint: Color,
    val titleFamily: FontFamily?,
    val titleWeight: FontWeight,
    val titleLetterSpacing: TextUnit,
)

/**
 * Per-skin carousel styling. The interaction (swipe, peek,
 * squeeze, snap) is identical everywhere; the shape, play button
 * and title type are each skin's own.
 */
fun heroCarouselStyleFor(skinKey: String): HeroCarouselStyle = when (skinKey) {
    "orbit" -> HeroCarouselStyle(
        cardShape = RoundedCornerShape(32.dp),
        playShape = CircleShape,
        playColor = OrbitTokens.Gold,
        playTint = Color.Black,
        titleFamily = null,
        titleWeight = FontWeight.Bold,
        titleLetterSpacing = 0.sp,
    )
    "deck" -> HeroCarouselStyle(
        cardShape = RoundedCornerShape(12.dp),
        playShape = RoundedCornerShape(16.dp),
        playColor = DeckTokens.Gold,
        playTint = Color.Black,
        titleFamily = null,
        titleWeight = FontWeight.Bold,
        titleLetterSpacing = 0.sp,
    )
    "vinyl_flow" -> HeroCarouselStyle(
        cardShape = RoundedCornerShape(24.dp),
        playShape = CircleShape,
        playColor = VinylTokens.Amber,
        playTint = Color.Black,
        titleFamily = null,
        titleWeight = FontWeight.Bold,
        titleLetterSpacing = 0.sp,
    )
    "retro_cassette" -> HeroCarouselStyle(
        cardShape = RoundedCornerShape(8.dp),
        playShape = CircleShape,
        playColor = CassetteTokens.Orange,
        playTint = Color.Black,
        titleFamily = null,
        titleWeight = FontWeight.Black,
        titleLetterSpacing = 0.sp,
    )
    "concert_stage" -> HeroCarouselStyle(
        cardShape = RoundedCornerShape(20.dp),
        playShape = CircleShape,
        playColor = ConcertTokens.Red,
        playTint = Color.White,
        titleFamily = null,
        titleWeight = FontWeight.Black,
        titleLetterSpacing = 0.sp,
    )
    "neon_grid" -> HeroCarouselStyle(
        cardShape = NeonTokens.FrameCut,
        playShape = NeonTokens.FrameCut,
        playColor = NeonTokens.Cyan,
        playTint = Color.Black,
        titleFamily = FontFamily.Monospace,
        titleWeight = FontWeight.Bold,
        titleLetterSpacing = 0.sp,
    )
    "waveform_live" -> HeroCarouselStyle(
        cardShape = RoundedCornerShape(16.dp),
        playShape = CircleShape,
        playColor = WaveformTokens.Green,
        playTint = Color.Black,
        titleFamily = null,
        titleWeight = FontWeight.Bold,
        titleLetterSpacing = 0.sp,
    )
    "clean_light" -> HeroCarouselStyle(
        cardShape = RoundedCornerShape(12.dp),
        playShape = CircleShape,
        playColor = CleanLightTokens.PlayDisc,
        playTint = CleanLightTokens.OnPlayDisc,
        titleFamily = null,
        titleWeight = FontWeight.Black,
        titleLetterSpacing = 0.sp,
    )
    "frost" -> HeroCarouselStyle(
        cardShape = RoundedCornerShape(20.dp),
        playShape = CircleShape,
        playColor = FrostTokens.Ice,
        playTint = Color.Black,
        titleFamily = FontFamily.Serif,
        titleWeight = FontWeight.Bold,
        titleLetterSpacing = 2.sp,
    )
    // Aurora + any unknown key.
    else -> HeroCarouselStyle(
        cardShape = RoundedCornerShape(28.dp),
        playShape = CircleShape,
        playColor = AuroraTokens.Gold,
        playTint = Color.Black,
        titleFamily = null,
        titleWeight = FontWeight.Bold,
        titleLetterSpacing = 0.sp,
    )
}

/**
 * The carousel. [onPageChange] fires with the centred card's
 * index whenever it settles (Aurora uses it to crossfade the
 * background with the centred card's artwork).
 */
@Composable
fun HeroCarousel(
    heroes: List<ShelfItem>,
    onPlay: (ShelfItem) -> Unit,
    onPageChange: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (heroes.isEmpty()) return
    val style = heroCarouselStyleFor(LocalSkin.current.key)
    val listState = rememberLazyListState()
    val flingBehavior = rememberSnapFlingBehavior(listState)
    val centeredIndex by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            if (info.visibleItemsInfo.isEmpty()) {
                0
            } else {
                val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
                info.visibleItemsInfo.minByOrNull {
                    abs((it.offset + it.size / 2) - center)
                }?.index ?: 0
            }
        }
    }
    LaunchedEffect(centeredIndex) { onPageChange(centeredIndex) }

    BoxWithConstraints(modifier = modifier) {
        val cardWidth = maxWidth - 96.dp
        val cardHeight = cardWidth * 1.45f
        LazyRow(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(horizontal = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            itemsIndexed(
                heroes,
                key = { _, item -> item.videoId ?: item.browseId ?: item.title },
            ) { index, hero ->
                val layoutInfo = listState.layoutInfo
                val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                val viewportWidth =
                    (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).toFloat()
                val scale = if (itemInfo == null || viewportWidth <= 0f) {
                    0.9f
                } else {
                    val viewportCenter =
                        (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                    val itemCenter = itemInfo.offset + itemInfo.size / 2f
                    val distance = abs(itemCenter - viewportCenter) / (viewportWidth / 2f)
                    (1f - distance * 0.12f).coerceIn(0.88f, 1f)
                }
                val alpha = (0.55f + (scale - 0.88f) / 0.12f * 0.45f).coerceIn(0.55f, 1f)
                HeroCarouselCard(
                    item = hero,
                    style = style,
                    onPlay = { onPlay(hero) },
                    modifier = Modifier
                        .width(cardWidth)
                        .height(cardHeight)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        },
                )
            }
        }
    }
}

/** One carousel card: tall artwork, title + artist over a gradient, play button. */
@Composable
private fun HeroCarouselCard(
    item: ShelfItem,
    style: HeroCarouselStyle,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val baseTitleStyle = MaterialTheme.typography.titleLarge.copy(
        fontWeight = style.titleWeight,
        letterSpacing = style.titleLetterSpacing,
        fontSize = 28.sp,
    )
    val titleStyle = style.titleFamily?.let { baseTitleStyle.copy(fontFamily = it) }
        ?: baseTitleStyle
    Box(
        modifier = modifier
            .clip(style.cardShape)
            .clickable(onClick = onPlay),
    ) {
        AsyncImage(
            model = ArtworkUrls.heroArtworkUrl(item.thumbnailUrl, item.videoId),
            contentDescription = "Artwork for ${item.title}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.55f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.8f),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, end = 80.dp, bottom = 20.dp),
        ) {
            Text(
                text = item.title,
                style = titleStyle,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = (-16).dp, y = (-16).dp)
                .size(56.dp)
                .shadow(8.dp, style.playShape)
                .clip(style.playShape)
                .background(style.playColor, style.playShape)
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "Play ${item.title}",
                tint = style.playTint,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}
