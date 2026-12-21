package com.mozammil.verieon.ui.extras

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mozammil.verieon.ui.common.SkinWashBackground
import com.mozammil.verieon.ui.pcsync.QrScannerActivity
import com.mozammil.verieon.ui.theme.VerieonSans
import java.net.ServerSocket
import java.net.URLEncoder
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Premium Listen screens (v1.5.3, boss verdict): Audiobooks, Podcasts
 * and Live Radio are separate Home sections, each its own screen.
 * Real cover art, skin colour everywhere (Spotify green / YTM red-song
 * via SkinWash + theme primary), vector icons, no emoji, no purple
 * Material default, no blue Search button, complete typography.
 */
private data class Item(val title: String, val artist: String, val rss: String = "", val archiveId: String = "", val stream: String = "", val cover: String = "")
private data class Ep(val title: String, val url: String)

private val http = OkHttpClient()
private fun get(url: String): String =
    http.newCall(Request.Builder().url(url).header("User-Agent", "Verieon/1.5.3").build())
        .execute().use { it.body?.string().orEmpty() }

private suspend fun searchBooks(q: String): List<Item> = withContext(Dispatchers.IO) {
    val url = "https://archive.org/advancedsearch.php?q=" +
        URLEncoder.encode("collection:librivoxaudio AND (title:($q) OR creator:($q))", "UTF-8") +
        "&fl[]=identifier&fl[]=title&fl[]=creator&rows=30&output=json"
    val docs = JSONObject(get(url)).optJSONObject("response")?.optJSONArray("docs") ?: JSONArray()
    (0 until docs.length()).map {
        val d = docs.getJSONObject(it); val id = d.optString("identifier")
        Item(d.optString("title"), d.optString("creator"), archiveId = id,
            cover = if (id.isBlank()) "" else "https://archive.org/services/img/$id")
    }
}
private suspend fun searchPodcasts(q: String): List<Item> = withContext(Dispatchers.IO) {
    val j = JSONObject(get("https://itunes.apple.com/search?media=podcast&limit=30&term=" + URLEncoder.encode(q, "UTF-8")))
    val arr = j.optJSONArray("results") ?: JSONArray()
    (0 until arr.length()).map {
        val d = arr.getJSONObject(it)
        Item(d.optString("collectionName"), d.optString("artistName"), rss = d.optString("feedUrl"),
            cover = d.optString("artworkUrl600").ifBlank { d.optString("artworkUrl100") })
    }.filter { it.rss.isNotBlank() }
}
private suspend fun searchRadio(q: String): List<Item> = withContext(Dispatchers.IO) {
    val url = if (q.isBlank())
        "https://de1.api.radio-browser.info/json/stations/search?country=India&limit=60&order=votes&reverse=true&hidebroken=true"
    else "https://de1.api.radio-browser.info/json/stations/search?limit=60&order=votes&reverse=true&hidebroken=true&name=" +
        URLEncoder.encode(q, "UTF-8")
    val arr = JSONArray(get(url))
    (0 until arr.length()).map {
        val d = arr.getJSONObject(it)
        val tags = d.optString("tags").split(",").take(2).joinToString(" · ")
        Item(d.optString("name").trim(),
            listOf(d.optString("country"), tags).filter { it.isNotBlank() }.joinToString(" · "),
            stream = d.optString("url_resolved"), cover = d.optString("favicon"))
    }.filter { it.stream.startsWith("https://") } // http blocked by cleartext policy
}
private suspend fun episodes(item: Item): List<Ep> = withContext(Dispatchers.IO) {
    if (item.archiveId.isNotBlank()) {
        val files = JSONObject(get("https://archive.org/metadata/${item.archiveId}")).optJSONArray("files") ?: JSONArray()
        (0 until files.length()).map { files.getJSONObject(it) }
            .filter { it.optString("name").endsWith(".mp3", true) }
            .sortedBy { it.optString("name") }
            .map { Ep(it.optString("title").ifBlank { it.optString("name").removeSuffix(".mp3").replace('_', ' ') },
                "https://archive.org/download/${item.archiveId}/" + URLEncoder.encode(it.optString("name"), "UTF-8").replace("+", "%20")) }
    } else {
        val xml = get(item.rss)
        Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { m ->
            val body = m.groupValues[1]
            val title = Regex("<title>(?:<!\\[CDATA\\[)?(.*?)(?:]]>)?</title>", RegexOption.DOT_MATCHES_ALL)
                .find(body)?.groupValues?.get(1)?.trim() ?: "Episode"
            val url = Regex("enclosure[^>]*url=\"([^\"]+)\"").find(body)?.groupValues?.get(1) ?: ""
            Ep(title, url)
        }.filter { it.url.isNotBlank() }.toList()
    }
}

