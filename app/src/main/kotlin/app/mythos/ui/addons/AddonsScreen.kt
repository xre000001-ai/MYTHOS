package app.mythos.ui.addons

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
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
import app.mythos.core.sources.remote.AddonManifestClient
import app.mythos.data.InstalledAddon
import app.mythos.data.InstalledAddonRepository
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.net.URI
import javax.inject.Inject

private val HealthyGreen = Color(0xFF3FB950)
private val ConfigBlue = Color(0xFF58A6FF)
private val P2pAmber = Color(0xFFF5A623)
private val DangerCoral = Color(0xFFFF6B6B)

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

private enum class AddonFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    PINNED("Pinned"),
    STREAMS("Streams"),
    CATALOGS("Catalogs"),
}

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

    fun showInfo(message: String, isError: Boolean = false) {
        _status.value = AddonsUiStatus(busy = false, message = message, isError = isError)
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

    fun togglePin(addon: InstalledAddon) {
        val next = !addon.isPinned
        viewModelScope.launch {
            repo.setPinned(addon, next)
            _status.value = AddonsUiStatus(
                message = if (next) "Pinned ${addon.manifest.name} to top" else "Unpinned ${addon.manifest.name}",
            )
        }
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
            val results = coroutineScope {
                snapshot.map { addon ->
                    async {
                        repo.refreshAddon(addon).fold(
                            onSuccess = { true },
                            onFailure = { err ->
                                if (err is CancellationException) throw err
                                false
                            },
                        )
                    }
                }.awaitAll()
            }
            val ok = results.count { it }
            val fail = results.size - ok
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
            try {
                val steps = repo.runDiagnostics(addon.manifestUrl)
                _diagnostics.value = DiagnosticsReport(addonName = addon.manifest.name, loading = false, steps = steps)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _diagnostics.value = DiagnosticsReport(
                    addonName = addon.manifest.name,
                    loading = false,
                    steps = listOf(AddonDiagnosticStep("Diagnostics", false, t.message ?: "Unexpected error")),
                )
            }
        }
    }
}

