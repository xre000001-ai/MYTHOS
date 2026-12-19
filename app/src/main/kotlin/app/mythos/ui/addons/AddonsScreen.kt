package app.mythos.ui.addons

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import app.mythos.core.designsystem.components.MythosInputField
import app.mythos.core.designsystem.theme.LocalMythosLayout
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
 * Adaptive 2-column grid on rotated tablets; ZERO default or pre-installed addons.
 */
@Composable
fun AddonsScreen(
    viewModel: AddonsViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val installed by viewModel.installed.collectAsState()
    val status by viewModel.status.collectAsState()
    var urlInput by remember { mutableStateOf("") }
    val twoCol = layout.isMediumOrWider

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = layout.edgePadding,
            end = layout.edgePadding,
            top = 16.dp,
            bottom = layout.bottomContentPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 720.dp)) {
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

                MythosInputField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    placeholder = "https://.../manifest.json",
                    leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(18.dp)) },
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
                    shape = RoundedCornerShape(8.dp),
                    modifier = if (twoCol) Modifier.widthIn(min = 200.dp) else Modifier.fillMaxWidth(),
                ) {
                    if (status.installing) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Text("Install Addon", style = MaterialTheme.typography.titleMedium)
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
            }
            Spacer(Modifier.height(18.dp))
            Text("Installed (${installed.size})", style = MaterialTheme.typography.headlineSmall)
        }

        if (installed.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MythosColors.Abyss)
                        .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(16.dp))
                        .padding(28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Extension, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(36.dp))
                        Text("No addons installed", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Paste any Stremio v3 HTTPS manifest.json URL above to load catalogs, search, details, streams, and subtitles.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MythosColors.TextMuted,
                        )
                    }
                }
            }
        } else if (twoCol) {
            val rows = installed.chunked(2)
            itemsIndexed(rows, key = { idx, pair -> "addon_row_${idx}_${pair.first().id}" }) { _, pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { addon ->
                        AddonCard(
                            addon = addon,
                            accent = tokens.accent,
                            onToggle = { viewModel.toggle(addon, it) },
                            onTest = { viewModel.runDiagnostics(addon) },
                            onRefresh = { viewModel.refresh(addon) },
                            onRemove = { viewModel.remove(addon.id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            itemsIndexed(installed, key = { _, it -> it.id }) { _, addon ->
                AddonCard(
                    addon = addon,
                    accent = tokens.accent,
                    onToggle = { viewModel.toggle(addon, it) },
                    onTest = { viewModel.runDiagnostics(addon) },
                    onRefresh = { viewModel.refresh(addon) },
                    onRemove = { viewModel.remove(addon.id) },
                )
            }
        }
    }
}

@Composable
private fun AddonCard(
    addon: InstalledAddon,
    accent: Color,
    onToggle: (Boolean) -> Unit,
    onTest: () -> Unit,
    onRefresh: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MythosColors.Abyss)
            .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(14.dp))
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
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MythosColors.Mist),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MythosColors.Mist),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Extension, contentDescription = null, tint = accent)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(addon.manifest.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "v${addon.manifest.version} · ${addon.manifest.catalogs.size} catalog(s) · ${addon.manifest.resources.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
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

            Switch(checked = addon.enabled, onCheckedChange = onToggle)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.clickable(onClick = onTest),
            ) {
                Icon(Icons.Rounded.BugReport, contentDescription = "Test Diagnostics", tint = accent, modifier = Modifier.size(16.dp))
                Text("Test", style = MaterialTheme.typography.labelSmall, color = accent)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.clickable(onClick = onRefresh),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = MythosColors.TextSecondary, modifier = Modifier.size(16.dp))
                Text("Refresh", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.clickable(onClick = onRemove),
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = Color(0xFFFF6B6B), modifier = Modifier.size(16.dp))
                Text("Remove", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFF6B6B))
            }
        }
    }
}
