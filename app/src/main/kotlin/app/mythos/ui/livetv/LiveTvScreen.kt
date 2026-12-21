package app.mythos.ui.livetv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.LiveChannelDao
import app.mythos.core.database.LiveChannelEntity
import app.mythos.core.designsystem.components.MythosInputField
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.EpgProgram
import app.mythos.core.model.LiveSourceConfig
import app.mythos.core.network.isRetryableHttpStatus
import app.mythos.core.network.isTransientTransportFailure
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.preferences.MythosPreferencesRepository
import app.mythos.core.sources.livetv.M3uParser
import app.mythos.core.sources.livetv.XmltvParser
import app.mythos.core.sources.livetv.XtreamClient
import dagger.hilt.android.lifecycle.HiltViewModel
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import javax.inject.Inject

@HiltViewModel
class LiveTvViewModel @Inject constructor(
    private val dao: LiveChannelDao,
    private val httpClient: HttpClient,
    private val prefsRepo: MythosPreferencesRepository,
) : ViewModel() {
    val channels: StateFlow<List<LiveChannelEntity>> = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _epgByChannel = MutableStateFlow<Map<String, List<EpgProgram>>>(emptyMap())
    val epgByChannel: StateFlow<Map<String, List<EpgProgram>>> = _epgByChannel.asStateFlow()

    private val channelHeaders = java.util.concurrent.ConcurrentHashMap<String, Map<String, String>>()
    private var autoEpgAttempted = false

    fun headersForChannel(id: String): Map<String, String> = channelHeaders[id].orEmpty()

    fun autoLoadEpgOnce(url: String) {
        val clean = url.trim()
        val isHttp = clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)
        if (autoEpgAttempted || !isHttp || _epgByChannel.value.isNotEmpty()) return
        autoEpgAttempted = true
        importEpg(clean, persist = false)
    }

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun toggleFavorite(id: String, current: Boolean) {
        viewModelScope.launch { dao.setFavorite(id, !current) }
    }

    fun deleteSource(sourceId: String) {
        viewModelScope.launch {
            dao.observeAll().first().filter { it.sourceId == sourceId }.forEach { channelHeaders.remove(it.id) }
            dao.deleteBySource(sourceId)
            _message.value = "Removed playlist source."
        }
    }

    fun importM3u(url: String, autoDetectEpg: Boolean) {
        if (_busy.value) return
        viewModelScope.launch {
            val clean = url.trim()
            if (!clean.startsWith("http://", true) && !clean.startsWith("https://", true)) {
                _message.value = "Enter a valid http(s):// M3U or M3U8 URL."
                return@launch
            }
            _busy.value = true
            _message.value = "Fetching playlist..."
            runCatching {
                val raw = fetchPlaylistWithRetry(clean, "Playlist") { it.bodyAsText() }
                val parsed = withContext(Dispatchers.Default) {
                    M3uParser.parse(raw, sourceId = clean)
                }
                require(parsed.channels.isNotEmpty()) { "No channels found in playlist." }
                parsed.channels.forEach { ch ->
                    val hdr = buildMap {
                        ch.userAgent?.takeIf { it.isNotBlank() }?.let { put("User-Agent", it) }
                        ch.referrer?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
                    }
                    if (hdr.isNotEmpty()) channelHeaders[ch.id] = hdr
                }
                val favIds = dao.observeAll().first().filter { it.isFavorite }.map { it.id }.toSet()
                val entities = withContext(Dispatchers.Default) {
                    parsed.channels.map { ch ->
                        LiveChannelEntity(ch.id, ch.sourceId, ch.name, ch.streamUrl, ch.logoUrl, ch.groupTitle, ch.tvgId, ch.number, ch.id in favIds)
                    }
                }
                dao.deleteBySource(clean)
                dao.upsertAll(entities)
                if (autoDetectEpg && parsed.epgUrls.isNotEmpty()) {
                    loadEpgInternal(parsed.epgUrls.first())
                }
                parsed.channels.size to parsed.epgUrls.size
            }.fold(
                onSuccess = { (count, epgCount) ->
                    _message.value = "Imported $count channels" + if (epgCount > 0 && autoDetectEpg) " + EPG auto-loaded." else "."
                },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    _message.value = err.message ?: "Playlist import failed."
                },
            )
            _busy.value = false
        }
    }

    fun importXtream(server: String, user: String, pass: String, autoDetectEpg: Boolean) {
        if (_busy.value) return
        viewModelScope.launch {
            val cleanServer = server.trim()
            if (!cleanServer.startsWith("http://", true) && !cleanServer.startsWith("https://", true)) {
                _message.value = "Enter a valid http(s):// Xtream server URL."
                return@launch
            }
            _busy.value = true
            _message.value = "Connecting Xtream server..."
            val client = XtreamClient(httpClient)
            val cfg = LiveSourceConfig.XtreamServer(
                id = cleanServer,
                label = cleanServer,
                serverUrl = cleanServer,
                username = user.trim(),
                password = pass,
            )
            client.fetchLiveChannels(cfg).fold(
                onSuccess = { list ->
                    val favIds = dao.observeAll().first().filter { it.isFavorite }.map { it.id }.toSet()
                    dao.deleteBySource(cleanServer)
                    dao.upsertAll(
                        list.map { ch ->
                            LiveChannelEntity(ch.id, ch.sourceId, ch.name, ch.streamUrl, ch.logoUrl, ch.groupTitle, ch.tvgId, ch.number, ch.id in favIds)
                        },
                    )
                    if (autoDetectEpg) loadEpgInternal(client.xmltvUrl(cfg))
                    _message.value = "Imported ${list.size} Xtream channels."
                },
                onFailure = { _message.value = it.message ?: "Xtream login failed." },
            )
            _busy.value = false
        }
    }

    fun importEpg(url: String, persist: Boolean = true) {
        if (_busy.value) return
        viewModelScope.launch {
            val clean = url.trim()
            if (!clean.startsWith("http://", true) && !clean.startsWith("https://", true)) {
                _message.value = "Enter a valid http(s):// XMLTV (.xml / .xml.gz) URL."
                return@launch
            }
            _busy.value = true
            _message.value = "Fetching TV guide..."
            if (persist) prefsRepo.setCustomEpgUrl(clean)
            runCatching { loadEpgInternal(clean) }.fold(
                onSuccess = { n -> _message.value = "Loaded $n EPG programmes." },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    _message.value = err.message ?: "EPG import failed."
                },
            )
            _busy.value = false
        }
    }

    private suspend fun <T> fetchPlaylistWithRetry(
        url: String,
        label: String,
        readBody: suspend (io.ktor.client.statement.HttpResponse) -> T,
    ): T {
        val backoffMs = longArrayOf(350L, 850L, 1_600L)
        repeat(4) { attempt ->
            try {
                val resp = httpClient.get(url)
                if (resp.status.isSuccess()) {
                    return readBody(resp)
                }
                val code = resp.status.value
                if (!isRetryableHttpStatus(code) || attempt == 3) {
                    error("$label HTTP $code")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (attempt == 3 || !isTransientTransportFailure(t)) throw t
            }
            delay(backoffMs[attempt])
        }
        error("$label fetch failed")
    }

    private suspend fun loadEpgInternal(epgUrl: String): Int = withContext(Dispatchers.IO) {
        val bytes = fetchPlaylistWithRetry(epgUrl, "EPG") { it.bodyAsBytes() }
        require(bytes.size <= 25 * 1024 * 1024) { "EPG file exceeds 25 MB limit." }
        val isGz = epgUrl.substringBefore('?').endsWith(".gz", ignoreCase = true) ||
            (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte())
        val now = System.currentTimeMillis()
        val programs = XmltvParser.parse(
            rawStream = ByteArrayInputStream(bytes),
            isGzipped = isGz,
            windowStartMs = now - 2 * 3_600_000L,
            windowEndMs = now + 36 * 3_600_000L,
        )
        _epgByChannel.value = programs.groupBy { it.channelTvgId }
        programs.size
    }
}