/**
 * NuvioMobile-Enhanced Addons Manager — polished matte-obsidian edition:
 * - 4-stat overview strip (Installed, Active, Pinned, Catalogs)
 * - HTTPS / stremio:// / nuvio:// repository installer with live host preview
 * - Search + smart filter pills (All, Active, Pinned, Streams, Catalogs)
 * - Pinned-first Room sorting (zero DB migration), manifest background banner fade,
 *   CONFIG & P2P badges, Configure launch, Addon Manage bottom sheet,
 *   structured diagnostics, and safe removal confirmation.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddonsScreen(
    viewModel: AddonsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val clipboard = LocalClipboardManager.current
    val installed by viewModel.installed.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()

    var urlInput by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(AddonFilter.ALL) }
    var pendingDelete by remember { mutableStateOf<InstalledAddon?>(null) }
    var selectedAddonId by remember { mutableStateOf<String?>(null) }

    val selectedAddon = remember(selectedAddonId, installed) {
        selectedAddonId?.let { id -> installed.firstOrNull { it.id == id } }
    }

    val openConfigurePage: (InstalledAddon) -> Unit = { addon ->
        val configUrl = AddonManifestClient.configureUrl(addon.manifestUrl)
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, configUrl.toUri()))
        }.onFailure {
            viewModel.showInfo("Could not open browser for configuration", isError = true)
        }
    }

    val twoCol = layout.isMediumOrWider
    val enabledCount = remember(installed) { installed.count { it.enabled } }
    val pinnedCount = remember(installed) { installed.count { it.isPinned } }
    val streamAddonCount = remember(installed) { installed.count { "stream" in it.manifest.resources } }
    val catalogAddonCount = remember(installed) { installed.count { it.manifest.catalogs.isNotEmpty() } }
    val totalActiveCatalogs = remember(installed) {
        installed.filter { it.enabled }.sumOf { it.manifest.catalogs.size }
    }

    val deepLinkPreviewHost = remember(urlInput) {
        val trimmed = urlInput.trim()
        if (trimmed.startsWith("stremio://", true) || trimmed.startsWith("nuvio://", true)) {
            extractHost(AddonManifestClient.normalizeManifestUrl(trimmed)).takeIf { it.isNotBlank() }
        } else {
            null
        }
    }

    val filteredAddons = remember(installed, selectedFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        installed.filter { addon ->
            val matchesFilter = when (selectedFilter) {
                AddonFilter.ALL -> true
                AddonFilter.ACTIVE -> addon.enabled
                AddonFilter.PINNED -> addon.isPinned
                AddonFilter.STREAMS -> "stream" in addon.manifest.resources
                AddonFilter.CATALOGS -> addon.manifest.catalogs.isNotEmpty()
            }
            if (!matchesFilter) return@filter false
            if (q.isEmpty()) return@filter true
            val host = extractHost(addon.manifestUrl).lowercase()
            addon.manifest.name.lowercase().contains(q) ||
                addon.manifest.description.lowercase().contains(q) ||
                host.contains(q)
        }
    }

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
                        if (selectedAddonId == addon.id) selectedAddonId = null
                        pendingDelete = null
                    },
                ) {
                    Text("Remove", color = DangerCoral, fontWeight = FontWeight.SemiBold)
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
                                    tint = if (step.passed) HealthyGreen else DangerCoral,
                                    modifier = Modifier.size(18.dp).padding(top = 1.dp),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        step.step,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                    )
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

    selectedAddon?.let { addon ->
        ModalBottomSheet(
            onDismissRequest = { selectedAddonId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = Color(0xFF0D0E14),
            scrimColor = Color.Black.copy(alpha = 0.66f),
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 12.dp, bottom = 6.dp)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.24f)),
                )
            },
        ) {
            AddonManageSheetContent(
                addon = addon,
                accent = tokens.accent,
                onToggle = { viewModel.toggle(addon, it) },
                onTogglePin = { viewModel.togglePin(addon) },
                onConfigure = { openConfigurePage(addon) },
                onCopyUrl = {
                    clipboard.setText(AnnotatedString(addon.manifestUrl))
                    viewModel.showInfo("Copied manifest URL for ${addon.manifest.name}")
                },
                onTest = { viewModel.runDiagnostics(addon) },
                onRefresh = { viewModel.refresh(addon) },
                onRemove = {
                    selectedAddonId = null
                    pendingDelete = addon
                },
            )
        }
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
            Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Addons", style = MaterialTheme.typography.displaySmall)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Stremio v3 & Nuvio HTTP(S) repositories",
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
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = if (status.busy) MythosColors.TextMuted else tokens.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                "Refresh All",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                        }
                    }
                }

                if (installed.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatPill("Installed", installed.size.toString(), Color.White)
                        StatPill("Active", enabledCount.toString(), HealthyGreen)
                        StatPill("Pinned", pinnedCount.toString(), tokens.accent)
                        StatPill("Catalogs", totalActiveCatalogs.toString(), Color.White)
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Install Repository card (HTTPS, stremio://, nuvio://)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MythosColors.Abyss)
                        .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Add Repository",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                        Text(
                            "HTTP(S) · stremio:// · nuvio://",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MythosColors.TextMuted,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MythosInputField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            placeholder = "https://…/manifest.json",
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Link,
                                    contentDescription = null,
                                    tint = MythosColors.TextMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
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

                    if (deepLinkPreviewHost != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                "Deep link will upgrade to HTTPS · $deepLinkPreviewHost",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = MythosColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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
                        modifier = if (twoCol) Modifier.widthIn(min = 190.dp) else Modifier.fillMaxWidth(),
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
                                .background(if (status.isError) DangerCoral.copy(alpha = 0.12f) else tokens.accent.copy(alpha = 0.12f))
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

        if (installed.isNotEmpty()) {
            item(key = "addons_filters") {
                Column(
                    modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (installed.size >= 3) {
                        MythosInputField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = "Filter installed addons…",
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MythosColors.TextMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            trailingIcon = if (searchQuery.isNotBlank()) {
                                {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Clear filter",
                                        tint = MythosColors.TextMuted,
                                        modifier = Modifier.size(17.dp).clickable { searchQuery = "" },
                                    )
                                }
                            } else {
                                null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AddonFilter.entries.forEach { filter ->
                            val count = when (filter) {
                                AddonFilter.ALL -> installed.size
                                AddonFilter.ACTIVE -> enabledCount
                                AddonFilter.PINNED -> pinnedCount
                                AddonFilter.STREAMS -> streamAddonCount
                                AddonFilter.CATALOGS -> catalogAddonCount
                            }
                            val selected = selectedFilter == filter
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) tokens.accent.copy(alpha = 0.22f) else MythosColors.Abyss)
                                    .border(
                                        0.75.dp,
                                        if (selected) tokens.accent.copy(alpha = 0.72f) else MythosColors.HairlineSubtle,
                                        RoundedCornerShape(50),
                                    )
                                    .clickable { selectedFilter = filter }
                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (selected) Color.White else MythosColors.TextSecondary,
                                )
                                if (count > 0) {
                                    Text(
                                        text = count.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = if (selected) tokens.accent else MythosColors.TextMuted,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (installed.isEmpty()) {
            item(key = "addons_empty") {
                Column(
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MythosColors.Abyss)
                        .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(18.dp))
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
                        "Paste any HTTPS, stremio://, or nuvio:// manifest link above to populate Home, Search, Streams, and Subtitles.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MythosColors.TextMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 420.dp),
                    )
                }
            }
        } else if (filteredAddons.isEmpty()) {
            item(key = "addons_no_match") {
                Column(
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MythosColors.Abyss)
                        .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(16.dp))
                        .padding(vertical = 28.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("No matching addons", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(
                        "Adjust your filter or search query to see installed repositories.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextMuted,
                        textAlign = TextAlign.Center,
                    )
                    TextButton(
                        onClick = {
                            selectedFilter = AddonFilter.ALL
                            searchQuery = ""
                        },
                    ) {
                        Text("Clear Filters", color = tokens.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else if (twoCol) {
            val rows = filteredAddons.chunked(2)
            itemsIndexed(rows, key = { idx, pair -> "addon_row_${idx}_${pair.first().id}" }) { _, pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { addon ->
                        AddonCard(
                            addon = addon,
                            accent = tokens.accent,
                            onOpenDetails = { selectedAddonId = addon.id },
                            onToggle = { viewModel.toggle(addon, it) },
                            onTogglePin = { viewModel.togglePin(addon) },
                            onConfigure = { openConfigurePage(addon) },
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
            itemsIndexed(filteredAddons, key = { _, it -> it.id }) { _, addon ->
                AddonCard(
                    addon = addon,
                    accent = tokens.accent,
                    onOpenDetails = { selectedAddonId = addon.id },
                    onToggle = { viewModel.toggle(addon, it) },
                    onTogglePin = { viewModel.togglePin(addon) },
                    onConfigure = { openConfigurePage(addon) },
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
    onOpenDetails: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onTogglePin: () -> Unit,
    onConfigure: () -> Unit,
    onTest: () -> Unit,
    onRefresh: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hostLabel = remember(addon.manifestUrl) { extractHost(addon.manifestUrl) }
    var logoFailed by remember(addon.manifest.logo) { mutableStateOf(false) }
    var bgFailed by remember(addon.manifest.background) { mutableStateOf(false) }
    val showBanner = !addon.manifest.background.isNullOrBlank() && !bgFailed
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
    val cardShape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (addon.enabled) 1f else 0.62f)
            .clip(cardShape)
            .background(MythosColors.Abyss)
            .border(
                width = if (addon.isPinned && addon.enabled) 1.dp else 0.75.dp,
                color = when {
                    addon.isPinned && addon.enabled -> accent.copy(alpha = 0.52f)
                    addon.enabled -> MythosColors.HairlineSubtle
                    else -> Color.White.copy(alpha = 0.05f)
                },
                shape = cardShape,
            )
            .clickable(onClick = onOpenDetails),
    ) {
        // Optional subtle manifest banner artwork fading into obsidian (zero dynamic blur)
        if (showBanner) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
                    .align(Alignment.TopCenter),
            ) {
                val bannerContext = LocalContext.current
                val bannerReq = remember(addon.manifest.background) {
                    addon.manifest.background?.takeIf { it.isNotBlank() }?.let {
                        ImageRequest.Builder(bannerContext).data(it).size(1080, 540).precision(Precision.INEXACT).build()
                    }
                }
                AsyncImage(
                    model = bannerReq,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = { bgFailed = true },
                    modifier = Modifier.fillMaxSize().alpha(0.22f),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to MythosColors.Abyss,
                            ),
                        ),
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AddonLogoAvatar(
                    logoUrl = addon.manifest.logo,
                    name = addon.manifest.name,
                    monogram = monogram,
                    accent = accent,
                    failed = logoFailed,
                    onError = { logoFailed = true },
                )

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            addon.manifest.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        BadgeTag("v${addon.manifest.version}", MythosColors.Mist, MythosColors.TextSecondary)
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (hostLabel.isNotBlank()) {
                            Text(
                                hostLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MythosColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (addon.isPinned) {
                            BadgeTag("PINNED", accent.copy(alpha = 0.22f), accent)
                        }
                        if (addon.manifest.configurable) {
                            BadgeTag("CONFIG", ConfigBlue.copy(alpha = 0.16f), ConfigBlue)
                        }
                        if (addon.manifest.isP2p) {
                            BadgeTag("P2P", P2pAmber.copy(alpha = 0.16f), P2pAmber)
                        }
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompactActionChip(
                        icon = Icons.Rounded.PushPin,
                        label = if (addon.isPinned) "Pinned" else "Pin",
                        tint = if (addon.isPinned) accent else Color.White.copy(alpha = 0.78f),
                        background = if (addon.isPinned) accent.copy(alpha = 0.16f) else Color.Transparent,
                        onClick = onTogglePin,
                    )
                    if (addon.manifest.configurable) {
                        CompactActionChip(
                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                            label = "Config",
                            tint = ConfigBlue,
                            background = ConfigBlue.copy(alpha = 0.12f),
                            onClick = onConfigure,
                        )
                    } else {
                        CompactActionChip(
                            icon = Icons.Rounded.Tune,
                            label = "Manage",
                            tint = Color.White.copy(alpha = 0.82f),
                            background = Color.Transparent,
                            onClick = onOpenDetails,
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CardIconAction(Icons.Rounded.BugReport, "Diagnostics", accent, onTest)
                    CardIconAction(Icons.Rounded.Refresh, "Refresh", Color.White.copy(alpha = 0.80f), onRefresh)
                    CardIconAction(Icons.Rounded.DeleteOutline, "Remove", DangerCoral, onRemove)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddonManageSheetContent(
    addon: InstalledAddon,
    accent: Color,
    onToggle: (Boolean) -> Unit,
    onTogglePin: () -> Unit,
    onConfigure: () -> Unit,
    onCopyUrl: () -> Unit,
    onTest: () -> Unit,
    onRefresh: () -> Unit,
    onRemove: () -> Unit,
) {
    val hostLabel = remember(addon.manifestUrl) { extractHost(addon.manifestUrl) }
    var logoFailed by remember(addon.manifest.logo) { mutableStateOf(false) }
    val monogram = remember(addon.manifest.name) {
        addon.manifest.name.trim().split(" ").take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "A" }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AddonLogoAvatar(
                logoUrl = addon.manifest.logo,
                name = addon.manifest.name,
                monogram = monogram,
                accent = accent,
                failed = logoFailed,
                onError = { logoFailed = true },
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    addon.manifest.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "v${addon.manifest.version}" + if (hostLabel.isNotBlank()) " · $hostLabel" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MythosColors.TextMuted,
                )
            }
            Switch(checked = addon.enabled, onCheckedChange = onToggle)
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BadgeTag(
                label = if (addon.enabled) "ACTIVE" else "DISABLED",
                background = if (addon.enabled) HealthyGreen.copy(alpha = 0.16f) else MythosColors.Mist,
                textColor = if (addon.enabled) HealthyGreen else MythosColors.TextMuted,
            )
            if (addon.isPinned) {
                BadgeTag("PINNED TO TOP", accent.copy(alpha = 0.22f), accent)
            }
            if (addon.manifest.configurable) {
                BadgeTag("CONFIGURABLE", ConfigBlue.copy(alpha = 0.16f), ConfigBlue)
            }
            if (addon.manifest.configurationRequired) {
                BadgeTag("SETUP REQUIRED", P2pAmber.copy(alpha = 0.18f), P2pAmber)
            }
            if (addon.manifest.isP2p) {
                BadgeTag("P2P", P2pAmber.copy(alpha = 0.16f), P2pAmber)
            }
        }

        if (addon.manifest.description.isNotBlank()) {
            Text(
                addon.manifest.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MythosColors.TextSecondary,
            )
        }

        if (addon.manifest.isP2p) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(P2pAmber.copy(alpha = 0.10f))
                    .border(0.75.dp, P2pAmber.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = P2pAmber, modifier = Modifier.size(16.dp).padding(top = 1.dp))
                Text(
                    "This addon advertises P2P streams. Mythos skips raw infoHash torrents and plays direct HTTPS streams only.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MythosColors.TextSecondary,
                )
            }
        }

        // Action grid
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SheetActionPill(
                icon = Icons.Rounded.PushPin,
                label = if (addon.isPinned) "Unpin" else "Pin to Top",
                tint = if (addon.isPinned) accent else Color.White,
                onClick = onTogglePin,
            )
            if (addon.manifest.configurable) {
                SheetActionPill(Icons.AutoMirrored.Rounded.OpenInNew, "Configure", ConfigBlue, onConfigure)
            }
            SheetActionPill(Icons.Rounded.ContentCopy, "Copy URL", Color.White, onCopyUrl)
            SheetActionPill(Icons.Rounded.BugReport, "Diagnostics", accent, onTest)
            SheetActionPill(Icons.Rounded.Refresh, "Refresh", Color.White, onRefresh)
            SheetActionPill(Icons.Rounded.DeleteOutline, "Remove", DangerCoral, onRemove)
        }

        if (addon.manifest.types.isNotEmpty()) {
            SheetMetaGroup("Types", addon.manifest.types.map { it.uppercase() })
        }

        if (addon.manifest.resources.isNotEmpty()) {
            SheetMetaGroup("Resources", addon.manifest.resources.map { it.replaceFirstChar(Char::uppercase) })
        }

        if (addon.manifest.idPrefixes.isNotEmpty()) {
            SheetMetaGroup("ID Prefixes", addon.manifest.idPrefixes)
        }

        if (addon.manifest.catalogs.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Catalogs (${addon.manifest.catalogs.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
                addon.manifest.catalogs.forEach { cat ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MythosColors.Abyss)
                            .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                cat.name,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                cat.id,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MythosColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            BadgeTag(cat.type.uppercase(), MythosColors.Mist, MythosColors.TextSecondary)
                            if (cat.supportsSearch()) {
                                BadgeTag("SEARCH", accent.copy(alpha = 0.16f), accent)
                            }
                            if (cat.extra.any { it.name.equals("genre", true) }) {
                                BadgeTag("GENRE", MythosColors.Mist, Color.White.copy(alpha = 0.80f))
                            }
                            if (cat.requiresExtra()) {
                                BadgeTag("REQ", P2pAmber.copy(alpha = 0.16f), P2pAmber)
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun AddonLogoAvatar(
    logoUrl: String?,
    name: String,
    monogram: String,
    accent: Color,
    failed: Boolean,
    onError: () -> Unit,
) {
    if (!logoUrl.isNullOrBlank() && !failed) {
        val ctx = LocalContext.current
        val logoReq = remember(logoUrl) {
            ImageRequest.Builder(ctx).data(logoUrl).size(192, 192).precision(Precision.INEXACT).build()
        }
        AsyncImage(
            model = logoReq,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            onError = { onError() },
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
}

@Composable
private fun BadgeTag(label: String, background: Color, textColor: Color) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
        color = textColor,
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(background)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun CompactActionChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    background: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = tint,
        )
    }
}

@Composable
private fun CardIconAction(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(MythosColors.Mist.copy(alpha = 0.55f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun SheetActionPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MythosColors.Mist)
            .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = tint)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SheetMetaGroup(title: String, items: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MythosColors.TextMuted,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MythosColors.Mist)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

private fun extractHost(url: String): String =
    runCatching { URI(url).host.orEmpty() }.getOrDefault("").removePrefix("www.")
