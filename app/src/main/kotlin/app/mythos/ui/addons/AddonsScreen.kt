package app.mythos.ui.addons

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.data.InstalledAddon
import app.mythos.data.InstalledAddonRepository
import coil3.compose.AsyncImage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AddonsUiStatus(
    val installing: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
)

@HiltViewModel
class AddonsViewModel @Inject constructor(
    private val repo: InstalledAddonRepository,
) : ViewModel() {

    val installed: StateFlow<List<InstalledAddon>> = repo.installedAddons
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _status = MutableStateFlow(AddonsUiStatus())
    val status: StateFlow<AddonsUiStatus> = _status.asStateFlow()

    fun install(url: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _status.value = AddonsUiStatus(installing = true, message = "Fetching manifest...")
            repo.installAddon(url).fold(
                onSuccess = { addon ->
                    _status.value = AddonsUiStatus(
                        installing = false,
                        message = "Installed ${addon.manifest.name} v${addon.manifest.version} (${addon.manifest.catalogs.size} catalogs)",
                        isError = false,
                    )
                    onSuccess()
                },
                onFailure = { err ->
                    _status.value = AddonsUiStatus(
                        installing = false,
                        message = err.message ?: "Failed to install addon",
                        isError = true,
                    )
                },
            )
        }
    }

    fun toggle(addon: InstalledAddon, enabled: Boolean) {
        viewModelScope.launch { repo.setEnabled(addon, enabled) }
    }

    fun refresh(addon: InstalledAddon) {
        viewModelScope.launch {
            _status.value = AddonsUiStatus(installing = true, message = "Refreshing ${addon.manifest.name}...")
            repo.refreshAddon(addon).fold(
                onSuccess = {
                    _status.value = AddonsUiStatus(message = "Updated ${it.manifest.name} v${it.manifest.version}")
                },
                onFailure = { err ->
                    _status.value = AddonsUiStatus(message = err.message ?: "Refresh failed", isError = true)
                },
            )
        }
    }

    fun remove(id: String) {
        viewModelScope.launch {
            repo.removeAddon(id)
            _status.value = AddonsUiStatus(message = "Addon removed")
        }
    }

    fun runDiagnostics(addon: InstalledAddon) {
        viewModelScope.launch {
            _status.value = AddonsUiStatus(installing = true, message = "Testing ${addon.manifest.name}...")
            val steps = repo.runDiagnostics(addon.manifestUrl)
            val summary = steps.joinToString(" | ") { "${if (it.passed) "PASS" else "FAIL"} ${it.step}: ${it.detail}" }
            _status.value = AddonsUiStatus(
                installing = false,
                message = summary,
                isError = steps.any { !it.passed },
            )
        }
    }
}

/**
 * Pure Bring-Your-Own Stremio v3 Addon Manager.
 * ZERO default or pre-installed addons. Persists everything in Room SQLite.
 */
@Composable
fun AddonsScreen(
    viewModel: AddonsViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    val installed by viewModel.installed.collectAsState()
    val status by viewModel.status.collectAsState()
    var urlInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Addons", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(15.dp))
                Text(
                    "Bring your own Stremio v3 HTTPS manifest · stored locally in Room",
                    style = MaterialTheme.typography.labelSmall,
                    color = MythosColors.TextMuted,
                )
            }
            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                placeholder = { Text("https://.../manifest.json") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    if (urlInput.isNotBlank() && !status.installing) {
                        viewModel.install(urlInput) { urlInput = "" }
                    }
                },
                enabled = !status.installing && urlInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (status.installing) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Text("Install Addon")
                }
            }

            status.message?.let { msg ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (status.isError) Color(0xFFFF6B6B) else tokens.accent,
                )
            }
            Spacer(Modifier.height(16.dp))
            Text("Installed (${installed.size})", style = MaterialTheme.typography.headlineSmall)
        }

        if (installed.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MythosColors.Abyss)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Extension, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(34.dp))
                        Text("No addons installed", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Paste any Stremio v3 HTTPS manifest.json URL above to load catalogs, search, details, streams, and subtitles.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MythosColors.TextMuted,
                        )
                    }
                }
            }
        } else {
            items(installed, key = { it.id }) { addon ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MythosColors.Abyss)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (!addon.manifest.logo.isNullOrBlank()) {
                            AsyncImage(
                                model = addon.manifest.logo,
                                contentDescription = addon.manifest.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MythosColors.Mist),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MythosColors.Mist),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Extension, contentDescription = null, tint = tokens.accent)
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(addon.manifest.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "v${addon.manifest.version} · ${addon.manifest.catalogs.size} catalog(s) · ${addon.manifest.resources.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (addon.manifest.description.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    addon.manifest.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MythosColors.TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Switch(
                            checked = addon.enabled,
                            onCheckedChange = { viewModel.toggle(addon, it) },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.clickable { viewModel.runDiagnostics(addon) },
                        ) {
                            Icon(Icons.Rounded.BugReport, contentDescription = "Test Diagnostics", tint = tokens.accent, modifier = Modifier.size(16.dp))
                            Text("Test", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.clickable { viewModel.refresh(addon) },
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = MythosColors.TextSecondary, modifier = Modifier.size(16.dp))
                            Text("Refresh", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.clickable { viewModel.remove(addon.id) },
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = Color(0xFFFF6B6B), modifier = Modifier.size(16.dp))
                            Text("Remove", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFF6B6B))
                        }
                    }
                }
            }
        }
    }
}
