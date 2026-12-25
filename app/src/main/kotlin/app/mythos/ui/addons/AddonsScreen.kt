package app.mythos.ui.addons

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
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
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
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
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
private val MinimalSurface = Color(0xFF111216)
private val MinimalBorder = Color.White.copy(alpha = 0.075f)
private val MinimalDivider = Color.White.copy(alpha = 0.06f)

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

private data class AddonSection(
    val title: String?,
    val items: List<InstalledAddon>,
)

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
 * Ultra-modern minimized Addons Manager:
 * - Single-row quiet header with collapsible inline repository installer & search
 * - Grouped hairline list (Pinned · Active · Disabled) on phones, clean 2-col grid on tablets
 * - Optional inline reorder mode + full Manage sheet with diagnostics, retry rules & catalogs.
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
    var showInstaller by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var reorderMode by remember { mutableStateOf(false) }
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

    val groupedSections = remember(filteredAddons, selectedFilter, searchQuery, reorderMode) {
        if (filteredAddons.isEmpty()) {
            emptyList()
        } else if (selectedFilter != AddonFilter.ALL || searchQuery.isNotBlank() || reorderMode) {
            listOf(AddonSection(title = null, items = filteredAddons))
        } else {
            val pinned = filteredAddons.filter { it.enabled && it.isPinned }
            val active = filteredAddons.filter { it.enabled && !it.isPinned }
            val disabled = filteredAddons.filter { !it.enabled }
            val distinctBuckets = listOf(pinned, active, disabled).count { it.isNotEmpty() }
            if (distinctBuckets <= 1) {
                val onlyTitle = if (disabled.isNotEmpty() && pinned.isEmpty() && active.isEmpty()) "Disabled" else null
                listOf(AddonSection(title = onlyTitle, items = filteredAddons))
            } else {
                buildList {
                    if (pinned.isNotEmpty()) add(AddonSection("Pinned", pinned))
                    if (active.isNotEmpty()) add(AddonSection("Active", active))
                    if (disabled.isNotEmpty()) add(AddonSection("Disabled", disabled))
                }
            }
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
        val globalIdx = installed.indexOfFirst { it.id == addon.id }
        ModalBottomSheet(
            onDismissRequest = { selectedAddonId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            containerColor = Color(0xFF0E0F14),
            scrimColor = Color.Black.copy(alpha = 0.66f),
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 12.dp, bottom = 6.dp)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f)),
                )
            },
        ) {
            AddonManageSheetContent(
                addon = addon,
                accent = tokens.accent,
                retryConfig = streamRetryConfigs[addon.id] ?: AddonStreamRetryConfig(),
                canMoveUp = globalIdx > 0,
                canMoveDown = globalIdx in 0 until installed.lastIndex,
                onMoveUp = { viewModel.moveAddon(addon, -1) },
                onMoveDown = { viewModel.moveAddon(addon, +1) },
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

    val isWide = layout.isMediumOrWider
    val maxContentWidth = if (isWide) 820.dp else 640.dp
    val installerOpen = showInstaller || installed.isEmpty()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = layout.edgePadding,
                end = layout.edgePadding,
                top = if (isWide) 22.dp else 14.dp,
                bottom = layout.bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 1. Minimal Command Header
            item(key = "addons_header") {
                Column(
                    modifier = Modifier
                        .widthIn(max = maxContentWidth)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Addons",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.5).sp,
                                ),
                                color = Color.White,
                            )
                            Text(
                                text = if (installed.isEmpty()) {
                                    "Stremio v3 manifests"
                                } else {
                                    "$enabledCount of ${installed.size} active · $totalActiveCatalogs catalogs"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                                color = MythosColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (installed.isNotEmpty()) {
                                MinimalHeaderIconBtn(
                                    icon = Icons.Rounded.Search,
                                    contentDescription = "Search addons",
                                    active = showSearch || searchQuery.isNotBlank(),
                                    onClick = {
                                        showSearch = !showSearch
                                        if (!showSearch) searchQuery = ""
                                    },
                                )
                                if (installed.size > 1) {
                                    MinimalHeaderIconBtn(
                                        icon = Icons.Rounded.Tune,
                                        contentDescription = "Reorder addons",
                                        active = reorderMode,
                                        onClick = { reorderMode = !reorderMode },
                                    )
                                }
                                MinimalHeaderIconBtn(
                                    icon = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh all",
                                    enabled = !status.busy,
                                    onClick = { viewModel.refreshAll() },
                                )
                            }

                            // Crisp minimal "+ Add" pill toggles the inline installer
                            Row(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(CircleShape)
                                    .background(if (installerOpen && installed.isNotEmpty()) Color.White.copy(alpha = 0.14f) else Color.White)
                                    .clickable { showInstaller = !showInstaller }
                                    .padding(horizontal = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = if (installerOpen && installed.isNotEmpty()) Icons.Rounded.Close else Icons.Rounded.Add,
                                    contentDescription = if (installerOpen) "Close installer" else "Add addon",
                                    tint = if (installerOpen && installed.isNotEmpty()) Color.White else Color(0xFF0A0A0C),
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (installerOpen && installed.isNotEmpty()) "Done" else "Add",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = if (installerOpen && installed.isNotEmpty()) Color.White else Color(0xFF0A0A0C),
                                )
                            }
                        }
                    }

                    // Slim segmented switcher (Addons | Plugins)
                    AddonModeSwitcher(
                        onOpenPlugins = onOpenPlugins,
                        fullWidth = !isWide,
                    )

                    // Collapsible inline repository installer
                    AnimatedVisibility(
                        visible = installerOpen,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MinimalSurface)
                                .border(0.5.dp, MinimalBorder, RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MythosInputField(
                                    value = urlInput,
                                    onValueChange = { urlInput = it },
                                    placeholder = "Paste manifest URL (https:// or stremio://)",
                                    shape = RoundedCornerShape(11.dp),
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Link,
                                            contentDescription = null,
                                            tint = MythosColors.TextMuted,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = if (urlInput.isNotBlank()) Icons.Rounded.Close else Icons.Rounded.ContentPaste,
                                            contentDescription = if (urlInput.isNotBlank()) "Clear" else "Paste URL",
                                            tint = MythosColors.TextSecondary,
                                            modifier = Modifier
                                                .size(17.dp)
                                                .clickable {
                                                    if (urlInput.isNotBlank()) {
                                                        urlInput = ""
                                                    } else {
                                                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                                        if (pasted.isNotEmpty()) urlInput = pasted
                                                    }
                                                },
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    modifier = Modifier
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(
                                            if (!status.busy && urlInput.isNotBlank()) Color.White
                                            else Color.White.copy(alpha = 0.08f),
                                        )
                                        .clickable(enabled = !status.busy && urlInput.isNotBlank()) {
                                            viewModel.install(urlInput) {
                                                urlInput = ""
                                                showInstaller = false
                                            }
                                        }
                                        .padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (status.busy) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    } else {
                                        Text(
                                            "Install",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = if (urlInput.isNotBlank()) Color(0xFF0A0A0C) else MythosColors.TextMuted,
                                        )
                                    }
                                }
                            }

                            if (deepLinkPreviewHost != null) {
                                Text(
                                    text = "Upgrades to HTTPS · $deepLinkPreviewHost",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = HealthyGreen.copy(alpha = 0.9f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                        }
                    }

                    // Compact status feedback strip
                    status.message?.let { msg ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (status.isError) DangerCoral.copy(alpha = 0.11f)
                                    else HealthyGreen.copy(alpha = 0.10f),
                                )
                                .border(
                                    0.5.dp,
                                    if (status.isError) DangerCoral.copy(alpha = 0.28f) else HealthyGreen.copy(alpha = 0.25f),
                                    RoundedCornerShape(12.dp),
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp),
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
                                modifier = Modifier.size(15.dp).clickable { viewModel.clearStatus() },
                            )
                        }
                        }
                        }
                    }
                }
            }

            // 2. Collapsible Search + Whisper-Clean Filter Strip
            if (installed.isNotEmpty()) {
                item(key = "addons_filters") {
                    Column(
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AnimatedVisibility(
                            visible = showSearch || searchQuery.isNotBlank(),
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            MythosInputField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = "Search addons…",
                                shape = CircleShape,
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = MythosColors.TextMuted,
                                        modifier = Modifier.size(17.dp),
                                    )
                                },
                                trailingIcon = if (searchQuery.isNotBlank()) {
                                    {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Clear search",
                                            tint = MythosColors.TextMuted,
                                            modifier = Modifier.size(16.dp).clickable { searchQuery = "" },
                                        )
                                    }
                                } else null,
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AddonFilter.entries.forEach { filter ->
                                val selected = selectedFilter == filter
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) Color.White else Color.White.copy(alpha = 0.05f))
                                        .clickable { selectedFilter = filter }
                                        .padding(horizontal = 13.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = filter.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        ),
                                        color = if (selected) Color(0xFF0A0A0C) else MythosColors.TextSecondary,
                                    )
                                }
                            }
                            if (reorderMode) {
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Reordering",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                                    color = tokens.accent,
                                )
                            }
                        }
                    }
                }
            }

            // 3. Organized Grouped Addon List or Empty States
            if (installed.isEmpty()) {
                item(key = "addons_empty") {
                    Column(
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth()
                            .padding(vertical = 44.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Extension,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.28f),
                            modifier = Modifier.size(34.dp),
                        )
                        Text(
                            "No addons installed",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                        Text(
                            "Paste any Stremio v3 manifest URL above to add catalogs and streams.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MythosColors.TextMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.widthIn(max = 320.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.07f))
                                .border(0.5.dp, MinimalBorder, CircleShape)
                                .clickable { onOpenPlugins() }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Code, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
                            Text(
                                "Browse JS Plugins",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = Color.White.copy(alpha = 0.9f),
                            )
                        }
                    }
                }
            } else if (groupedSections.isEmpty()) {
                item(key = "addons_no_match") {
                    Column(
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            "No matching addons",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                        TextButton(
                            onClick = {
                                selectedFilter = AddonFilter.ALL
                                searchQuery = ""
                            },
                        ) {
                            Text("Reset filter", color = tokens.accent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = groupedSections,
                    key = { idx, sec -> "sec_${idx}_${sec.title ?: "all"}" },
                ) { _, section ->
                    Column(
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        section.title?.let { label ->
                            Text(
                                text = label.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.sp,
                                ),
                                color = Color.White.copy(alpha = 0.42f),
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MinimalSurface)
                                .border(0.5.dp, MinimalBorder, RoundedCornerShape(16.dp)),
                        ) {
                            section.items.forEachIndexed { idx, addon ->
                                val globalIdx = installed.indexOfFirst { it.id == addon.id }
                                MinimalAddonRow(
                                    addon = addon,
                                    accent = tokens.accent,
                                    retryConfig = streamRetryConfigs[addon.id],
                                    reorderMode = reorderMode,
                                    canMoveUp = globalIdx > 0,
                                    canMoveDown = globalIdx in 0 until installed.lastIndex,
                                    onMoveUp = { viewModel.moveAddon(addon, -1) },
                                    onMoveDown = { viewModel.moveAddon(addon, +1) },
                                    onOpenDetails = { selectedAddonId = addon.id },
                                    onToggle = { viewModel.toggle(addon, it) },
                                )
                                if (idx < section.items.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 66.dp, end = 16.dp),
                                        thickness = 0.5.dp,
                                        color = MinimalDivider,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimalHeaderIconBtn(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (active) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f))
            .border(0.5.dp, if (active) Color.White.copy(alpha = 0.28f) else MinimalBorder, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> MythosColors.TextMuted.copy(alpha = 0.4f)
                active -> Color.White
                else -> Color.White.copy(alpha = 0.78f)
            },
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun AddonModeSwitcher(
    onOpenPlugins: () -> Unit,
    fullWidth: Boolean = false,
) {
    Row(
        modifier = (if (fullWidth) Modifier.fillMaxWidth() else Modifier.widthIn(min = 240.dp))
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.055f))
            .border(0.5.dp, MinimalBorder, CircleShape)
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = (if (fullWidth) Modifier.weight(1f) else Modifier)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
                .padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.Extension, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                "Addons",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
        }
        Row(
            modifier = (if (fullWidth) Modifier.weight(1f) else Modifier)
                .clip(CircleShape)
                .clickable { onOpenPlugins() }
                .padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.Code, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                "Plugins",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                color = MythosColors.TextMuted,
            )
        }
    }
}

@Composable
private fun MinimalAddonRow(
    addon: InstalledAddon,
    accent: Color,
    retryConfig: AddonStreamRetryConfig?,
    reorderMode: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onOpenDetails: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    var logoFailed by remember(addon.manifest.logo) { mutableStateOf(false) }
    val monogram = remember(addon.manifest.name) {
        addon.manifest.name.trim().split(" ").take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
            .ifBlank { "A" }
    }
    val subtitleLine = remember(addon.manifestUrl, addon.manifest, retryConfig) {
        val host = extractHost(addon.manifestUrl)
        val hasStreams = addon.manifest.supportsResource("stream")
        val hasCatalogs = addon.manifest.catalogs.isNotEmpty()
        val hasSubs = "subtitles" in addon.manifest.resources
        buildList {
            if (host.isNotBlank()) add(host)
            when {
                hasStreams && hasCatalogs -> add("Streams & Catalogs")
                hasStreams -> add("Streams")
                hasCatalogs -> add("${addon.manifest.catalogs.size} catalogs")
                hasSubs -> add("Subtitles")
            }
            if (hasStreams && retryConfig?.isEnabled == true) add(retryConfig.badgeLabel())
            if (addon.manifest.isP2p) add("P2P")
            add("v${addon.manifest.version}")
        }.joinToString(" · ")
    }
    val accentLum = accent.red * 0.299f + accent.green * 0.587f + accent.blue * 0.114f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetails)
            .padding(horizontal = 14.dp, vertical = 11.dp)
            .alpha(if (addon.enabled) 1f else 0.50f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AddonLogoAvatar(
            logoUrl = addon.manifest.logo,
            name = addon.manifest.name,
            monogram = monogram,
            accent = accent,
            failed = logoFailed,
            sizeDp = 38,
            onError = { logoFailed = true },
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = addon.manifest.name,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (addon.isPinned) {
                    Icon(
                        Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        tint = accent.copy(alpha = 0.88f),
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            Text(
                text = subtitleLine,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                color = MythosColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (reorderMode) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .clickable(enabled = canMoveUp, onClick = onMoveUp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.ArrowUpward,
                        contentDescription = "Move up",
                        tint = if (canMoveUp) Color.White else MythosColors.TextMuted.copy(alpha = 0.25f),
                        modifier = Modifier.size(15.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .clickable(enabled = canMoveDown, onClick = onMoveDown),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.ArrowDownward,
                        contentDescription = "Move down",
                        tint = if (canMoveDown) Color.White else MythosColors.TextMuted.copy(alpha = 0.25f),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        } else {
            Switch(
                checked = addon.enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = if (accentLum > 0.72f) Color(0xFF0A0A0C) else Color.White,
                    checkedTrackColor = accent,
                    checkedBorderColor = Color.Transparent,
                    uncheckedThumbColor = Color.White.copy(alpha = 0.78f),
                    uncheckedTrackColor = Color.White.copy(alpha = 0.12f),
                    uncheckedBorderColor = Color.Transparent,
                ),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddonManageSheetContent(
    addon: InstalledAddon,
    accent: Color,
    retryConfig: AddonStreamRetryConfig,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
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
                sizeDp = 44,
                onError = { logoFailed = true },
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    addon.manifest.name,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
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
                background = if (addon.enabled) HealthyGreen.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.06f),
                textColor = if (addon.enabled) HealthyGreen else MythosColors.TextMuted,
            )
            if (addon.isPinned) {
                BadgeTag("PINNED", accent.copy(alpha = 0.18f), accent)
            }
            if (addon.manifest.configurable) {
                BadgeTag("CONFIGURABLE", ConfigBlue.copy(alpha = 0.14f), ConfigBlue)
            }
            if (addon.manifest.configurationRequired) {
                BadgeTag("SETUP REQUIRED", P2pAmber.copy(alpha = 0.16f), P2pAmber)
            }
            if (addon.manifest.isP2p) {
                BadgeTag("P2P", P2pAmber.copy(alpha = 0.14f), P2pAmber)
            }
        }

        if (addon.manifest.description.isNotBlank()) {
            Text(
                addon.manifest.description,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                color = MythosColors.TextSecondary,
            )
        }

        if (addon.manifest.isP2p) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(P2pAmber.copy(alpha = 0.09f))
                    .border(0.5.dp, P2pAmber.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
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

        // Action pills
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SheetActionPill(
                icon = Icons.Rounded.PushPin,
                label = if (addon.isPinned) "Unpin" else "Pin",
                tint = if (addon.isPinned) accent else Color.White,
                onClick = onTogglePin,
            )
            if (canMoveUp) {
                SheetActionPill(Icons.Rounded.ArrowUpward, "Move Up", Color.White, onMoveUp)
            }
            if (canMoveDown) {
                SheetActionPill(Icons.Rounded.ArrowDownward, "Move Down", Color.White, onMoveDown)
            }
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
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "CATALOGS (${addon.manifest.catalogs.size})",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp,
                    ),
                    color = Color.White.copy(alpha = 0.45f),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MinimalSurface)
                        .border(0.5.dp, MinimalBorder, RoundedCornerShape(14.dp)),
                ) {
                    addon.manifest.catalogs.forEachIndexed { idx, cat ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    cat.name,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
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
                                BadgeTag(cat.type.uppercase(), Color.White.copy(alpha = 0.06f), MythosColors.TextSecondary)
                                if (cat.supportsSearch()) {
                                    BadgeTag("SEARCH", accent.copy(alpha = 0.14f), accent)
                                }
                                if (cat.requiresExtra()) {
                                    BadgeTag("REQ", P2pAmber.copy(alpha = 0.14f), P2pAmber)
                                }
                            }
                        }
                        if (idx < addon.manifest.catalogs.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                thickness = 0.5.dp,
                                color = MinimalDivider,
                            )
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
    sizeDp: Int = 40,
    onError: () -> Unit,
) {
    val shape = RoundedCornerShape((sizeDp * 0.27f).dp)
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
                .size(sizeDp.dp)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.06f)),
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.07f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = monogram,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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
private fun SheetActionPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.5.dp, MinimalBorder, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium), color = tint)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SheetMetaGroup(title: String, items: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
            ),
            color = Color.White.copy(alpha = 0.45f),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White.copy(alpha = 0.06f))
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
            .background(MinimalSurface)
            .border(
                width = 0.5.dp,
                color = if (config.isEnabled) accent.copy(alpha = 0.40f) else MinimalBorder,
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
                background = if (config.isEnabled) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f),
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
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        ),
        color = if (selected) Color.White else MythosColors.TextSecondary,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f))
            .border(
                width = 0.6.dp,
                color = if (selected) accent.copy(alpha = 0.72f) else MinimalBorder,
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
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
            .size(32.dp)
            .clip(CircleShape)
            .background(if (enabled) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.03f))
            .border(0.5.dp, MinimalBorder, CircleShape)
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
