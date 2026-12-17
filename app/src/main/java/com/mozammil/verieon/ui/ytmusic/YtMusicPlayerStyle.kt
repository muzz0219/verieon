package com.mozammil.verieon.ui.ytmusic

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.mozammil.verieon.domain.player.RepeatMode as PlayerRepeatMode
import com.mozammil.verieon.model.PlayerSliderStyle
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.SongOverflowMenu
import com.mozammil.verieon.ui.common.cleanArtistName
import com.mozammil.verieon.ui.common.formatQueueSubtitle
import com.mozammil.verieon.ui.player.PlaybackErrorBlock
import com.mozammil.verieon.ui.player.PlayerStyleCallbacks
import com.mozammil.verieon.ui.player.PlayerStyleState
import com.mozammil.verieon.ui.player.SeekBarSection
import kotlin.math.roundToInt

/**
 * YouTube Music full player, same-to-same with boss screenshots
 * (17 Dec 2026), own code, Verieon branding, generic icons, no
 * YT assets. Song/Video/Flow tabs sit above (boss order).
 * Top bar chevron / headphone pill / cast / sparkle / ⋮, big
 * square art, title + >, artist, like|dislike + comment +
 * share pills, thin white progress, shuffle/prev/BIG white
 * circle play/next/repeat, drag handle + "<Song> mix". Tap or
 * drag up the mix label reveals the queue below (art becomes
 * the top background, title overlaid): mix header + add icon,
 * Popular/Discover/Deep cuts/Romance chips, queue rows with
 * equalizer overlay on the playing row, ≡ drag-reorder, and
 * swipe-left trash delete. Background tint comes from the
 * artwork palette and crossfades on song change — never a
 * fixed red. Playback logic untouched (callbacks only).
 */
