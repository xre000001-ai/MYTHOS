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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.LiveChannelDao
import app.mythos.core.database.LiveChannelEntity
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.sources.livetv.M3uParser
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
                        LiveChannelEntity(
                            id = ch.id,
                            sourceId = ch.sourceId,
                            name = ch.name,
                            streamUrl = ch.streamUrl,
                            logoUrl = ch.logoUrl,
                            groupTitle = ch.groupTitle,
                            tvgId = ch.tvgId,
                            number = ch.number,
                            isFavorite = false,
                        )
                    },
                )
                parsed.channels.size
            }.fold(
                onSuccess = { count -> _message.value = "Imported $count channels." },
                onFailure = { err -> _message.value = err.message ?: "Playlist import failed." },
            )
            _busy.value = false
        }
    }
}

/**
 * Pure BYO Live TV & M3U8 playlist screen backed by Room (ZERO demo channels).
 */
@Composable
fun LiveTvScreen(
    onPlayChannel: (name: String, url: String) -> Unit,
    viewModel: LiveTvViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    val channels by viewModel.channels.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val message by viewModel.message.collectAsState()
    var playlistUrl by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(MythosColors.LivePulse))
                Text("Live TV", style = MaterialTheme.typography.displaySmall)
            }
            Spacer(Modifier.height(6.dp))
            Text("Import your own M3U / M3U8 playlist URL. Nothing is pre-loaded.", style = MaterialTheme.typography.labelMedium, color = MythosColors.TextMuted)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = playlistUrl,
                onValueChange = { playlistUrl = it },
                placeholder = { Text("https://.../playlist.m3u8") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { viewModel.importM3u(playlistUrl) },
                enabled = !busy && playlistUrl.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                else Text("Import Playlist")
            }
            message?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.labelSmall, color = tokens.accent)
            }
            Spacer(Modifier.height(10.dp))
        }

        if (channels.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MythosColors.Abyss)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("No Live TV channels imported yet.", style = MaterialTheme.typography.labelMedium, color = MythosColors.TextMuted)
                }
            }
        } else {
            items(channels, key = { it.id }) { ch ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MythosColors.Abyss)
                        .clickable { onPlayChannel(ch.name, ch.streamUrl) }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${ch.number}. ${ch.name}", style = MaterialTheme.typography.titleMedium)
                        Text(ch.groupTitle, style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                    }
                }
            }
        }
    }
}
