package com.mozammil.verieon.ui.extras

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.ui.pcsync.QrScannerActivity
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
 * Separate listening sections (21 Dec 2026, boss order): Audiobooks,
 * Podcasts and Live Radio each have their OWN screen reached from
 * Home cards — never one mixed tab screen, never buried in Settings.
 * PC Remote is its own screen reached from Profile. Each section
 * loads real content on open (no empty black screen), search on top.
 * Spoken/radio audio plays here with resume + speed; the music
 * player is untouched.
 */
private data class Item(val title: String, val artist: String, val rss: String = "", val archiveId: String = "", val stream: String = "")
private data class Ep(val title: String, val url: String)

private val http = OkHttpClient()
private fun get(url: String): String =
    http.newCall(Request.Builder().url(url).header("User-Agent", "Verieon/1.5.0").build())
        .execute().use { it.body?.string().orEmpty() }

private suspend fun searchBooks(q: String): List<Item> = withContext(Dispatchers.IO) {
    val url = "https://archive.org/advancedsearch.php?q=" +
        URLEncoder.encode("collection:librivoxaudio AND (title:($q) OR creator:($q))", "UTF-8") +
        "&fl[]=identifier&fl[]=title&fl[]=creator&rows=30&output=json"
    val docs = JSONObject(get(url)).optJSONObject("response")?.optJSONArray("docs") ?: JSONArray()
    (0 until docs.length()).map {
        val d = docs.getJSONObject(it)
        Item(d.optString("title"), d.optString("creator"), archiveId = d.optString("identifier"))
    }
}
private suspend fun searchPodcasts(q: String): List<Item> = withContext(Dispatchers.IO) {
    val j = JSONObject(get("https://itunes.apple.com/search?media=podcast&limit=30&term=" + URLEncoder.encode(q, "UTF-8")))
    val arr = j.optJSONArray("results") ?: JSONArray()
    (0 until arr.length()).map {
        val d = arr.getJSONObject(it)
        Item(d.optString("collectionName"), d.optString("artistName"), rss = d.optString("feedUrl"))
    }.filter { it.rss.isNotBlank() }
}
private suspend fun searchRadio(q: String): List<Item> = withContext(Dispatchers.IO) {
    val url = if (q.isBlank())
        "https://de1.api.radio-browser.info/json/stations/search?country=India&limit=40&order=votes&reverse=true"
    else "https://de1.api.radio-browser.info/json/stations/search?limit=40&order=votes&reverse=true&name=" +
        URLEncoder.encode(q, "UTF-8")
    val arr = JSONArray(get(url))
    (0 until arr.length()).map {
        val d = arr.getJSONObject(it)
        Item(d.optString("name").trim(), d.optString("country") + " · " + d.optString("tags"), stream = d.optString("url_resolved"))
    }.filter { it.stream.isNotBlank() }
}
private suspend fun episodes(item: Item): List<Ep> = withContext(Dispatchers.IO) {
    if (item.archiveId.isNotBlank()) {
        val files = JSONObject(get("https://archive.org/metadata/${item.archiveId}")).optJSONArray("files") ?: JSONArray()
        (0 until files.length()).map { files.getJSONObject(it) }
            .filter { it.optString("name").endsWith(".mp3", true) }
            .sortedBy { it.optString("name") }
            .map {
                Ep(
                    it.optString("title").ifBlank { it.optString("name").removeSuffix(".mp3").replace('_', ' ') },
                    "https://archive.org/download/${item.archiveId}/" + URLEncoder.encode(it.optString("name"), "UTF-8").replace("+", "%20"),
                )
            }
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


private enum class Kind(val title: String, val icon: String, val hint: String, val searchLabel: String, val defaultQuery: String, val suggestions: List<String>) {
    BOOKS("Audiobooks", "🎧", "Free audiobooks · tap a book for chapters", "Search audiobook", "sherlock holmes",
        listOf("sherlock holmes", "pride and prejudice", "alice in wonderland", "treasure island", "dracula")),
    PODCASTS("Podcasts", "🎙", "Free podcasts · tap a show for episodes", "Search podcast", "hindi stories",
        listOf("hindi stories", "motivation hindi", "true crime", "comedy", "history")),
    RADIO("Live Radio", "📻", "Live stations · tap to play instantly", "Search radio station", "",
        listOf("bollywood", "mirchi", "english", "lofi", "punjabi")),
}

@Composable
fun AudiobooksScreen(onBack: () -> Unit = {}) = ListenScreen(Kind.BOOKS, onBack)

@Composable
fun PodcastsScreen(onBack: () -> Unit = {}) = ListenScreen(Kind.PODCASTS, onBack)

@Composable
fun RadioScreen(onBack: () -> Unit = {}) = ListenScreen(Kind.RADIO, onBack)

@Composable
private fun ListenScreen(kind: Kind, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<Item>>(emptyList()) }
    var eps by remember { mutableStateOf<List<Ep>>(emptyList()) }
    var epsTitle by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var nowTitle by remember { mutableStateOf("") }
    var playing by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(1f) }
    val player = remember { MediaPlayer() }
    DisposableEffect(Unit) { onDispose { runCatching { player.release() } } }

    fun play(url: String, title: String) {
        val prefs = context.getSharedPreferences("spoken", Context.MODE_PRIVATE)
        status = "Loading…"
        scope.launch(Dispatchers.IO) {
            runCatching {
                player.reset(); player.setDataSource(url); player.prepare()
                val saved = prefs.getInt(url, 0)
                if (saved > 5000 && saved < player.duration - 10000) player.seekTo(saved)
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
            }.getOrElse { status = "Could not load. Check internet and tap Search again."; emptyList() }
            loading = false
            if (items.isEmpty() && status.isBlank()) status = "Nothing found. Try another name."
        }
    }
    // Content on open — never an empty screen.
    LaunchedEffect(kind) { load(kind.defaultQuery) }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Back") }
            Text(kind.icon, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(8.dp))
            Column {
                Text(kind.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(kind.hint, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it }, Modifier.weight(1f),
                label = { Text(kind.searchLabel) }, singleLine = true,
                shape = RoundedCornerShape(16.dp))
            Button(onClick = { load(query) }, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.height(56.dp)) { Text("Search") }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            kind.suggestions.forEach { s ->
                AssistChip(onClick = { query = s; load(s) }, label = { Text(s) })
            }
        }
        if (nowTitle.isNotBlank()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (playing) "▶" else "⏸", style = MaterialTheme.typography.titleMedium)
                        Text(nowTitle, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall)
                        Button(onClick = {
                            if (player.isPlaying) { player.pause(); playing = false }
                            else { player.start(); playing = true }
                        }) { Text(if (playing) "Pause" else "Play") }
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                            if (s == speed) Button(onClick = {}) { Text("${s}×") }
                            else OutlinedButton(onClick = {
                                speed = s
                                if (Build.VERSION.SDK_INT >= 23) runCatching {
                                    player.playbackParams = player.playbackParams.setSpeed(s)
                                }
                            }) { Text("${s}×") }
                        }
                    }
                }
            }
        }
        if (epsTitle.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { eps = emptyList(); epsTitle = "" }) { Text("← All ${kind.title}") }
                Text(epsTitle, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall)
            }
        }
        if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (loading) {
            Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Loading ${kind.title.lowercase()}…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (eps.isNotEmpty()) {
                    items(eps) { ep ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth().clickable { play(ep.url, ep.title) },
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) { Text("▶") }
                                Text(ep.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                } else {
                    items(items) { item ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth().clickable {
                                if (item.stream.isNotBlank()) play(item.stream, item.title)
                                else scope.launch {
                                    loading = true; status = ""
                                    eps = runCatching { episodes(item) }
                                        .getOrElse { status = "Could not load. Try again."; emptyList() }
                                    if (eps.isNotEmpty()) epsTitle = item.title
                                    loading = false
                                }
                            },
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    Modifier.size(48.dp).clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) { Text(kind.icon, style = MaterialTheme.typography.titleMedium) }
                                Column(Modifier.weight(1f)) {
                                    Text(item.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (item.artist.isNotBlank()) Text(item.artist,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                }
                                Text(if (kind == Kind.RADIO) "▶" else "›",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            Text("📱", style = MaterialTheme.typography.headlineMedium)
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
            OutlinedButton(onClick = { sendCmd(JSONObject().put("type", "prev")) }, Modifier.weight(1f)) { Text("⏮ Prev", maxLines = 1) }
            Button(onClick = { sendCmd(JSONObject().put("type", "play")) }, Modifier.weight(1.4f)) { Text("⏯ Play/Pause", maxLines = 1) }
            OutlinedButton(onClick = { sendCmd(JSONObject().put("type", "next")) }, Modifier.weight(1f)) { Text("Next ⏭", maxLines = 1) }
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
