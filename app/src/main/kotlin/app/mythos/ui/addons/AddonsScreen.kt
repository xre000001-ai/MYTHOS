package app.mythos.ui.addons

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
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
import app.mythos.core.model.AddonStreamRetryConfig
import app.mythos.core.model.AddonStreamRetryMode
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

    val streamRetryConfigs: StateFlow<Map<String, AddonStreamRetryConfig>> = repo.streamRetryConfigs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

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

    fun moveAddon(addon: InstalledAddon, delta: Int) {
        viewModelScope.launch { repo.moveAddon(addon.id, delta) }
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

    fun setStreamRetryConfig(addon: InstalledAddon, config: AddonStreamRetryConfig) {
        viewModelScope.launch {
            repo.setStreamRetryConfig(addon.id, config)
            val msg = when (config.mode) {
                AddonStreamRetryMode.OFF -> "Auto-retry turned off for ${addon.manifest.name}"
                AddonStreamRetryMode.AFTER_DELAY ->
                    "${addon.manifest.name}: retry after ${config.clampedDelaySeconds}s"
                AddonStreamRetryMode.AFTER_FIRST_RESPONSE ->
                    "${addon.manifest.name}: retry after 1st response finishes"
            }
            _status.value = AddonsUiStatus(message = msg)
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
    onOpenPlugins: () -> Unit = {},
    viewModel: AddonsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val clipboard = LocalClipboardManager.current
    val installed by viewModel.installed.collectAsStateWithLifecycle()
    val streamRetryConfigs by viewModel.streamRetryConfigs.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()

    var urlInput by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(AddonFilter.ALL) }
    var pendingDelete by remember { mutableStateOf<InstalledAddon?>(null) }
    var selectedAddonId by remember { mutableStateOf<String?>(null) }
    var installerExpanded by rememberSaveable { mutableStateOf(false) }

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
                retryConfig = streamRetryConfigs[addon.id] ?: AddonStreamRetryConfig(),
                onUpdateRetryConfig = { viewModel.setStreamRetryConfig(addon, it) },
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

    val cols = when {
        layout.widthDp >= 1080 -> 3
        layout.isMediumOrWider -> 2
        else -> 1
    }
    val maxContentWidth = when {
        cols >= 3 -> 1320.dp
        cols == 2 -> 980.dp
        else -> 640.dp
    }
    val activeShare = if (installed.isEmpty()) 0f else enabledCount.toFloat() / installed.size.toFloat()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
    ) {
        // Subtle OLED ambient accent glow at the top edge (zero-box cinematic depth)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            tokens.accent.copy(alpha = 0.14f),
                            tokens.accent.copy(alpha = 0.04f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = layout.edgePadding,
                end = layout.edgePadding,
                top = if (layout.isMediumOrWider) 22.dp else 16.dp,
                bottom = layout.bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(if (layout.isMediumOrWider) 16.dp else 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "addons_header") {
                Column(
                    modifier = Modifier
                        .widthIn(max = maxContentWidth)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(if (layout.isMediumOrWider) 16.dp else 14.dp),
                ) {
                    // Adaptive hero header: stacked on phone, crisp single command row on tablet/wide
                    if (layout.isMediumOrWider) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    tokens.accent.copy(alpha = 0.28f),
                                                    tokens.accent.copy(alpha = 0.08f),
                                                ),
                                            ),
                                        )
                                        .border(0.85.dp, tokens.accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.Extension,
                                        contentDescription = null,
                                        tint = tokens.accent,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            "Addons",
                                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White,
                                        )
                                        if (installed.isNotEmpty()) {
                                            AddonLivePill(
                                                label = "$enabledCount active",
                                                color = if (enabledCount > 0) HealthyGreen else MythosColors.TextMuted,
                                            )
                                        }
                                    }
                                    Text(
                                        "Manage Stremio v3 manifests & Nuvio HTTP(S) repositories",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MythosColors.TextSecondary,
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AddonModeSwitcher(
                                    accent = tokens.accent,
                                    onOpenPlugins = onOpenPlugins,
                                )
                                if (installed.isNotEmpty()) {
                                    AddonRefreshPill(
                                        busy = status.busy,
                                        accent = tokens.accent,
                                        compact = false,
                                        onClick = { viewModel.refreshAll() },
                                    )
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            "Addons",
                                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White,
                                        )
                                        if (installed.isNotEmpty()) {
                                            AddonLivePill(
                                                label = "$enabledCount on",
                                                color = if (enabledCount > 0) HealthyGreen else MythosColors.TextMuted,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        "Stremio v3 & Nuvio HTTP(S) repositories",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MythosColors.TextMuted,
                                    )
                                }
                                if (installed.isNotEmpty()) {
                                    AddonRefreshPill(
                                        busy = status.busy,
                                        accent = tokens.accent,
                                        compact = true,
                                        onClick = { viewModel.refreshAll() },
                                    )
                                }
                            }
                            AddonModeSwitcher(
                                accent = tokens.accent,
                                onOpenPlugins = onOpenPlugins,
                                fullWidth = true,
                            )
                        }
                    }

                    // 4-metric obsidian overview strip
                    if (installed.isNotEmpty()) {
                        if (layout.isMediumOrWider) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AddonMetricTile(
                                    label = "Installed",
                                    value = installed.size.toString(),
                                    sub = "repositories",
                                    dotColor = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.weight(1f),
                                )
                                AddonMetricTile(
                                    label = "Active",
                                    value = enabledCount.toString(),
                                    sub = "${(activeShare * 100).toInt()}% online",
                                    dotColor = HealthyGreen,
                                    valueColor = HealthyGreen,
                                    modifier = Modifier.weight(1f),
                                )
                                AddonMetricTile(
                                    label = "Pinned",
                                    value = pinnedCount.toString(),
                                    sub = "priority top",
                                    dotColor = tokens.accent,
                                    valueColor = if (pinnedCount > 0) tokens.accent else Color.White,
                                    modifier = Modifier.weight(1f),
                                )
                                AddonMetricTile(
                                    label = "Catalogs",
                                    value = totalActiveCatalogs.toString(),
                                    sub = "live feeds",
                                    dotColor = ConfigBlue,
                                    valueColor = ConfigBlue,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                StatPill("Installed", installed.size.toString(), Color.White)
                                StatPill("Active", enabledCount.toString(), HealthyGreen)
                                StatPill("Pinned", pinnedCount.toString(), tokens.accent)
                                StatPill("Catalogs", totalActiveCatalogs.toString(), ConfigBlue)
                            }
                        }
                    }

                    // Hero Glass Repository Installer Card
                    val installerShape = RoundedCornerShape(20.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(installerShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF151722),
                                        Color(0xFF0C0E14),
                                    ),
                                ),
                            )
                            .border(
                                width = 0.9.dp,
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.16f),
                                        tokens.accent.copy(alpha = 0.18f),
                                        Color.White.copy(alpha = 0.05f),
                                    ),
                                ),
                                shape = installerShape,
                            )
                            .padding(if (layout.isMediumOrWider) 18.dp else 15.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val installerOpen = installerExpanded || installed.isEmpty()
                        val installerChevron by animateFloatAsState(
                            targetValue = if (installerOpen) 180f else 0f,
                            animationSpec = tween(200),
                            label = "installerChevron",
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { installerExpanded = !installerExpanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(tokens.accent.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = tokens.accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    "Add Repository",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BadgeTag("HTTPS", Color.White.copy(alpha = 0.08f), MythosColors.TextSecondary)
                                BadgeTag("stremio://", tokens.accent.copy(alpha = 0.16f), tokens.accent)
                                if (layout.isMediumOrWider) {
                                    BadgeTag("nuvio://", ConfigBlue.copy(alpha = 0.16f), ConfigBlue)
                                }
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = if (installerOpen) "Collapse installer" else "Expand installer",
                                    tint = MythosColors.TextMuted,
                                    modifier = Modifier.size(20.dp).rotate(installerChevron),
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = installerOpen,
                            enter = expandVertically(animationSpec = tween(200)) + androidx.compose.animation.fadeIn(tween(160)),
                            exit = shrinkVertically(animationSpec = tween(180)) + androidx.compose.animation.fadeOut(tween(120)),
                        ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (layout.isMediumOrWider) {
                            // Wide power bar: URL input + Paste/Clear + Install button in one sleek line
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MythosInputField(
                                    value = urlInput,
                                    onValueChange = { urlInput = it },
                                    placeholder = "Paste manifest URL (https://…/manifest.json)",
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
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.07f))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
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
                                        tint = Color.White.copy(alpha = 0.90f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Button(
                                    onClick = {
                                        if (urlInput.isNotBlank() && !status.busy) {
                                            viewModel.install(urlInput) { urlInput = "" }
                                        }
                                    },
                                    enabled = !status.busy && urlInput.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.accent,
                                        contentColor = Color.White,
                                        disabledContainerColor = Color.White.copy(alpha = 0.08f),
                                        disabledContentColor = MythosColors.TextMuted,
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(vertical = 13.dp, horizontal = 24.dp),
                                    modifier = Modifier.height(46.dp),
                                ) {
                                    if (status.busy) {
                                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                    } else {
                                        Text("Install Addon", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                                    }
                                }
                            }
                        } else {
                            // Phone layout: comfortable input + paste button, full-width bold CTA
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
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.07f))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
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
                                        tint = Color.White.copy(alpha = 0.90f),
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
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.accent,
                                    contentColor = Color.White,
                                    disabledContainerColor = Color.White.copy(alpha = 0.08f),
                                    disabledContentColor = MythosColors.TextMuted,
                                ),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(vertical = 12.dp, horizontal = 20.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (status.busy) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                } else {
                                    Text("Install Addon", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                }
                            }
                        }

                        if (deepLinkPreviewHost != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tokens.accent.copy(alpha = 0.10f))
                                    .border(0.75.dp, tokens.accent.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = tokens.accent,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    "Deep link upgrades cleanly to HTTPS · $deepLinkPreviewHost",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = Color.White.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        status.message?.let { msg ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (status.isError) DangerCoral.copy(alpha = 0.12f) else HealthyGreen.copy(alpha = 0.12f))
                                    .border(
                                        0.75.dp,
                                        if (status.isError) DangerCoral.copy(alpha = 0.30f) else HealthyGreen.copy(alpha = 0.30f),
                                        RoundedCornerShape(10.dp),
                                    )
                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = if (status.isError) Color(0xFFFF9A9A) else Color(0xFF7EE787),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    tint = MythosColors.TextMuted,
                                    modifier = Modifier.size(16.dp).clickable { viewModel.clearStatus() },
                                )
                            }
                        }
                        }
                        }
                    }
                }
            }

            if (installed.isNotEmpty()) {
                item(key = "addons_filters") {
                    val searchField: @Composable (Modifier) -> Unit = { mod ->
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
                            modifier = mod,
                        )
                    }
                    val filterStrip: @Composable () -> Unit = {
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
                                        .background(
                                            if (selected) {
                                                tokens.accent.copy(alpha = 0.22f)
                                            } else {
                                                Color(0xFF12141C)
                                            },
                                        )
                                        .border(
                                            0.85.dp,
                                            if (selected) tokens.accent.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.09f),
                                            RoundedCornerShape(50),
                                        )
                                        .clickable { selectedFilter = filter }
                                        .padding(horizontal = 13.dp, vertical = 8.dp),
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
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(
                                                    if (selected) tokens.accent.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.07f),
                                                )
                                                .padding(horizontal = 6.dp, vertical = 1.dp),
                                        ) {
                                            Text(
                                                text = count.toString(),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                                color = if (selected) Color.White else MythosColors.TextMuted,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (layout.isMediumOrWider && installed.size >= 3) {
                        Row(
                            modifier = Modifier
                                .widthIn(max = maxContentWidth)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            searchField(Modifier.weight(1f))
                            filterStrip()
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .widthIn(max = maxContentWidth)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (installed.size >= 3) searchField(Modifier.fillMaxWidth())
                            filterStrip()
                        }
                    }
                }
            }

            if (installed.isEmpty()) {
                item(key = "addons_empty") {
                    Column(
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF141620), Color(0xFF0A0B0F)),
                                ),
                            )
                            .border(0.85.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(22.dp))
                            .padding(vertical = 42.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(tokens.accent.copy(alpha = 0.14f))
                                .border(0.85.dp, tokens.accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Extension, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(30.dp))
                        }
                        Text(
                            "No addons installed yet",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                        Text(
                            "Paste any HTTPS, stremio://, or nuvio:// manifest link above to unlock catalogs, streams, and subtitles — or switch to JS Plugins.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MythosColors.TextMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.widthIn(max = 460.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(tokens.accent.copy(alpha = 0.16f))
                                .border(0.75.dp, tokens.accent.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .clickable { onOpenPlugins() }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(Icons.Rounded.Code, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(16.dp))
                            Text(
                                "Browse JS Plugins",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                        }
                    }
                }
            } else if (filteredAddons.isEmpty()) {
                item(key = "addons_no_match") {
                    Column(
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF101219))
                            .border(0.75.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                            .padding(vertical = 32.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("No matching addons", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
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
                            Text("Clear Filters", color = tokens.accent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else if (cols >= 2) {
                val rows = filteredAddons.chunked(cols)
                itemsIndexed(rows, key = { idx, row -> "addon_row_${idx}_${row.first().id}" }) { _, row ->
                    Row(
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        row.forEach { addon ->
                            val globalIdx = installed.indexOfFirst { it.id == addon.id }
                            AddonCard(
                                addon = addon,
                                accent = tokens.accent,
                                retryConfig = streamRetryConfigs[addon.id],
                                canMoveUp = globalIdx > 0,
                                canMoveDown = globalIdx in 0 until installed.lastIndex,
                                onMoveUp = { viewModel.moveAddon(addon, -1) },
                                onMoveDown = { viewModel.moveAddon(addon, +1) },
                                onOpenDetails = { selectedAddonId = addon.id },
                                onToggle = { viewModel.toggle(addon, it) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(cols - row.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            } else {
                itemsIndexed(filteredAddons, key = { _, it -> it.id }) { _, addon ->
                    val globalIdx = installed.indexOfFirst { it.id == addon.id }
                    AddonCard(
                        addon = addon,
                        accent = tokens.accent,
                        retryConfig = streamRetryConfigs[addon.id],
                        canMoveUp = globalIdx > 0,
                        canMoveDown = globalIdx in 0 until installed.lastIndex,
                        onMoveUp = { viewModel.moveAddon(addon, -1) },
                        onMoveDown = { viewModel.moveAddon(addon, +1) },
                        onOpenDetails = { selectedAddonId = addon.id },
                        onToggle = { viewModel.toggle(addon, it) },
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun AddonLivePill(label: String, color: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .border(0.75.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = color,
        )
    }
}

@Composable
private fun AddonModeSwitcher(
    accent: Color,
    onOpenPlugins: () -> Unit,
    fullWidth: Boolean = false,
) {
    Row(
        modifier = (if (fullWidth) Modifier.fillMaxWidth() else Modifier)
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF12141C))
            .border(0.85.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(50))
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            modifier = (if (fullWidth) Modifier.weight(1f) else Modifier)
                .clip(RoundedCornerShape(50))
                .background(accent.copy(alpha = 0.22f))
                .border(0.75.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(50))
                .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.Extension, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                "Addons",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
        }
        Row(
            modifier = (if (fullWidth) Modifier.weight(1f) else Modifier)
                .clip(RoundedCornerShape(50))
                .clickable { onOpenPlugins() }
                .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.Code, contentDescription = null, tint = MythosColors.TextSecondary, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                "Plugins",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MythosColors.TextSecondary,
            )
        }
    }
}

@Composable
private fun AddonRefreshPill(
    busy: Boolean,
    accent: Color,
    compact: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF12141C))
            .border(0.85.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
            .clickable(enabled = !busy, onClick = onClick)
            .padding(horizontal = if (compact) 11.dp else 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            Icons.Rounded.Refresh,
            contentDescription = "Refresh All",
            tint = if (busy) MythosColors.TextMuted else accent,
            modifier = Modifier.size(16.dp),
        )
        if (!compact) {
            Text(
                "Refresh All",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
        }
    }
}

@Composable
private fun AddonMetricTile(
    label: String,
    value: String,
    sub: String,
    dotColor: Color,
    valueColor: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF131620), Color(0xFF0C0E14)),
                ),
            )
            .border(0.75.dp, Color.White.copy(alpha = 0.08f), shape)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, fontWeight = FontWeight.SemiBold),
                color = MythosColors.TextMuted,
            )
        }
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = valueColor,
            )
            Text(
                sub,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MythosColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 3.dp),
            )
        }
    }
}