@Composable
fun YtMusicPlayerStyle(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    modifier: Modifier = Modifier,
) {
    val track = state.track
    val context = LocalContext.current
    var sliderPosition by remember { mutableStateOf<Float?>(null) }
    var queueExpanded by remember(track.videoId) { mutableStateOf(false) }
    var disliked by remember(track.videoId) { mutableStateOf(false) }

    // Boss screenshot 17 Dec (second round): player top STILL
    // grey — state.artColor falls back to this skin's WHITE
    // accent while art loads / extraction misses, and
    // lerp(black, white) is grey. Route the tint through
    // ytmAmbientArgb: white/grey/green extractions become the
    // default red, the song's vivid colour passes through.
    val art by animateColorAsState(
        targetValue = Color(
            com.mozammil.verieon.ui.ambient.ytmAmbientArgb(
                state.artColor.toArgb().toLong() and 0xFFFFFFFFL,
            ),
        ),
        animationSpec = tween(durationMillis = 600),
        label = "ytmPlayerArtTint",
    )
    val bgTop = lerp(Color.Black, art, 0.55f)
    val bgMid = lerp(Color.Black, art, 0.28f)

    Column(
        modifier = modifier.fillMaxSize().background(
            Brush.verticalGradient(
                0f to bgTop, 0.45f to bgMid, 1f to Color.Black,
            ),
        ),
    ) {
        if (!queueExpanded) {
            // Fit-to-screen (boss screenshot 17 Dec: share pill huge
            // vertical + transport cut off). No scroll: artwork size
            // is computed from remaining height so top bar, art,
            // title, pills, seek, transport and mix handle ALL fit
            // on one screen at any font scale, like real YT Music.
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val artSize = minOf(maxWidth - 40.dp, maxHeight - 430.dp)
                    .coerceAtLeast(170.dp)
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    YtPlayerTopBar(state, callbacks)
                    Spacer(modifier = Modifier.height(8.dp))
                    AsyncImage(
                        model = state.hiresArtworkUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(artSize)
                            .clip(RoundedCornerShape(12.dp))
                            .background(YtMusicTokens.Surface),
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Column(modifier = Modifier.fillMaxWidth()) { YtTitleBlock(state) }
                    Spacer(modifier = Modifier.height(12.dp))
                    // Action pills: like | dislike, lyrics, share.
                    // Weighted + fixed height + single-line text so a
                    // pill can NEVER squeeze into a tall vertical blob
                    // at large font scales (boss screenshot bug).
                    Row(
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.weight(1.35f).fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.12f))
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Row(
                                modifier = Modifier.clip(RoundedCornerShape(50))
                                    .clickable { disliked = false; callbacks.onToggleLike() }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (state.isLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                                    contentDescription = if (state.isLiked) "Unlike" else "Like",
                                    tint = Color.White, modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(if (state.isLiked) "Liked" else "Like", color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1, softWrap = false)
                            }
                            Box(modifier = Modifier.size(width = 1.dp, height = 20.dp)
                                .background(Color.White.copy(alpha = 0.3f)))
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(50))
                                    .clickable {
                                        disliked = !disliked
                                        if (disliked && state.isLiked) callbacks.onToggleLike()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    if (disliked) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                                    contentDescription = "Dislike", tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        YtPill(
                            modifier = Modifier.weight(1.1f).fillMaxHeight(),
                            icon = { Icon(Icons.Filled.ChatBubbleOutline, contentDescription = "Lyrics", tint = Color.White, modifier = Modifier.size(20.dp)) },
                            label = "Lyrics",
                            onClick = callbacks.onOpenLyrics,
                        )
                        YtPill(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            icon = { Icon(Icons.Filled.Share, contentDescription = "Share", tint = Color.White, modifier = Modifier.size(20.dp)) },
                            label = "Share",
                            onClick = {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "${track.title} — ${cleanArtistName(track.artist)}\n" +
                                            "https://music.youtube.com/watch?v=${track.videoId}",
                                    )
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(send, "Share song"))
                                }
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(modifier = Modifier.fillMaxWidth()) {
                        YtSeek(state, sliderPosition, { sliderPosition = it }, {
                            sliderPosition?.let { callbacks.onSeekTo(it.toLong()) }
                            sliderPosition = null
                        })
                        YtTransport(state, callbacks)
                        PlaybackErrorBlock(state = state, callbacks = callbacks, messageColor = Color.White)
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    // Drag handle + "<Song> mix" — tap/drag up = queue.
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .pointerInput(Unit) {
                                detectVerticalDragGestures { _, dragAmount ->
                                    if (dragAmount < -6f) queueExpanded = true
                                }
                            }
                            .clickable { queueExpanded = true }
                            .padding(top = 6.dp, bottom = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(modifier = Modifier.size(width = 44.dp, height = 4.dp)
                            .clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.45f)))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            "${track.title} mix", color = Color.White,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }
            }
        } else {
            // Queue FULL-UP (boss order): compact art header only,
            // queue takes almost the whole page like YT Music.
            Box(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                AsyncImage(
                    model = state.hiresArtworkUrl, contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().background(YtMusicTokens.Surface),
                )
                Box(modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.25f),
                        0.55f to Color.Transparent,
                        1f to bgMid.copy(alpha = 0.92f),
                    ),
                ))
                Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                    YtPlayerTopBar(state, callbacks)
                    Spacer(modifier = Modifier.weight(1f))
                    YtTitleBlock(state)
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                YtSeek(state, sliderPosition, { sliderPosition = it }, {
                    sliderPosition?.let { callbacks.onSeekTo(it.toLong()) }
                    sliderPosition = null
                })
                YtTransport(state, callbacks)
                Box(
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                        .size(width = 44.dp, height = 4.dp).clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.45f))
                        .clickable { queueExpanded = false },
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
            YtQueueSection(
                state = state, callbacks = callbacks, rowColor = bgMid,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun YtPill(
    icon: @Composable () -> Unit,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        icon()
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun YtPlayerTopBar(state: PlayerStyleState, callbacks: PlayerStyleCallbacks) {
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = callbacks.onBack, modifier = Modifier.size(44.dp)) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Back",
                tint = Color.White, modifier = Modifier.size(30.dp))
        }
        Spacer(modifier = Modifier.weight(1f))
        // Headphone pill (audio / EQ).
        Box(
            modifier = Modifier.clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(onClick = callbacks.onOpenEq)
                .padding(horizontal = 22.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Headphones, contentDescription = "Audio settings",
                tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.weight(1f))
        IconButton(
            onClick = { Toast.makeText(context, "Cast is not available in Verieon yet", Toast.LENGTH_SHORT).show() },
            modifier = Modifier.size(44.dp),
        ) {
            Icon(Icons.Filled.Cast, contentDescription = "Cast", tint = Color.White, modifier = Modifier.size(24.dp))
        }
        // Sleep timer (YTM parity audit): was unreachable in this
        // skin; lyrics already has its pill below.
        IconButton(onClick = callbacks.onOpenTimer, modifier = Modifier.size(44.dp)) {
            Icon(Icons.Filled.Bedtime, contentDescription = "Sleep timer", tint = Color.White, modifier = Modifier.size(24.dp))
        }
        SongOverflowMenu(track = state.track)
    }
}

