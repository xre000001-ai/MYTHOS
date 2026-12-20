package app.mythos.ui.addons

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.designsystem.components.MythosInputField
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.sources.remote.AddonDiagnosticStep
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
import java.net.URI
import javax.inject.Inject

data class AddonsUiStatus(
    val busy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
)

data class DiagnosticsReport(
    val addonName: String,
    val loading: Boolean = false,
    val steps: List<AddonDiagnosticStep> = emptyList(),
)

@HiltViewModel
class AddonsViewModel @Inject constructor(
    private val repo: InstalledAddonRepository,
) : ViewModel() {

    val installed: StateFlow<List<InstalledAddon>> = repo.installedAddons
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _status = MutableStateFlow(AddonsUiStatus())
    val status: StateFlow<AddonsUiStatus> = _status.asStateFlow()

    private val _diagnostics = MutableStateFlow<DiagnosticsReport?>(null)
    val diagnostics: StateFlow<DiagnosticsReport?> = _diagnostics.asStateFlow()

    fun clearStatus() {
        _status.value = AddonsUiStatus()
    }

    fun dismissDiagnostics() {
        _diagnostics.value = null
    }

    fun install(url: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _status.value = AddonsUiStatus(busy = true, message = "Fetching manifest…")
            repo.installAddon(url).fold(
                onSuccess = { addon ->
                    _status.value = AddonsUiStatus(
                        busy = false,
                        message = "Installed ${addon.manifest.name} v${addon.manifest.version}",
                        isError = false,
                    )
                    onSuccess()
                },
                onFailure = { err ->
                    _status.value = AddonsUiStatus(
                        busy = false,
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
            _status.value = AddonsUiStatus(busy = true, message = "Refreshing ${addon.manifest.name}…")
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

    fun refreshAll() {
        val snapshot = installed.value
        if (snapshot.isEmpty() || _status.value.busy) return
        viewModelScope.launch {
            _status.value = AddonsUiStatus(busy = true, message = "Refreshing ${snapshot.size} addon(s)…")
            var ok = 0
            var fail = 0
            snapshot.forEach { addon ->
                repo.refreshAddon(addon).fold(
                    onSuccess = { ok++ },
                    onFailure = { fail++ },
                )
            }
            _status.value = AddonsUiStatus(
                busy = false,
                message = if (fail == 0) "Updated $ok addon(s)" else "$ok updated · $fail failed",
                isError = fail > 0 && ok == 0,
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
            _diagnostics.value = DiagnosticsReport(addonName = addon.manifest.name, loading = true)
            val steps = repo.runDiagnostics(addon.manifestUrl)
            _diagnostics.value = DiagnosticsReport(addonName = addon.manifest.name, loading = false, steps = steps)
        }
    }
}

/**
 * Vega / Nuvio-grade Stremio v3 Addon Manager:
 * clean stats header, paste-ready install bar, structured capability badges,
 * diagnostics dialog, and removal confirmation.
 */
@Composable
fun AddonsScreen(
    viewModel: AddonsViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val clipboard = LocalClipboardManager.current
    val installed by viewModel.installed.collectAsState()
    val status by viewModel.status.collectAsState()
    val diagnostics by viewModel.diagnostics.collectAsState()

    var urlInput by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<InstalledAddon?>(null) }

    val twoCol = layout.isMediumOrWider
    val enabledCount = remember(installed) { installed.count { it.enabled } }
    val catalogCount = remember(installed) { installed.filter { it.enabled }.sumOf { it.manifest.catalogs.size } }

    pendingDelete?.let { addon ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = MythosColors.Abyss,
            title = { Text("Remove Addon?") },
            text = {
                Text(
                    "Remove \"${addon.manifest.name}\" from this device? You can reinstall it anytime using its manifest URL.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MythosColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.remove(addon.id)
                        pendingDelete = null
                    },
                ) {
                    Text("Remove", color = Color(0xFFFF6B6B), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = MythosColors.TextSecondary)
                }
            },
        )
    }

    diagnostics?.let { report ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissDiagnostics() },
            containerColor = MythosColors.Abyss,
            title = {
                Column {
                    Text("Diagnostics", style = MaterialTheme.typography.headlineSmall)
                    Text(report.addonName, style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                }
            },
            text = {
                if (report.loading) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(color = tokens.accent, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                        Text("Checking manifest and endpoints…", style = MaterialTheme.typography.bodyMedium, color = MythosColors.TextSecondary)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        report.steps.forEach { step ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MythosColors.Mist)
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    imageVector = if (step.passed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (step.passed) Color(0xFF3FB950) else Color(0xFFFF6B6B),
                                    modifier = Modifier.size(18.dp).padding(top = 1.dp),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(step.step, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                                    Text(step.detail, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissDiagnostics() }) {
                    Text("Close", color = tokens.accent)
                }
            },
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = layout.edgePadding,
            end = layout.edgePadding,
            top = 18.dp,
            bottom = layout.bottomContentPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "addons_header") {
            Column(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Addons", style = MaterialTheme.typography.displaySmall)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Stremio v3 HTTPS repositories",
                            style = MaterialTheme.typography.labelMedium,
                            color = MythosColors.TextMuted,
                        )
                    }
                    if (installed.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MythosColors.Abyss)
                                .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(50))
                                .clickable(enabled = !status.busy) { viewModel.refreshAll() }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = if (status.busy) MythosColors.TextMuted else tokens.accent, modifier = Modifier.size(16.dp))
                            Text("Refresh All", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                        }
                    }
                }

                if (installed.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatPill("Installed", installed.size.toString(), Color.White)
                        StatPill("Active", enabledCount.toString(), tokens.accent)
                        StatPill("Catalogs", catalogCount.toString(), Color.White)
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Clean inline install card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MythosColors.Abyss)
                        .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        "Add Repository",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MythosInputField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            placeholder = "https://…/manifest.json or stremio://",
                            leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MythosColors.Mist)
                                .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(10.dp))
                                .clickable {
                                    if (urlInput.isNotBlank()) {
                                        urlInput = ""
                                    } else {
                                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                        if (pasted.isNotEmpty()) urlInput = pasted
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (urlInput.isNotBlank()) Icons.Rounded.Close else Icons.Rounded.ContentPaste,
                                contentDescription = if (urlInput.isNotBlank()) "Clear" else "Paste URL",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (urlInput.isNotBlank() && !status.busy) {
                                viewModel.install(urlInput) { urlInput = "" }
                            }
                        },
                        enabled = !status.busy && urlInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(vertical = 11.dp, horizontal = 20.dp),
                        modifier = if (twoCol) Modifier.widthIn(min = 180.dp) else Modifier.fillMaxWidth(),
                    ) {
                        if (status.busy) {
                            CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Text("Install Addon", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }

                    status.message?.let { msg ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (status.isError) Color(0xFFFF6B6B).copy(alpha = 0.12f) else tokens.accent.copy(alpha = 0.12f))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (status.isError) Color(0xFFFF8A8A) else tokens.accent,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Dismiss",
                                tint = MythosColors.TextMuted,
                                modifier = Modifier.size(15.dp).clickable { viewModel.clearStatus() },
                            )
                        }
                    }
                }
            }
        }

        if (installed.isEmpty()) {
            item(key = "addons_empty") {
                Column(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MythosColors.Abyss)
                        .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(16.dp))
                        .padding(vertical = 36.dp, horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MythosColors.Mist),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Extension, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(28.dp))
                    }
                    Text("No addons installed", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(
                        "Paste any HTTPS or stremio:// manifest link above to populate Home, Search, Streams, and Subtitles.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MythosColors.TextMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 400.dp),
                    )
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
                            onRemove = { pendingDelete = addon },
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
                    onRemove = { pendingDelete = addon },
                )
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MythosColors.Abyss)
            .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = valueColor)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
    val hostLabel = remember(addon.manifestUrl) {
        runCatching { URI(addon.manifestUrl).host.orEmpty() }.getOrDefault("").removePrefix("www.")
    }
    var logoFailed by remember(addon.manifest.logo) { mutableStateOf(false) }
    val monogram = remember(addon.manifest.name) {
        addon.manifest.name.trim().split(" ").take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "A" }
    }
    val capabilities = remember(addon.manifest.resources, addon.manifest.catalogs.size) {
        buildList {
            if (addon.manifest.catalogs.isNotEmpty()) add("Catalogs (${addon.manifest.catalogs.size})")
            if ("stream" in addon.manifest.resources) add("Streams")
            if ("meta" in addon.manifest.resources) add("Metadata")
            if ("subtitles" in addon.manifest.resources) add("Subtitles")
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (addon.enabled) 1f else 0.60f)
            .clip(RoundedCornerShape(16.dp))
            .background(MythosColors.Abyss)
            .border(
                width = 0.75.dp,
                color = if (addon.enabled) MythosColors.HairlineSubtle else Color.White.copy(alpha = 0.05f),
                shape = RoundedCornerShape(16.dp),
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!addon.manifest.logo.isNullOrBlank() && !logoFailed) {
                AsyncImage(
                    model = addon.manifest.logo,
                    contentDescription = addon.manifest.name,
                    contentScale = ContentScale.Crop,
                    onError = { logoFailed = true },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MythosColors.Mist),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.16f))
                        .border(0.75.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = monogram,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        addon.manifest.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        "v${addon.manifest.version}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MythosColors.TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MythosColors.Mist)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                if (hostLabel.isNotBlank()) {
                    Text(
                        hostLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Switch(checked = addon.enabled, onCheckedChange = onToggle)
        }

        if (addon.manifest.description.isNotBlank()) {
            Text(
                addon.manifest.description,
                style = MaterialTheme.typography.labelSmall,
                color = MythosColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (capabilities.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                capabilities.forEach { cap ->
                    Text(
                        text = cap,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                        color = if (addon.enabled) Color.White.copy(alpha = 0.88f) else MythosColors.TextMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MythosColors.Mist)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }

        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = 0.08f)))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AddonActionButton(Icons.Rounded.BugReport, "Diagnostics", accent, onTest)
            AddonActionButton(Icons.Rounded.Refresh, "Refresh", Color.White.copy(alpha = 0.82f), onRefresh)
            AddonActionButton(Icons.Rounded.DeleteOutline, "Remove", Color(0xFFFF6B6B), onRemove)
        }
    }
}

@Composable
private fun AddonActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium), color = tint)
    }
}