@Composable
private fun StatPill(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF12141C))
            .border(0.75.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = valueColor)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
    }
}

@Composable
private fun AddonCard(
    addon: InstalledAddon,
    accent: Color,
    retryConfig: AddonStreamRetryConfig?,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onOpenDetails: () -> Unit,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var logoFailed by remember(addon.manifest.logo) { mutableStateOf(false) }
    val monogram = remember(addon.manifest.name) {
        addon.manifest.name.trim().split(" ").take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "A" }
    }
    val hostLabel = remember(addon.manifestUrl) { extractHost(addon.manifestUrl) }
    val hasStreams = remember(addon.manifest.resources, addon.manifest.resourceSpecs) {
        addon.manifest.supportsResource("stream")
    }
    val hasCatalogs = remember(addon.manifest.catalogs) { addon.manifest.catalogs.isNotEmpty() }
    val hasSubs = remember(addon.manifest.resources) { "subtitles" in addon.manifest.resources }
    val cardShape = RoundedCornerShape(18.dp)
    val railColor = when {
        !addon.enabled -> Color.White.copy(alpha = 0.10f)
        addon.isPinned -> accent
        else -> HealthyGreen.copy(alpha = 0.78f)
    }

    // Compact 90.dp obsidian glass card — minimized, uniform across 1/2/3 columns.
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(90.dp)
            .alpha(if (addon.enabled) 1f else 0.56f)
            .clip(cardShape)
            .background(
                Brush.linearGradient(
                    colors = if (addon.enabled) {
                        listOf(Color(0xFF161924), Color(0xFF0D0F16))
                    } else {
                        listOf(Color(0xFF0E1016), Color(0xFF090A0E))
                    },
                ),
            )
            .border(
                width = if (addon.isPinned && addon.enabled) 1.dp else 0.8.dp,
                color = when {
                    addon.isPinned && addon.enabled -> accent.copy(alpha = 0.56f)
                    addon.enabled -> Color.White.copy(alpha = 0.10f)
                    else -> Color.White.copy(alpha = 0.05f)
                },
                shape = cardShape,
            )
            .clickable(onClick = onOpenDetails),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Slim left priority/status rail
        Box(
            modifier = Modifier
                .width(3.5.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                .background(railColor),
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            AddonLogoAvatar(
                logoUrl = addon.manifest.logo,
                name = addon.manifest.name,
                monogram = monogram,
                accent = accent,
                failed = logoFailed,
                onError = { logoFailed = true },
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        addon.manifest.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (addon.isPinned) {
                        Icon(
                            Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = accent,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                Text(
                    text = hostLabel.ifBlank { "v${addon.manifest.version}" },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = MythosColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    BadgeTag("v${addon.manifest.version}", Color.White.copy(alpha = 0.08f), MythosColors.TextSecondary)
                    if (hasStreams) {
                        BadgeTag("STREAM", HealthyGreen.copy(alpha = 0.14f), HealthyGreen)
                    } else if (hasCatalogs) {
                        BadgeTag("CATALOG", ConfigBlue.copy(alpha = 0.14f), ConfigBlue)
                    } else if (hasSubs) {
                        BadgeTag("SUBS", Color(0xFFB392F0).copy(alpha = 0.16f), Color(0xFFCBB2FF))
                    }
                    if (hasStreams && retryConfig != null && retryConfig.isEnabled) {
                        BadgeTag(retryConfig.badgeLabel(), accent.copy(alpha = 0.18f), accent)
                    }
                    when {
                        addon.manifest.isP2p -> BadgeTag("P2P", P2pAmber.copy(alpha = 0.16f), P2pAmber)
                        addon.manifest.configurable -> BadgeTag("CFG", ConfigBlue.copy(alpha = 0.16f), ConfigBlue)
                    }
                }
            }

            // Sleek vertical reorder pill
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(10.dp))
                    .padding(vertical = 2.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(enabled = canMoveUp, onClick = onMoveUp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.ArrowUpward,
                        contentDescription = "Move up",
                        tint = if (canMoveUp) Color.White else MythosColors.TextMuted.copy(alpha = 0.25f),
                        modifier = Modifier.size(14.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(enabled = canMoveDown, onClick = onMoveDown),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.ArrowDownward,
                        contentDescription = "Move down",
                        tint = if (canMoveDown) Color.White else MythosColors.TextMuted.copy(alpha = 0.25f),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            Switch(checked = addon.enabled, onCheckedChange = onToggle)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddonManageSheetContent(
    addon: InstalledAddon,
    accent: Color,
    retryConfig: AddonStreamRetryConfig,
    onUpdateRetryConfig: (AddonStreamRetryConfig) -> Unit,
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

        if (addon.manifest.supportsResource("stream")) {
            AddonStreamRetrySection(
                config = retryConfig,
                accent = accent,
                onChange = onUpdateRetryConfig,
            )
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
                .size(42.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(MythosColors.Mist),
        )
    } else {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(accent.copy(alpha = 0.16f))
                .border(0.75.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(11.dp)),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddonStreamRetrySection(
    config: AddonStreamRetryConfig,
    accent: Color,
    onChange: (AddonStreamRetryConfig) -> Unit,
) {
    val presetDelays = remember { listOf(2, 3, 5, 7, 10, 15) }
    val activeDelay = config.clampedDelaySeconds

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MythosColors.Abyss)
            .border(
                width = if (config.isEnabled) 1.dp else 0.75.dp,
                color = if (config.isEnabled) accent.copy(alpha = 0.42f) else MythosColors.HairlineSubtle,
                shape = RoundedCornerShape(14.dp),
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = if (config.isEnabled) accent else MythosColors.TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    "Auto-Retry (Pre-warm)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
            }
            BadgeTag(
                label = if (config.isEnabled) config.badgeLabel() else "OFF",
                background = if (config.isEnabled) accent.copy(alpha = 0.18f) else MythosColors.Mist,
                textColor = if (config.isEnabled) accent else MythosColors.TextMuted,
            )
        }

        Text(
            "For addons that miss streams on the 1st request. The 1st response is discarded and only the retry result is shown.",
            style = MaterialTheme.typography.labelSmall,
            color = MythosColors.TextMuted,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AddonStreamRetryMode.entries.forEach { mode ->
                val selected = config.mode == mode
                RetryOptionChip(
                    label = mode.label,
                    selected = selected,
                    accent = accent,
                    onClick = {
                        onChange(config.copy(mode = mode, delaySeconds = activeDelay))
                    },
                )
            }
        }

        when (config.mode) {
            AddonStreamRetryMode.OFF -> Unit

            AddonStreamRetryMode.AFTER_DELAY -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Retry delay after fetch starts",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MythosColors.TextSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        presetDelays.forEach { sec ->
                            RetryOptionChip(
                                label = "${sec}s",
                                selected = activeDelay == sec,
                                accent = accent,
                                onClick = {
                                    onChange(config.copy(mode = AddonStreamRetryMode.AFTER_DELAY, delaySeconds = sec))
                                },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RetryStepperButton(
                            label = "−",
                            enabled = activeDelay > AddonStreamRetryConfig.MIN_DELAY_SECONDS,
                            onClick = {
                                onChange(
                                    config.copy(
                                        mode = AddonStreamRetryMode.AFTER_DELAY,
                                        delaySeconds = (activeDelay - 1).coerceAtLeast(AddonStreamRetryConfig.MIN_DELAY_SECONDS),
                                    ),
                                )
                            },
                        )
                        Text(
                            "${activeDelay}s",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.widthIn(min = 42.dp),
                        )
                        RetryStepperButton(
                            label = "+",
                            enabled = activeDelay < AddonStreamRetryConfig.MAX_DELAY_SECONDS,
                            onClick = {
                                onChange(
                                    config.copy(
                                        mode = AddonStreamRetryMode.AFTER_DELAY,
                                        delaySeconds = (activeDelay + 1).coerceAtMost(AddonStreamRetryConfig.MAX_DELAY_SECONDS),
                                    ),
                                )
                            },
                        )
                        Text(
                            "Fires retry ${activeDelay}s after start",
                            style = MaterialTheme.typography.labelSmall,
                            color = MythosColors.TextMuted,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            AddonStreamRetryMode.AFTER_FIRST_RESPONSE -> {
                Text(
                    "Waits for the 1st request to finish, discards it without showing it, then retries immediately and displays only the retry result.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MythosColors.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun RetryOptionChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        ),
        color = if (selected) Color.White else MythosColors.TextSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.05f))
            .border(
                width = if (selected) 1.dp else 0.75.dp,
                color = if (selected) accent.copy(alpha = 0.75f) else MythosColors.HairlineSubtle,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
    )
}

@Composable
private fun RetryStepperButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.03f))
            .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = if (enabled) Color.White else MythosColors.TextMuted.copy(alpha = 0.35f),
        )
    }
}

private fun extractHost(url: String): String =
    runCatching { URI(url).host.orEmpty() }.getOrDefault("").removePrefix("www.")