@Composable
private fun YtTitleBlock(state: PlayerStyleState) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            state.track.title, color = Color.White,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, fontSize = 24.sp),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
            tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(26.dp))
    }
    Text(
        cleanArtistName(state.track.artist), color = Color.White.copy(alpha = 0.72f),
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
        maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun YtSeek(
    state: PlayerStyleState,
    sliderPosition: Float?,
    onChange: (Float?) -> Unit,
    onFinished: () -> Unit,
) {
    SeekBarSection(
        positionMs = state.positionMs,
        durationMs = state.durationMs.coerceAtLeast(0L),
        sliderPosition = sliderPosition,
        onSliderChange = onChange,
        onSeekFinished = onFinished,
        artColor = Color.White,
        style = PlayerSliderStyle.SLIM,
        inactiveColor = Color.White.copy(alpha = 0.3f),
        labelColor = Color.White.copy(alpha = 0.75f),
    )
}

@Composable
private fun YtTransport(state: PlayerStyleState, callbacks: PlayerStyleCallbacks) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(onClick = callbacks.onToggleShuffle, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Shuffle, contentDescription = "Shuffle",
                tint = if (state.shuffleEnabled) Color.White else Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(26.dp))
        }
        IconButton(onClick = callbacks.onPrevious, modifier = Modifier.size(56.dp)) {
            Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous",
                tint = Color.White, modifier = Modifier.size(38.dp))
        }
        Box(
            modifier = Modifier.size(76.dp).clip(CircleShape).background(Color.White)
                .clickable(onClick = callbacks.onTogglePlayPause),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (state.isPlaying) "Pause" else "Play",
                tint = Color.Black, modifier = Modifier.size(40.dp),
            )
        }
        IconButton(onClick = callbacks.onNext, modifier = Modifier.size(56.dp)) {
            Icon(Icons.Filled.SkipNext, contentDescription = "Next",
                tint = Color.White, modifier = Modifier.size(38.dp))
        }
        IconButton(onClick = callbacks.onCycleRepeatMode, modifier = Modifier.size(48.dp)) {
            Icon(
                if (state.repeatMode == PlayerRepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                contentDescription = "Repeat",
                tint = if (state.repeatMode != PlayerRepeatMode.OFF) Color.White else Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun YtQueueSection(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    rowColor: Color,
    modifier: Modifier = Modifier,
) {
    var chip by remember { mutableStateOf("Popular") }
    // Related recommendations (boss order): chips slice the real
    // YTM radio page for the playing song. Popular = server
    // order top picks; Discover = deeper picks, deterministic
    // shuffle; Deep cuts = longest / later-page picks; Romance
    // = love-word filter over related. While related loads (or
    // offline) chips fall back to the queue — never blank.
    // Tapping a recommendation plays that list as the queue.
    val related = state.relatedTracks
    val queueIndexed = state.queue.withIndex().toList()
    fun relatedIndexed(tracks: List<Track>) =
        tracks.withIndex().toList()
    val displayed: List<IndexedValue<Track>> = when (chip) {
        "Discover" -> if (related.isNotEmpty()) {
            relatedIndexed(
                related.drop(10).ifEmpty { related }
                    .sortedBy { it.videoId.hashCode() },
            )
        } else {
            queueIndexed.sortedBy { it.value.videoId.hashCode() }
        }
        "Deep cuts" -> if (related.isNotEmpty()) {
            relatedIndexed(
                related.sortedByDescending { it.durationSeconds ?: 0L }
                    .take(20),
            )
        } else {
            queueIndexed.sortedByDescending { it.value.durationSeconds ?: 0L }
        }
        "Romance" -> {
            val pool = if (related.isNotEmpty()) {
                relatedIndexed(related)
            } else {
                queueIndexed
            }
            pool.filter {
                val hay = "${it.value.title} ${it.value.artist} ${it.value.album ?: ""}".lowercase()
                listOf("love", "dil", "romance", "ishq", "mohabbat", "pyaar", "pyar").any { w -> w in hay }
            }.ifEmpty { pool }
        }
        else -> if (related.isNotEmpty()) {
            relatedIndexed(related.take(25))
        } else {
            queueIndexed
        }
    }
    val showingRelated = related.isNotEmpty()
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${state.track.title} mix", color = Color.White,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 22.sp),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = callbacks.onOpenQueue, modifier = Modifier.size(44.dp)) {
                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "Add to playlist",
                    tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(listOf("Popular", "Discover", "Deep cuts", "Romance")) { _, label ->
                val selected = chip == label
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .background(if (selected) Color.White else Color.White.copy(alpha = 0.14f))
                        .clickable { chip = label }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(label, color = if (selected) Color.Black else Color.White,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                }
            }
        }
        if (displayed.isEmpty()) {
            Text("Nothing in the queue yet.", color = YtMusicTokens.TextGrey,
                modifier = Modifier.padding(16.dp), textAlign = TextAlign.Center)
        }
        // Drag-reorder state (≡ handle, long-press drag).
        var draggingIndex by remember { mutableIntStateOf(-1) }
        var dragOffsetY by remember { mutableFloatStateOf(0f) }
        val rowHeightPx = with(LocalDensity.current) { 76.dp.toPx() }
        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
            itemsIndexed(displayed, key = { _, iv -> iv.value.videoId }) { pos, iv ->
                val index = iv.index
                val item = iv.value
                YtQueueRow(
                    track = item, rowColor = rowColor,
                    isCurrent = if (showingRelated) {
                        item.videoId == state.track.videoId
                    } else {
                        index == state.currentIndex
                    },
                    isPlaying = state.isPlaying,
                    dragOffsetY = if (draggingIndex == index) dragOffsetY else 0f,
                    isDragging = draggingIndex == index,
                    onClick = {
                        if (showingRelated) {
                            callbacks.onPlayTrackList(
                                displayed.map { it.value }, pos,
                            )
                        } else {
                            callbacks.onPlayQueueAt(index)
                        }
                    },
                    onRemove = {
                        if (!showingRelated) callbacks.onRemoveQueueItem(index)
                    },
                    onDragStart = { draggingIndex = index; dragOffsetY = 0f },
                    onDrag = { dy ->
                        if (!showingRelated && chip == "Popular" && draggingIndex >= 0) {
                            dragOffsetY += dy
                            val steps = (dragOffsetY / rowHeightPx).roundToInt()
                            if (steps != 0) {
                                val target = (draggingIndex + steps)
                                    .coerceIn(0, (state.queue.size - 1).coerceAtLeast(0))
                                if (target != draggingIndex) {
                                    callbacks.onMoveQueueItem(draggingIndex, target)
                                    dragOffsetY -= (target - draggingIndex) * rowHeightPx
                                    draggingIndex = target
                                }
                            }
                        }
                    },
                    onDragEnd = { draggingIndex = -1; dragOffsetY = 0f },
                )
            }
        }
    }
}