@Composable
fun LiveTvScreen(
    prefs: MythosAppPreferences,
    onPlayChannel: (name: String, url: String, headers: Map<String, String>) -> Unit,
    viewModel: LiveTvViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val allChannels by viewModel.channels.collectAsStateWithLifecycle()
    val epgMap by viewModel.epgByChannel.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val twoCol = layout.isMediumOrWider

    var mode by remember { mutableStateOf("m3u") }
    var playlistUrl by remember { mutableStateOf("") }
    var epgUrl by remember(prefs.customEpgUrl) { mutableStateOf(prefs.customEpgUrl) }
    var xtreamServer by remember { mutableStateOf("") }
    var xtreamUser by remember { mutableStateOf("") }
    var xtreamPass by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(prefs.customEpgUrl) {
        viewModel.autoLoadEpgOnce(prefs.customEpgUrl)
    }

    val sources = remember(allChannels) { allChannels.map { it.sourceId }.distinct() }
    val groups = remember(allChannels) { allChannels.map { it.groupTitle }.distinct().sorted() }
    val filtered = remember(allChannels, search, selectedGroup) {
        allChannels.filter { ch ->
            val groupOk = selectedGroup == null || (selectedGroup == "★ Favorites" && ch.isFavorite) || ch.groupTitle == selectedGroup
            val qOk = search.isBlank() || ch.name.contains(search, true) || ch.groupTitle.contains(search, true)
            groupOk && qOk
        }
    }
    val nowMs by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(30_000L)
            value = System.currentTimeMillis()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color.Transparent).statusBarsPadding(),
        contentPadding = PaddingValues(start = layout.edgePadding, end = layout.edgePadding, top = 16.dp, bottom = layout.bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 720.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(MythosColors.LivePulse))
                    Text("Live TV", style = MaterialTheme.typography.displaySmall)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("m3u" to "M3U / M3U8", "xtream" to "Xtream", "epg" to "EPG Guide").forEach { (id, lbl) ->
                        val sel = mode == id
                        Text(
                            lbl,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium),
                            color = if (sel) Color.Black else Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) Color.White else MythosColors.Mist)
                                .border(0.75.dp, if (sel) Color.White else MythosColors.HairlineSubtle, RoundedCornerShape(50))
                                .clickable { mode = id }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                when (mode) {
                    "m3u" -> {
                        MythosInputField(value = playlistUrl, onValueChange = { playlistUrl = it }, placeholder = "https://.../playlist.m3u8")
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { viewModel.importM3u(playlistUrl, prefs.epgAutoDetect) }, enabled = !busy && playlistUrl.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White), shape = RoundedCornerShape(8.dp), modifier = if (twoCol) Modifier.widthIn(min = 210.dp) else Modifier.fillMaxWidth()) {
                            if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp)) else Text("Import M3U Playlist")
                        }
                    }
                    "xtream" -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            MythosInputField(value = xtreamServer, onValueChange = { xtreamServer = it }, placeholder = "https://server:port")
                            MythosInputField(value = xtreamUser, onValueChange = { xtreamUser = it }, placeholder = "Username")
                            MythosInputField(value = xtreamPass, onValueChange = { xtreamPass = it }, placeholder = "Password", visualTransformation = PasswordVisualTransformation())
                            Button(onClick = { viewModel.importXtream(xtreamServer, xtreamUser, xtreamPass, prefs.epgAutoDetect) }, enabled = !busy && xtreamServer.isNotBlank() && xtreamUser.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White), shape = RoundedCornerShape(8.dp), modifier = if (twoCol) Modifier.widthIn(min = 210.dp) else Modifier.fillMaxWidth()) {
                                if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp)) else Text("Connect Xtream")
                            }
                        }
                    }
                    else -> {
                        MythosInputField(value = epgUrl, onValueChange = { epgUrl = it }, placeholder = "https://.../guide.xml or .xml.gz")
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { viewModel.importEpg(epgUrl) }, enabled = !busy && epgUrl.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White), shape = RoundedCornerShape(8.dp), modifier = if (twoCol) Modifier.widthIn(min = 210.dp) else Modifier.fillMaxWidth()) {
                            if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp)) else Text("Load XMLTV Guide")
                        }
                    }
                }
                message?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                }
            }
        }

        if (sources.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sources, key = { "src_$it" }) { src ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MythosColors.Abyss)
                                .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(src.removePrefix("https://").removePrefix("http://").take(26), style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary, maxLines = 1)
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete source", tint = Color(0xFFFF6B6B), modifier = Modifier.size(14.dp).clickable { viewModel.deleteSource(src) })
                        }
                    }
                }
            }
        }

        if (allChannels.isNotEmpty()) {
            item {
                MythosInputField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = "Search ${allChannels.size} channels or categories...",
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(18.dp)) },
                    modifier = if (twoCol) Modifier.widthIn(max = 520.dp) else Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { GroupChip("All", selectedGroup == null, tokens.accent) { selectedGroup = null } }
                    item { GroupChip("★ Favorites", selectedGroup == "★ Favorites", tokens.accent) { selectedGroup = "★ Favorites" } }
                    items(groups, key = { "grp_$it" }) { g -> GroupChip(g, selectedGroup == g, tokens.accent) { selectedGroup = g } }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Box(
                    Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MythosColors.Abyss)
                        .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(14.dp))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (allChannels.isEmpty()) "No Live TV channels imported yet." else "No matching channels.", style = MaterialTheme.typography.labelMedium, color = MythosColors.TextMuted)
                }
            }
        } else if (twoCol) {
            val rows = filtered.chunked(2)
            itemsIndexed(rows, key = { idx, pair -> "ch_row_${idx}_${pair.first().id}" }) { _, pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { ch ->
                        ChannelCard(
                            ch = ch,
                            nowProg = ch.tvgId?.let { id -> epgMap[id]?.firstOrNull { it.isLiveAt(nowMs) } },
                            nextProg = ch.tvgId?.let { id -> epgMap[id]?.firstOrNull { it.startEpochMs > nowMs } },
                            accent = tokens.accent,
                            onPlay = { onPlayChannel(ch.name, ch.streamUrl, viewModel.headersForChannel(ch.id)) },
                            onFav = { viewModel.toggleFavorite(ch.id, ch.isFavorite) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            items(filtered, key = { it.id }) { ch ->
                ChannelCard(
                    ch = ch,
                    nowProg = ch.tvgId?.let { id -> epgMap[id]?.firstOrNull { it.isLiveAt(nowMs) } },
                    nextProg = ch.tvgId?.let { id -> epgMap[id]?.firstOrNull { it.startEpochMs > nowMs } },
                    accent = tokens.accent,
                    onPlay = { onPlayChannel(ch.name, ch.streamUrl, viewModel.headersForChannel(ch.id)) },
                    onFav = { viewModel.toggleFavorite(ch.id, ch.isFavorite) },
                )
            }
        }
    }
}

@Composable
private fun ChannelCard(
    ch: LiveChannelEntity,
    nowProg: EpgProgram?,
    nextProg: EpgProgram?,
    accent: Color,
    onPlay: () -> Unit,
    onFav: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MythosColors.Abyss)
            .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(12.dp))
            .clickable(onClick = onPlay)
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("${ch.number}. ${ch.name}", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(ch.groupTitle, style = MaterialTheme.typography.labelSmall, color = accent)
            nowProg?.let { p ->
                Text("NOW: ${p.title}", style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            nextProg?.let { p ->
                Text("NEXT: ${p.title}", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(
            if (ch.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
            contentDescription = "Favorite",
            tint = if (ch.isFavorite) MythosColors.GoldRating else MythosColors.TextMuted,
            modifier = Modifier.size(22.dp).clickable(onClick = onFav),
        )
    }
}

@Composable
private fun GroupChip(label: String, selected: Boolean, activeBg: Color, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
        color = if (selected) Color.Black else Color.White,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) activeBg else MythosColors.Mist)
            .border(0.75.dp, if (selected) activeBg else MythosColors.HairlineSubtle, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