private enum class Kind(val title: String, val hint: String, val searchLabel: String, val defaultQuery: String, val suggestions: List<String>) {
    BOOKS("Audiobooks", "Free audiobooks · tap a book for chapters", "Search audiobooks", "sherlock holmes",
        listOf("Sherlock Holmes", "Pride and Prejudice", "Alice in Wonderland", "Treasure Island", "Dracula")),
    PODCASTS("Podcasts", "Free podcasts · tap a show for episodes", "Search podcasts", "hindi stories",
        listOf("Hindi Stories", "Motivation Hindi", "True Crime", "Comedy", "History")),
    RADIO("Live Radio", "Live stations · tap to play instantly", "Search radio stations", "",
        listOf("Bollywood", "Mirchi", "English", "Lofi", "Punjabi")),
}

@Composable fun AudiobooksScreen(onBack: () -> Unit = {}) = ListenScreen(Kind.BOOKS, onBack)
@Composable fun PodcastsScreen(onBack: () -> Unit = {}) = ListenScreen(Kind.PODCASTS, onBack)
@Composable fun RadioScreen(onBack: () -> Unit = {}) = ListenScreen(Kind.RADIO, onBack)

@Composable
private fun Cover(item: Item, modifier: Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    Box(modifier.clip(RoundedCornerShape(16.dp))
        .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.55f), Color(0xFF1F1F1F)))),
        contentAlignment = Alignment.Center) {
        Text(item.title.trim().firstOrNull()?.uppercase() ?: "V",
            fontFamily = VerieonSans, fontWeight = FontWeight.Bold, fontSize = 34.sp, color = Color.White)
        if (item.cover.isNotBlank()) AsyncImage(model = item.cover, contentDescription = item.title,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun ListenScreen(kind: Kind, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<Item>>(emptyList()) }
    var eps by remember { mutableStateOf<List<Ep>>(emptyList()) }
    var epsTitle by remember { mutableStateOf("") }
    var epsCover by remember { mutableStateOf<Item?>(null) }
    var status by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var nowTitle by remember { mutableStateOf("") }
    var nowItem by remember { mutableStateOf<Item?>(null) }
    var playing by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(1f) }
    val player = remember { MediaPlayer() }
    DisposableEffect(Unit) { onDispose { runCatching { player.release() } } }
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary

    fun play(url: String, title: String, item: Item? = null) {
        val prefs = context.getSharedPreferences("spoken", Context.MODE_PRIVATE)
        status = "Loading…"; nowItem = item ?: nowItem
        scope.launch(Dispatchers.IO) {
            runCatching {
                player.reset(); player.setDataSource(url); player.prepare()
                val saved = prefs.getInt(url, 0)
                if (kind != Kind.RADIO && saved > 5000 && saved < player.duration - 10000) player.seekTo(saved)
                if (Build.VERSION.SDK_INT >= 23) player.playbackParams = player.playbackParams.setSpeed(speed)
                player.start()
                withContext(Dispatchers.Main) { nowTitle = title; playing = true; status = "" }
                while (runCatching { player.isPlaying }.getOrDefault(false)) {
                    prefs.edit().putInt(url, runCatching { player.currentPosition }.getOrDefault(0)).apply()
                    kotlinx.coroutines.delay(5000)
                }
                withContext(Dispatchers.Main) { playing = false }
            }.onFailure { withContext(Dispatchers.Main) { status = "Could not play. Try another."; playing = false } }
        }
    }
    fun load(q: String) {
        loading = true; status = ""; eps = emptyList(); epsTitle = ""
        scope.launch {
            items = runCatching {
                when (kind) {
                    Kind.BOOKS -> searchBooks(q.ifBlank { kind.defaultQuery })
                    Kind.PODCASTS -> searchPodcasts(q.ifBlank { kind.defaultQuery })
                    Kind.RADIO -> searchRadio(q)
                }
            }.getOrElse { status = "Could not load. Check internet and try again."; emptyList() }
            loading = false
            if (items.isEmpty() && status.isBlank()) status = "Nothing found. Try another name."
        }
    }
    LaunchedEffect(kind) { load(kind.defaultQuery) }

    Box(Modifier.fillMaxSize()) {
        SkinWashBackground()
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))
                    .clickable { onBack() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.ArrowBack, "Back", tint = Color.White)
                }
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(accent),
                    contentAlignment = Alignment.Center) {
                    Icon(when (kind) { Kind.BOOKS -> Icons.Filled.Headphones; Kind.PODCASTS -> Icons.Filled.Mic; Kind.RADIO -> Icons.Filled.Radio },
                        kind.title, tint = onAccent, modifier = Modifier.size(25.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(kind.title, fontFamily = VerieonSans, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Color.White, maxLines = 1)
                    Text(kind.hint, fontFamily = VerieonSans, fontSize = 13.sp, color = Color(0xFFB3B3B3), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            // Integrated search pill — no separate blue button
            Row(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF212121)).border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(28.dp))
                .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Search, "Search", tint = Color(0xFFAAAAAA))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(kind.searchLabel, fontFamily = VerieonSans, fontSize = 15.sp, color = Color(0xFF888888))
                    BasicTextField(query, { query = it }, singleLine = true,
                        textStyle = TextStyle(fontFamily = VerieonSans, fontSize = 15.sp, color = Color.White),
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { load(query) }),
                        modifier = Modifier.fillMaxWidth())
                }
                if (query.isNotEmpty()) Icon(Icons.Filled.Close, "Clear", tint = Color(0xFFAAAAAA),
                    modifier = Modifier.clickable { query = ""; load(kind.defaultQuery) })
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                kind.suggestions.forEach { s ->
                    val selected = query.equals(s, true)
                    Box(Modifier.clip(RoundedCornerShape(10.dp))
                        .background(if (selected) Color.White else Color(0xFF272727))
                        .clickable { query = s; load(s) }.padding(horizontal = 14.dp, vertical = 9.dp)) {
                        Text(s, fontFamily = VerieonSans, fontWeight = FontWeight.Medium, fontSize = 13.sp,
                            color = if (selected) Color.Black else Color.White)
                    }
                }
            }
            if (epsTitle.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    epsCover?.let { Cover(it, Modifier.size(52.dp)) }
                    Column(Modifier.weight(1f)) {
                        Text(epsTitle, fontFamily = VerieonSans, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                            color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${eps.size} ${if (kind == Kind.BOOKS) "chapters" else "episodes"}",
                            fontFamily = VerieonSans, fontSize = 13.sp, color = Color(0xFFAAAAAA))
                    }
                    Box(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.12f))
                        .clickable { eps = emptyList(); epsTitle = "" }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text("All ${kind.title}", fontFamily = VerieonSans, fontSize = 13.sp, color = Color.White)
                    }
                }
            }
            if (status.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(status, fontFamily = VerieonSans, fontSize = 14.sp, color = Color(0xFFCCCCCC), modifier = Modifier.weight(1f))
                if (!loading) Box(Modifier.clip(RoundedCornerShape(20.dp)).background(accent)
                    .clickable { load(query) }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text("Retry", fontFamily = VerieonSans, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = onAccent)
                }
            }
            Box(Modifier.weight(1f)) {
                when {
                    loading -> LazyVerticalGrid(GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.fillMaxSize()) {
                        gridItems(List(8) { it }) { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.fillMaxWidth().aspectRatio(if (kind == Kind.BOOKS) 0.75f else 1f)
                                .clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.08f)))
                            Box(Modifier.fillMaxWidth(0.8f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Color.White.copy(alpha = 0.08f)))
                        } }
                    }
                    eps.isNotEmpty() -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(eps) { i, ep ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.05f)).clickable { play(ep.url, ep.title, epsCover) }
                                .padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Text("%02d".format(i + 1), fontFamily = VerieonSans, fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp, color = accent)
                                Text(ep.title, Modifier.weight(1f), fontFamily = VerieonSans, fontSize = 15.sp,
                                    color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Box(Modifier.size(40.dp).clip(CircleShape).border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                                    contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                    kind == Kind.RADIO -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                        items(items) { item ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.05f)).clickable { play(item.stream, item.title, item) }
                                .padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Cover(item, Modifier.size(58.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.title.ifBlank { "Station" }, fontFamily = VerieonSans, fontWeight = FontWeight.SemiBold,
                                        fontSize = 16.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (item.artist.isNotBlank()) Text(item.artist, fontFamily = VerieonSans, fontSize = 13.sp,
                                        color = Color(0xFFAAAAAA), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
                                Text("LIVE", fontFamily = VerieonSans, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = accent)
                                Icon(Icons.Filled.PlayArrow, "Play", tint = Color.White)
                            }
                        }
                    }
                    else -> LazyVerticalGrid(GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.fillMaxSize()) {
                        gridItems(items) { item ->
                            Column(Modifier.clickable {
                                scope.launch {
                                    loading = true; status = ""
                                    eps = runCatching { episodes(item) }.getOrElse { status = "Could not load. Try again."; emptyList() }
                                    if (eps.isNotEmpty()) { epsTitle = item.title; epsCover = item }
                                    loading = false
                                }
                            }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Cover(item, Modifier.fillMaxWidth().aspectRatio(if (kind == Kind.BOOKS) 0.75f else 1f))
                                Text(item.title.ifBlank { "Untitled" }, fontFamily = VerieonSans, fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (item.artist.isNotBlank()) Text(item.artist, fontFamily = VerieonSans, fontSize = 13.sp,
                                    color = Color(0xFFAAAAAA), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            if (nowTitle.isNotBlank()) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF1E1E1E))
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(20.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        nowItem?.let { Cover(it, Modifier.size(50.dp)) }
                        Column(Modifier.weight(1f)) {
                            Text(nowTitle, fontFamily = VerieonSans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                                color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (playing) "Now playing" else "Paused", fontFamily = VerieonSans, fontSize = 12.sp, color = accent)
                        }
                        Box(Modifier.size(52.dp).clip(CircleShape).background(accent).clickable {
                            if (runCatching { player.isPlaying }.getOrDefault(false)) { player.pause(); playing = false }
                            else { player.start(); playing = true }
                        }, contentAlignment = Alignment.Center) {
                            Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                if (playing) "Pause" else "Play", tint = onAccent, modifier = Modifier.size(28.dp))
                        }
                    }
                    if (kind != Kind.RADIO) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                            Box(Modifier.clip(RoundedCornerShape(10.dp))
                                .background(if (s == speed) Color.White else Color(0xFF2A2A2A))
                                .clickable { speed = s; if (Build.VERSION.SDK_INT >= 23) runCatching { player.playbackParams = player.playbackParams.setSpeed(s) } }
                                .padding(horizontal = 14.dp, vertical = 8.dp)) {
                                Text("${s}×", fontFamily = VerieonSans, fontWeight = FontWeight.Medium, fontSize = 13.sp,
                                    color = if (s == speed) Color.Black else Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PcRemoteScreen(onBack: () -> Unit = {}) {
    var status by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Back") }
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary), contentAlignment=Alignment.Center){ Icon(Icons.Filled.PhoneAndroid,"PC Remote",tint=MaterialTheme.colorScheme.onPrimary) }
            Spacer(Modifier.width(8.dp))
            Column {
                Text("PC Remote", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                Text("Control Verieon PC from this phone", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        RemotePanel(status) { status = it }
    }
}

@Composable
private fun RemotePanel(status: String, setStatus: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pairing by remember { mutableStateOf<Pair<String, String>?>(null) } // url, code
    var stateText by remember { mutableStateOf("") }
    var searchQ by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    val cmdQueue = remember { ConcurrentLinkedQueue<String>() }

    // Reverse server for hotspot: PC polls this phone and pulls commands.
    DisposableEffect(pairing) {
        val code = pairing?.second
        var server: ServerSocket? = null
        val thread = if (code != null) Thread {
            runCatching {
                server = ServerSocket(47825)
                while (!Thread.currentThread().isInterrupted) {
                    server?.accept()?.use { socket ->
                        val reader = socket.getInputStream().bufferedReader()
                        val line = reader.readLine().orEmpty()
                        val out = socket.getOutputStream()
                        when {
                            line.contains("/remote/pull") && line.contains("code=$code") -> {
                                val cmds = JSONArray()
                                while (true) { val c = cmdQueue.poll() ?: break; cmds.put(JSONObject(c)) }
                                val body = JSONObject().put("cmds", cmds).toString().toByteArray()
                                out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                                out.write(body)
                            }
                            line.contains("/remote/state") && line.contains("code=$code") -> {
                                var len = 0
                                while (true) { val h = reader.readLine() ?: break; if (h.isBlank()) break
                                    if (h.lowercase().startsWith("content-length:")) len = h.substringAfter(':').trim().toIntOrNull() ?: 0 }
                                val buf = CharArray(len); if (len > 0) reader.read(buf)
                                val st = runCatching { JSONObject(String(buf)) }.getOrNull()
                                if (st != null) stateText = "PC: ${st.optString("title")} — ${st.optString("artist")}"
                                out.write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                            }
                            else -> out.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\n\r\n".toByteArray())
                        }
                        out.flush()
                    }
                }
            }
        }.apply { isDaemon = true; start() } else null
        onDispose { thread?.interrupt(); runCatching { server?.close() } }
    }

    fun sendCmd(json: JSONObject) {
        val p = pairing ?: return
        scope.launch(Dispatchers.IO) {
            val direct = runCatching {
                http.newBuilder().proxy(java.net.Proxy.NO_PROXY)
                    .connectTimeout(3, java.util.concurrent.TimeUnit.SECONDS).build()
                    .newCall(Request.Builder().url("${p.first}/remote/cmd?code=${p.second}")
                        .post(json.toString().toRequestBody("application/json".toMediaType())).build())
                    .execute().use { it.isSuccessful }
            }.getOrDefault(false)
            if (!direct) cmdQueue.add(json.toString()) // hotspot: PC pulls it
        }
    }

    val scanner = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            val text = r.data?.getStringExtra(QrScannerActivity.EXTRA_RESULT)
            val j = runCatching { JSONObject(text ?: "") }.getOrNull()
            if (j?.optString("app") == "verieon-remote") {
                pairing = j.optString("url") to j.optString("code")
                setStatus("Remote connected ✓ Control your PC below.")
            } else setStatus("That QR is not a Verieon remote code. Open Phone Remote in the PC app.")
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Control Verieon PC from this phone. Scan the QR in PC app → Phone Remote, once. Works on Wi-Fi and phone hotspot.")
        Button(onClick = { scanner.launch(Intent(context, QrScannerActivity::class.java)) }, Modifier.fillMaxWidth()) {
            Text(if (pairing == null) "Scan PC Remote QR" else "Connected ✓ Scan again")
        }
        if (status.isNotBlank()) Text(status)
        if (stateText.isNotBlank()) Text(stateText, style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { sendCmd(JSONObject().put("type", "prev")) }, Modifier.weight(1f)) { Text("Prev", maxLines = 1) }
            Button(onClick = { sendCmd(JSONObject().put("type", "play")) }, Modifier.weight(1.4f)) { Text("Play / Pause", maxLines = 1) }
            OutlinedButton(onClick = { sendCmd(JSONObject().put("type", "next")) }, Modifier.weight(1f)) { Text("Next", maxLines = 1) }
        }
        Text("Volume")
        Slider(value = 0.7f, onValueChange = { sendCmd(JSONObject().put("type", "volume").put("value", it.toDouble())) })
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(searchQ, { searchQ = it }, Modifier.weight(1f), label = { Text("Search song for PC") }, singleLine = true)
            Button(onClick = {
                val p = pairing ?: return@Button
                scope.launch(Dispatchers.IO) {
                    val arr = runCatching {
                        JSONArray(get("${p.first}/remote/search?code=${p.second}&q=" + URLEncoder.encode(searchQ, "UTF-8")))
                    }.getOrElse { JSONArray() }
                    results = (0 until arr.length()).map { arr.getJSONObject(it) }
                    if (results.isEmpty()) setStatus("No results from PC (hotspot search needs PC reachable — try Wi-Fi router).")
                }
            }) { Text("Search") }
        }
        LazyColumn {
            items(results) { s ->
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.optString("title"), maxLines = 1)
                        Text(s.optString("artist"), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    OutlinedButton(onClick = { sendCmd(JSONObject().put("type", "queue").put("song", s)) }) { Text("Queue") }
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Button(onClick = { sendCmd(JSONObject().put("type", "playSong").put("song", s)) }) { Text("Play") }
                }
            }
        }
    }
}