@Composable
private fun YtQueueRow(
    track: Track,
    rowColor: Color,
    isCurrent: Boolean,
    isPlaying: Boolean,
    dragOffsetY: Float,
    isDragging: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    var swipeX by remember(track.videoId) { mutableFloatStateOf(0f) }
    Box(
        modifier = Modifier.fillMaxWidth()
            .zIndex(if (isDragging) 1f else 0f)
            .offset { IntOffset(0, dragOffsetY.roundToInt()) }
            .background(if (isDragging) YtMusicTokens.Surface else Color.Transparent),
    ) {
        // Trash revealed by swipe-left.
        Box(
            modifier = Modifier.matchParentSize().background(Color.Black)
                .padding(start = 22.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Icon(Icons.Filled.Delete, contentDescription = "Remove from queue",
                tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth()
                .offset { IntOffset(swipeX.roundToInt(), 0) }
                .background(if (isCurrent) lerp(rowColor, Color.White, 0.08f) else rowColor)
                .pointerInput(track.videoId) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (swipeX < -160f) onRemove()
                            swipeX = 0f
                        },
                        onDragCancel = { swipeX = 0f },
                    ) { _, dx -> swipeX = (swipeX + dx).coerceIn(-260f, 0f) }
                }
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                Artwork(
                    url = track.thumbnailUrl, videoId = track.videoId,
                    cornerRadiusDp = 4.dp, modifier = Modifier.size(60.dp),
                )
                if (isCurrent) {
                    YtEqualizerBars(
                        playing = isPlaying,
                        modifier = Modifier.align(Alignment.BottomStart).padding(5.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, color = Color.White,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = formatQueueSubtitle(track)
                if (sub.isNotBlank()) {
                    Text(sub, color = YtMusicTokens.TextGrey,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(
                modifier = Modifier.size(44.dp)
                    .pointerInput(track.videoId) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { onDragStart() },
                            onDragEnd = onDragEnd,
                            onDragCancel = onDragEnd,
                        ) { change, dragAmount ->
                            change.consume()
                            onDrag(dragAmount.y)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.DragHandle, contentDescription = "Hold to reorder",
                    tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(26.dp))
            }
        }
    }
}

@Composable
private fun YtEqualizerBars(playing: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "ytmEq")
    Row(
        modifier = modifier.background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
            .padding(horizontal = 3.dp, vertical = 3.dp).height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        listOf(0, 180, 360).forEach { delay ->
            val h by transition.animateFloat(
                initialValue = 0.35f, targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 520, delayMillis = delay, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "ytmEqBar$delay",
            )
            Box(
                modifier = Modifier.width(3.dp)
                    .height((14 * if (playing) h else 0.45f).dp)
                    .clip(RoundedCornerShape(2.dp)).background(Color.White),
            )
        }
    }
}
