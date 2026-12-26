package app.mythos.ui.plugins

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.LocalScraperResult
import app.mythos.core.model.PluginRepository
import app.mythos.core.model.PluginTestDiagnostics
import app.mythos.core.model.ScraperInfo
import app.mythos.core.model.ScraperSettingField
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.sources.plugin.PluginManager
import coil3.compose.AsyncImage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PluginsStatus(
    val busy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
)

data class PluginTestState(
    val scraperName: String,
    val running: Boolean = true,
    val results: List<LocalScraperResult> = emptyList(),
    val diagnostics: PluginTestDiagnostics = PluginTestDiagnostics(),
    val error: String? = null,
)

data class PluginSettingsDialogState(
    val scraper: ScraperInfo,
    val loading: Boolean = true,
    val fields: List<ScraperSettingField> = emptyList(),
    val currentValues: Map<String, String> = emptyMap(),
    val error: String? = null,
)

@HiltViewModel
class PluginsViewModel @Inject constructor(
    private val pluginManager: PluginManager,
) : ViewModel() {

    val repositories: StateFlow<List<PluginRepository>> = pluginManager.repositories
    val pluginsEnabled: StateFlow<Boolean> = pluginManager.pluginsEnabled
    val groupStreamsByRepository: StateFlow<Boolean> = pluginManager.groupStreamsByRepository
    val scraperSettings: StateFlow<Map<String, Map<String, String>>> = pluginManager.scraperSettings
    val scrapers: StateFlow<List<ScraperInfo>> = pluginManager.scrapers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _status = MutableStateFlow(PluginsStatus())
    val status: StateFlow<PluginsStatus> = _status.asStateFlow()

    private val _testState = MutableStateFlow<PluginTestState?>(null)
    val testState: StateFlow<PluginTestState?> = _testState.asStateFlow()

    private val _settingsDialog = MutableStateFlow<PluginSettingsDialogState?>(null)
    val settingsDialog: StateFlow<PluginSettingsDialogState?> = _settingsDialog.asStateFlow()

    init {
        viewModelScope.launch { pluginManager.warmUp() }
    }

    fun clearStatus() {
        _status.value = PluginsStatus()
    }

    fun setPluginsEnabled(enabled: Boolean) {
        viewModelScope.launch { pluginManager.setPluginsEnabled(enabled) }
    }

    fun setGroupByRepository(enabled: Boolean) {
        viewModelScope.launch { pluginManager.setGroupStreamsByRepository(enabled) }
    }

    fun addRepository(urlOrCode: String, onSuccess: () -> Unit = {}) {
        if (urlOrCode.isBlank()) {
            _status.value = PluginsStatus(message = "Enter a manifest URL or short code.", isError = true)
            return
        }
        viewModelScope.launch {
            _status.value = PluginsStatus(busy = true, message = "Fetching plugin repository…")
            val res = pluginManager.addRepository(urlOrCode)
            res.onSuccess { repo ->
                _status.value = PluginsStatus(
                    message = "Installed ${repo.name} (${repo.scraperCount} scraper${if (repo.scraperCount == 1) "" else "s"})"
                )
                onSuccess()
            }.onFailure { err ->
                _status.value = PluginsStatus(message = err.message ?: "Failed to add repository", isError = true)
            }
        }
    }

    fun refreshRepository(repo: PluginRepository) {
        viewModelScope.launch {
            _status.value = PluginsStatus(busy = true, message = "Refreshing ${repo.name}…")
            pluginManager.refreshRepository(repo.id).onSuccess {
                _status.value = PluginsStatus(message = "Updated ${repo.name}")
            }.onFailure { err ->
                _status.value = PluginsStatus(message = err.message ?: "Refresh failed", isError = true)
            }
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _status.value = PluginsStatus(busy = true, message = "Refreshing all plugin repositories…")
            val list = repositories.value
            var ok = 0
            list.forEach { repo ->
                if (pluginManager.refreshRepository(repo.id).isSuccess) ok++
            }
            _status.value = PluginsStatus(
                message = "Refreshed $ok / ${list.size} repositor${if (list.size == 1) "y" else "ies"}",
                isError = ok == 0 && list.isNotEmpty(),
            )
        }
    }

    fun removeRepository(repoId: String) {
        viewModelScope.launch {
            pluginManager.removeRepository(repoId)
            _status.value = PluginsStatus(message = "Repository removed")
        }
    }

    fun toggleScraper(scraperId: String, enabled: Boolean) {
        viewModelScope.launch { pluginManager.toggleScraper(scraperId, enabled) }
    }

    fun toggleAllForRepo(repoId: String, enabled: Boolean) {
        viewModelScope.launch { pluginManager.toggleAllScrapersForRepo(repoId, enabled) }
    }

    fun testScraper(scraper: ScraperInfo, tmdbApiKey: String) {
        _testState.value = PluginTestState(scraperName = scraper.name, running = true)
        viewModelScope.launch {
            val res = pluginManager.testScraper(scraper.id, tmdbApiKey)
            res.onSuccess { (results, diag) ->
                _testState.value = PluginTestState(
                    scraperName = scraper.name,
                    running = false,
                    results = results,
                    diagnostics = diag,
                )
            }.onFailure { err ->
                _testState.value = PluginTestState(
                    scraperName = scraper.name,
                    running = false,
                    error = err.message ?: "Test failed",
                )
            }
        }
    }

    fun dismissTest() {
        _testState.value = null
    }

    fun openScraperSettings(scraper: ScraperInfo, tmdbApiKey: String) {
        val existing = scraperSettings.value[scraper.id].orEmpty()
        _settingsDialog.value = PluginSettingsDialogState(
            scraper = scraper,
            loading = true,
            currentValues = existing,
        )
        viewModelScope.launch {
            pluginManager.loadScraperSettingsSchema(scraper.id, tmdbApiKey).onSuccess { fields ->
                _settingsDialog.value = PluginSettingsDialogState(
                    scraper = scraper,
                    loading = false,
                    fields = fields,
                    currentValues = existing,
                )
            }.onFailure { err ->
                _settingsDialog.value = PluginSettingsDialogState(
                    scraper = scraper,
                    loading = false,
                    currentValues = existing,
                    error = err.message ?: "Could not inspect scraper settings",
                )
            }
        }
    }

    fun saveScraperSettings(scraperId: String, values: Map<String, String>) {
        viewModelScope.launch {
            pluginManager.saveScraperSettings(scraperId, values)
            _settingsDialog.value = null
            _status.value = PluginsStatus(message = "Saved scraper settings")
        }
    }

    fun dismissSettingsDialog() {
        _settingsDialog.value = null
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PluginsScreen(
    prefs: MythosAppPreferences,
    onBack: () -> Unit,
    viewModel: PluginsViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    val clipboard = LocalClipboardManager.current
    val repositories by viewModel.repositories.collectAsStateWithLifecycle()
    val scrapers by viewModel.scrapers.collectAsStateWithLifecycle()
    val pluginsEnabled by viewModel.pluginsEnabled.collectAsStateWithLifecycle()
    val groupByRepo by viewModel.groupStreamsByRepository.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val testState by viewModel.testState.collectAsStateWithLifecycle()
    val settingsDialog by viewModel.settingsDialog.collectAsStateWithLifecycle()

    var urlInput by remember { mutableStateOf("") }
    val expandedRepos = remember { mutableStateMapOf<String, Boolean>() }
    var pendingDelete by remember { mutableStateOf<PluginRepository?>(null) }

    val scrapersByRepo = remember(scrapers) { scrapers.groupBy { it.repositoryId } }
    val enabledCount = remember(scrapers, pluginsEnabled) { if (pluginsEnabled) scrapers.count { it.enabled } else 0 }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvasColor)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Same header + segmented switcher as the Addons screen, so Plugins reads as one half of a
        // single Addons tab instead of a separate screen.
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                            text = "JS plugins · $enabledCount/${scrapers.size} active",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                            color = MythosColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (repositories.isNotEmpty()) {
                        IconButton(onClick = { viewModel.refreshAll() }, enabled = !status.busy) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Refresh all",
                                tint = if (status.busy) MythosColors.TextMuted else tokens.accent,
                            )
                        }
                    }
                }
                PluginsModeSwitcher(onOpenAddons = onBack)
            }
        }

        item(key = "global_toggles") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF111216))
                    .border(0.5.dp, Color.White.copy(alpha = 0.075f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable JS Plugins", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                        Text(
                            "Run installed Nuvio JavaScript scrapers alongside Stremio addons.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MythosColors.TextMuted,
                        )
                    }
                    Switch(checked = pluginsEnabled, onCheckedChange = { viewModel.setPluginsEnabled(it) })
                }
                HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.6.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Group Streams by Repository", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = Color.White)
                        Text(
                            "Show repository name instead of individual scraper tabs in Sources.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MythosColors.TextMuted,
                        )
                    }
                    Switch(checked = groupByRepo, onCheckedChange = { viewModel.setGroupByRepository(it) })
                }
            }
        }

        item(key = "add_repo") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF111216))
                    .border(0.5.dp, Color.White.copy(alpha = 0.075f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Add Plugin Repository", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("https://.../manifest.json or short code") },
                    trailingIcon = {
                        IconButton(onClick = {
                            clipboard.getText()?.text?.trim()?.takeIf { it.isNotEmpty() }?.let { urlInput = it }
                        }) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste", tint = tokens.accent)
                        }
                    },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (prefs.tmdbApiKey.isBlank()) "Tip: add a TMDB API key in Settings for IMDb catalog titles."
                        else "Sandboxed QuickJS + Cheerio + CryptoJS runtime ready.",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (prefs.tmdbApiKey.isBlank()) Color(0xFFFFC107) else MythosColors.TextMuted,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    Button(
                        onClick = { viewModel.addRepository(urlInput) { urlInput = "" } },
                        enabled = !status.busy && urlInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.Black),
                    ) {
                        if (status.busy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
                        } else {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Install")
                        }
                    }
                }
                AnimatedVisibility(visible = !status.message.isNullOrBlank()) {
                    val isErr = status.isError
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isErr) Color(0x33FF5252) else Color(0x224CAF50))
                            .clickable { viewModel.clearStatus() }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            if (isErr) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (isErr) Color(0xFFFF6B6B) else Color(0xFF69F0AE),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            status.message.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = MythosColors.TextMuted, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        if (repositories.isEmpty()) {
            item(key = "empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 44.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Rounded.Code,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.28f),
                        modifier = Modifier.size(34.dp),
                    )
                    Text(
                        "No plugin repositories",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                    Text(
                        "Paste any Nuvio JS repository manifest.json URL (or short code) above to add local scrapers.",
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
                            .border(0.5.dp, Color.White.copy(alpha = 0.075f), CircleShape)
                            .clickable { onBack() }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Extension, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
                        Text(
                            "Back to Addons",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = Color.White.copy(alpha = 0.9f),
                        )
                    }
                }
            }
        } else {
            items(repositories, key = { it.id }) { repo ->
                val repoScrapers = scrapersByRepo[repo.id].orEmpty()
                val activeInRepo = repoScrapers.count { it.enabled }
                val expanded = expandedRepos[repo.id] ?: (repositories.size == 1)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF111216))
                        .border(0.5.dp, Color.White.copy(alpha = 0.075f), RoundedCornerShape(16.dp)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedRepos[repo.id] = !expanded }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(tokens.accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Extension, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(0.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                repo.name,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "$activeInRepo/${repoScrapers.size} enabled · ${repo.url}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                color = MythosColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expanded) "Collapse" else "Expand",
                            tint = MythosColors.TextMuted,
                            modifier = Modifier.size(20.dp),
                        )
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.06f))
                                .clickable(enabled = !status.busy) { viewModel.refreshRepository(repo) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Refresh repository",
                                tint = if (status.busy) MythosColors.TextMuted else Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFF6B6B).copy(alpha = 0.12f))
                                .clickable { pendingDelete = repo },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove repository",
                                tint = Color(0xFFFF6B6B),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Switch(
                            checked = repoScrapers.isNotEmpty() && activeInRepo == repoScrapers.size,
                            onCheckedChange = { on -> viewModel.toggleAllForRepo(repo.id, on) },
                        )
                    }

                    AnimatedVisibility(visible = expanded) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            repoScrapers.sortedBy { it.name.lowercase() }.forEach { scraper ->
                                HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    if (!scraper.logo.isNullOrBlank()) {
                                        AsyncImage(
                                            model = scraper.logo,
                                            contentDescription = scraper.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF1A1C22)),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF1A1C22)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                scraper.name.take(1).uppercase(),
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = tokens.accent,
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${scraper.name} v${scraper.version}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (scraper.description.isNotBlank()) {
                                            Text(
                                                scraper.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MythosColors.TextMuted,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(top = 4.dp),
                                        ) {
                                            scraper.supportedTypes.forEach { t ->
                                                PluginTagPill(t.uppercase(), tokens.accent)
                                            }
                                            scraper.contentLanguage.take(3).forEach { l ->
                                                PluginTagPill(l.uppercase(), Color(0xFF90CAF9))
                                            }
                                            scraper.formats?.take(2)?.forEach { f ->
                                                PluginTagPill(f.uppercase(), Color(0xFFA5D6A7))
                                            }
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Switch(
                                            checked = scraper.enabled,
                                            onCheckedChange = { viewModel.toggleScraper(scraper.id, it) },
                                        )
                                        Row {
                                            IconButton(
                                                onClick = { viewModel.openScraperSettings(scraper, prefs.tmdbApiKey) },
                                                modifier = Modifier.size(32.dp),
                                            ) {
                                                Icon(Icons.Rounded.Settings, contentDescription = "Scraper settings", tint = MythosColors.TextMuted, modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(
                                                onClick = { viewModel.testScraper(scraper, prefs.tmdbApiKey) },
                                                modifier = Modifier.size(32.dp),
                                            ) {
                                                Icon(Icons.Rounded.BugReport, contentDescription = "Test scraper", tint = tokens.accent, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { repo ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove ${repo.name}?") },
            text = { Text("All downloaded JS scrapers from this repository will be deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeRepository(repo.id)
                    pendingDelete = null
                }) {
                    Text("Remove", color = Color(0xFFFF6B6B))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }

    testState?.let { ts ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissTest() },
            title = { Text("Test: ${ts.scraperName}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (ts.running) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Running scraper in QuickJS sandbox…")
                        }
                    } else {
                        ts.error?.let { Text("Error: $it", color = Color(0xFFFF6B6B)) }
                        ts.diagnostics.steps.forEach { step ->
                            Text("• $step", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                        }
                        if (ts.results.isNotEmpty()) {
                            HorizontalDivider(color = MythosColors.HairlineSubtle)
                            Text("Sample streams:", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            ts.results.take(5).forEach { r ->
                                Text(
                                    "${r.name ?: r.title} ${r.quality.orEmpty()} (${r.subtitles.size} subs)\n${r.url}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MythosColors.TextMuted,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissTest() }) { Text("Close") }
            },
        )
    }

    settingsDialog?.let { dlg ->
        val draft = remember(dlg.scraper.id, dlg.fields) {
            mutableStateMapOf<String, String>().apply {
                dlg.fields.forEach { f ->
                    put(f.key, dlg.currentValues[f.key] ?: f.defaultValue)
                }
                dlg.currentValues.forEach { (k, v) -> putIfAbsent(k, v) }
            }
        }
        var customKey by remember { mutableStateOf("") }
        var customVal by remember { mutableStateOf("") }
        LaunchedEffect(dlg.scraper.id) {
            customKey = ""
            customVal = ""
        }
        AlertDialog(
            onDismissRequest = { viewModel.dismissSettingsDialog() },
            title = { Text("${dlg.scraper.name} Settings") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (dlg.loading) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Checking onSettings() schema…")
                        }
                    } else {
                        dlg.error?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFC107))
                        }
                        if (dlg.fields.isEmpty()) {
                            Text(
                                "This scraper did not declare an onSettings() form. You can still store custom SCRAPER_SETTINGS key/value pairs below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MythosColors.TextMuted,
                            )
                        } else {
                            dlg.fields.forEach { field ->
                                when (field.type) {
                                    "toggle" -> Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(field.label, style = MaterialTheme.typography.bodyMedium)
                                            if (field.description.isNotBlank()) {
                                                Text(field.description, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                                            }
                                        }
                                        Switch(
                                            checked = draft[field.key].equals("true", ignoreCase = true),
                                            onCheckedChange = { draft[field.key] = it.toString() },
                                        )
                                    }
                                    "select" -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(field.label, style = MaterialTheme.typography.bodyMedium)
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            field.options.forEach { opt ->
                                                val selected = draft[field.key] == opt.value
                                                Text(
                                                    opt.label,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = if (selected) Color.Black else Color.White,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(if (selected) tokens.accent else Color(0x22FFFFFF))
                                                        .clickable { draft[field.key] = opt.value }
                                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                                )
                                            }
                                        }
                                    }
                                    else -> OutlinedTextField(
                                        value = draft[field.key].orEmpty(),
                                        onValueChange = { draft[field.key] = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        label = { Text(field.label) },
                                        placeholder = if (field.placeholder.isNotBlank()) ({ Text(field.placeholder) }) else null,
                                        visualTransformation = if (field.type == "password") PasswordVisualTransformation() else VisualTransformation.None,
                                    )
                                }
                            }
                        }
                        if (dlg.fields.isEmpty() || draft.keys.any { k -> dlg.fields.none { it.key == k } }) {
                            HorizontalDivider(color = MythosColors.HairlineSubtle)
                            draft.entries.filter { (k, _) -> dlg.fields.none { it.key == k } }.forEach { (k, v) ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("$k = $v", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { draft.remove(k) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = customKey,
                                    onValueChange = { customKey = it },
                                    label = { Text("Key") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = customVal,
                                    onValueChange = { customVal = it },
                                    label = { Text("Value") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            TextButton(
                                onClick = {
                                    if (customKey.isNotBlank()) {
                                        draft[customKey.trim()] = customVal.trim()
                                        customKey = ""
                                        customVal = ""
                                    }
                                },
                                enabled = customKey.isNotBlank(),
                            ) {
                                Text("Add key/value")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.saveScraperSettings(dlg.scraper.id, draft.toMap()) },
                    enabled = !dlg.loading,
                ) {
                    Text("Save", color = tokens.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissSettingsDialog() }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun PluginTagPill(text: String, color: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun PluginsModeSwitcher(onOpenAddons: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.055f))
            .border(0.5.dp, Color.White.copy(alpha = 0.075f), CircleShape)
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .clickable { onOpenAddons() }
                .padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.Extension, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                "Addons",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                color = MythosColors.TextMuted,
            )
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
                .padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.Code, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                "Plugins",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
        }
    }
}
