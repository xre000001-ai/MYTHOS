package app.mythos.ui.livetv

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.LiveChannelDao
import app.mythos.core.database.LiveChannelEntity
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.LiveSourceConfig
import app.mythos.core.sources.livetv.M3uParser
import app.mythos.core.sources.livetv.XtreamClient
import dagger.hilt.android.lifecycle.HiltViewModel
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LiveTvViewModel @Inject constructor(
    private val dao: LiveChannelDao,
    private val httpClient: HttpClient,
) : ViewModel() {
    val channels: StateFlow<List<LiveChannelEntity>> = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun toggleFavorite(id: String, current: Boolean) {
        viewModelScope.launch { dao.setFavorite(id, !current) }
    }

    fun importM3u(url: String) {
        viewModelScope.launch {
            val clean = url.trim()
            if (!clean.startsWith("http")) {
                _message.value = "Enter a valid http(s):// M3U or M3U8 URL."
                return@launch
            }
            _busy.value = true
            _message.value = "Fetching playlist..."
            runCatching {
                val raw = httpClient.get(clean).bodyAsText()
                val parsed = M3uParser.parse(raw, sourceId = clean)
                require(parsed.channels.isNotEmpty()) { "No channels found in playlist." }
                dao.deleteBySource(clean)
                dao.upsertAll(
                    parsed.channels.map { ch ->
                        LiveChannelEntity(ch.id, ch.sourceId, ch.name, ch.streamUrl, ch.logoUrl, ch.groupTitle, ch.tvgId, ch.number, false)
                    },
                )
                parsed.channels.size
            }.fold(
                onSuccess = { _message.value = "Imported $it channels." },
                onFailure = { _message.value = it.message ?: "Playlist import failed." },
            )
            _busy.value = false
        }
    }

    fun importXtream(server: String, user: String, pass: String) {
        viewModelScope.launch {
            _busy.value = true
            _message.value = "Connecting Xtream server..."
            val client = XtreamClient(httpClient)
            val cfg = LiveSourceConfig.XtreamServer(
                id = server.trim(),
                name = server.trim(),
                serverUrl = server.trim(),
                username = user.trim(),
                password = pass,
            )
            client.fetchLiveChannels(cfg).fold(
                onSuccess = { list ->
                    dao.deleteBySource(server.trim())
                    dao.upsertAll(
                        list.map { ch ->
                            LiveChannelEntity(ch.id, ch.sourceId, ch.name, ch.streamUrl, ch.logoUrl, ch.groupTitle, ch.tvgId, ch.number, false)
                        },
                    )
                    _message.value = "Imported ${list.size} Xtream channels."
                },
                onFailure = { _message.value = it.message ?: "Xtream login failed." },
            )
            _busy.value = false
        }
    }
}

/**
 * Full Nuvio-grade Live TV: M3U/M3U8, Xtream Codes, Category Search & Favorites (ZERO demo channels).
 */
@Composable
fun LiveTvScreen(
    onPlayChannel: (name: String, url: String) -> Unit,
    viewModel: LiveTvViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    val allChannels by viewModel.channels.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val message by viewModel.message.collectAsState()

    var mode by remember { mutableStateOf("m3u") }
    var playlistUrl by remember { mutableStateOf("") }
    var xtreamServer by remember { mutableStateOf("") }
    var xtreamUser by remember { mutableStateOf("") }
    var xtreamPass by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf<String?>(null) }

    val groups = remember(allChannels) { allChannels.map { it.groupTitle }.distinct().sorted() }
    val filtered = remember(allChannels, search, selectedGroup) {
        allChannels.filter { ch ->
            val groupOk = selectedGroup == null || (selectedGroup == "★ Favorites" && ch.isFavorite) || ch.groupTitle == selectedGroup
            val qOk = search.isBlank() || ch.name.contains(search, true) || ch.groupTitle.contains(search, true)
            groupOk && qOk
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MythosColors.Void).statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(MythosColors.LivePulse))
                Text("Live TV", style = MaterialTheme.typography.displaySmall)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("m3u" to "M3U / M3U8", "xtream" to "Xtream Codes").forEach { (id, lbl) ->
                    val sel = mode == id
                    Text(
                        lbl,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                        color = if (sel) Color.Black else Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (sel) Color.White else MythosColors.Mist)
                            .clickable { mode = id }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            if (mode == "m3u") {
                OutlinedTextField(value = playlistUrl, onValueChange = { playlistUrl = it }, placeholder = { Text("https://.../playlist.m3u8") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Button(onClick = { viewModel.importM3u(playlistUrl) }, enabled = !busy && playlistUrl.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White), shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()) {
                    if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp)) else Text("Import M3U Playlist")
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = xtreamServer, onValueChange = { xtreamServer = it }, placeholder = { Text("https://server:port") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = xtreamUser, onValueChange = { xtreamUser = it }, placeholder = { Text("Username") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = xtreamPass, onValueChange = { xtreamPass = it }, placeholder = { Text("Password") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                    Button(onClick = { viewModel.importXtream(xtreamServer, xtreamUser, xtreamPass) }, enabled = !busy && xtreamServer.isNotBlank() && xtreamUser.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White), shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()) {
                        if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp)) else Text("Connect Xtream")
                    }
                }
            }
            message?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.labelSmall, color = tokens.accent)
            }
        }

        if (allChannels.isNotEmpty()) {
            item {
                OutlinedTextField(value = search, onValueChange = { search = it }, placeholder = { Text("Search ${allChannels.size} channels...") }, leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        GroupChip("All", selectedGroup == null, tokens.accent) { selectedGroup = null }
                    }
                    item {
                        GroupChip("★ Favorites", selectedGroup == "★ Favorites", tokens.accent) { selectedGroup = "★ Favorites" }
                    }
                    items(groups) { g ->
                        GroupChip(g, selectedGroup == g, tokens.accent) { selectedGroup = g }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MythosColors.Abyss).padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(if (allChannels.isEmpty()) "No Live TV channels imported yet." else "No matching channels.", style = MaterialTheme.typography.labelMedium, color = MythosColors.TextMuted)
                }
            }
        } else {
            items(filtered, key = { it.id }) { ch ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MythosColors.Abyss).clickable { onPlayChannel(ch.name, ch.streamUrl) }.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${ch.number}. ${ch.name}", style = MaterialTheme.typography.titleMedium)
                        Text(ch.groupTitle, style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                    }
                    Icon(
                        if (ch.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = "Favorite",
                        tint = if (ch.isFavorite) tokens.accent else MythosColors.TextMuted,
                        modifier = Modifier.size(22.dp).clickable { viewModel.toggleFavorite(ch.id, ch.isFavorite) },
                    )
                }
            }
        }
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
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
