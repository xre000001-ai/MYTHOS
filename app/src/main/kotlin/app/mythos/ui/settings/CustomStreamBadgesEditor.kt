package app.mythos.ui.settings

import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.core.designsystem.components.MythosInputField
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.NuvioExtendedSettings
import app.mythos.core.sources.remote.CustomStreamBadgeRules
import app.mythos.core.sources.remote.StreamBadgeGroup
import app.mythos.core.sources.remote.StreamBadgeRule
import app.mythos.data.BadgePackCache
import app.mythos.data.CachedBadgePackEntry
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full Nuvio-parity Custom Stream Badges Studio:
 * - Up to 3 remote HTTPS JSON badge packs (auto GitHub blob -> raw conversion, sync/remove per pack)
 * - Group exclusivity (`groupId` priority hierarchy: first enabled match wins) & max badges cap
 * - Collapsible group sections with per-badge mute toggles on imported packs
 * - Upgraded inline editor (`tagStyle`, `groupId`, `imageUrl`, exact `#AARRGGBB` hex, border/text colors, reorder, duplicate)
 * - Live chip preview & multi-field tester
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomStreamBadgesEditor(
    ext: NuvioExtendedSettings,
    accent: Color,
    surfaceColor: Color,
    isTablet: Boolean,
    onUpdate: ((NuvioExtendedSettings) -> NuvioExtendedSettings) -> Unit,
    onNotice: (String) -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    val inlineRules = remember(ext.customBadgeRulesJson) {
        CustomStreamBadgeRules.decodeUserRules(ext.customBadgeRulesJson)
    }
    val packUrls = remember(ext.streamBadgeRuleUrl, ext.streamBadgeRuleUrls) {
        CustomStreamBadgeRules.effectivePackUrls(ext.streamBadgeRuleUrl, ext.streamBadgeRuleUrls)
    }
    val disabledRemoteSet = remember(ext.streamBadgeDisabledRemoteIds) {
        ext.streamBadgeDisabledRemoteIds.toSet()
    }

    var cachedPacks by remember { mutableStateOf<List<CachedBadgePackEntry>>(emptyList()) }
    LaunchedEffect(packUrls) {
        cachedPacks = withContext(Dispatchers.Default) {
            packUrls.mapNotNull { BadgePackCache.loadCachedPack(context, it) }
        }
    }

    val remoteGroups = remember(cachedPacks) {
        CustomStreamBadgeRules.mergeGroups(*cachedPacks.map { it.pack.groups }.toTypedArray())
    }
    val remoteRules = remember(cachedPacks) {
        cachedPacks.flatMap { it.pack.rules }
    }
    val activeCombinedRules = remember(inlineRules, remoteRules, disabledRemoteSet) {
        CustomStreamBadgeRules.mergeRules(inlineRules, remoteRules, disabledRemoteSet)
    }

    // Inline editor state
    var editingId by remember { mutableStateOf<String?>(null) }
    var labelDraft by remember { mutableStateOf("") }
    var patternDraft by remember { mutableStateOf("") }
    var isRegexMode by remember { mutableStateOf(false) }
    var caseSensitive by remember { mutableStateOf(false) }
    var selectedColorHex by remember { mutableStateOf(CustomStreamBadgeRules.PRESET_COLORS.first().first) }
    var customColorHex by remember { mutableStateOf("") }
    var borderColorHex by remember { mutableStateOf("") }
    var textColorHex by remember { mutableStateOf("") }
    var selectedTagStyle by remember { mutableStateOf("bordered") }
    var groupIdDraft by remember { mutableStateOf("") }
    var imageUrlDraft by remember { mutableStateOf("") }
    var showAdvancedEditor by remember { mutableStateOf(false) }
    var editorError by remember { mutableStateOf<String?>(null) }

    // Live tester state
    var testSample by remember {
        mutableStateOf("Dune.Part.Two.2024.2160p.UHD.BluRay.REMUX.DV.HDR10+.TrueHD.7.1.Atmos")
    }

    // Pack URL import state
    var newPackUrlDraft by remember { mutableStateOf("") }
    var syncingUrl by remember { mutableStateOf<String?>(null) }
    var packStatusMessage by remember { mutableStateOf<String?>(null) }

    // Collapsible remote group states
    val expandedGroups = remember { mutableStateMapOf<String, Boolean>() }
    var showImportedList by remember { mutableStateOf(false) }

    val regexSyntaxHint = remember(patternDraft, isRegexMode) {
        !isRegexMode && CustomStreamBadgeRules.looksLikeRegex(patternDraft)
    }
    val resolvedFillHex = remember(customColorHex, selectedColorHex) {
        val customClean = CustomStreamBadgeRules.cleanVisibleColor(customColorHex)
        if (customClean.isNotEmpty()) customClean else selectedColorHex
    }
    val accentLum = accent.red * 0.299f + accent.green * 0.587f + accent.blue * 0.114f
    val onAccent = if (accentLum > 0.62f) Color(0xFF0A0B0E) else Color.White

    fun resetDraft() {
        editingId = null
        labelDraft = ""
        patternDraft = ""
        isRegexMode = false
        caseSensitive = false
        selectedColorHex = CustomStreamBadgeRules.PRESET_COLORS.first().first
        customColorHex = ""
        borderColorHex = ""
        textColorHex = ""
        selectedTagStyle = "bordered"
        groupIdDraft = ""
        imageUrlDraft = ""
        editorError = null
    }

    fun mutateInline(transform: (List<StreamBadgeRule>) -> List<StreamBadgeRule>) {
        onUpdate { current ->
            val latest = CustomStreamBadgeRules.decodeUserRules(current.customBadgeRulesJson)
            val next = transform(latest)
            current.copy(customBadgeRulesJson = CustomStreamBadgeRules.encodeUserRules(next))
        }
    }

    fun updatePackUrls(nextUrls: List<String>) {
        val clean = nextUrls.map { CustomStreamBadgeRules.normalizePackUrl(it) }
            .filter { CustomStreamBadgeRules.isSafeRuleUrl(it) }
            .distinctBy { it.lowercase() }
            .take(CustomStreamBadgeRules.MAX_PACK_URLS)
        onUpdate {
            it.copy(
                streamBadgeRuleUrl = clean.firstOrNull().orEmpty(),
                streamBadgeRuleUrls = clean,
            )
        }
    }

    fun syncPack(rawUrl: String, addIfMissing: Boolean) {
        val normalized = CustomStreamBadgeRules.normalizePackUrl(rawUrl)
        if (!CustomStreamBadgeRules.isSafeRuleUrl(normalized)) {
            packStatusMessage = "Enter a valid https:// JSON URL."
            return
        }
        if (addIfMissing && normalized.lowercase() !in packUrls.map { it.lowercase() } && packUrls.size >= CustomStreamBadgeRules.MAX_PACK_URLS) {
            packStatusMessage = "Up to ${CustomStreamBadgeRules.MAX_PACK_URLS} badge packs supported. Remove one first."
            return
        }
        scope.launch {
            syncingUrl = normalized
            packStatusMessage = if (normalized != rawUrl.trim()) "Converted GitHub link to raw URL, syncing..." else null
            val res = CustomStreamBadgeRules.fetchRulesWithDiagnostics(normalized)
            syncingUrl = null
            val raw = res.rawJson
            if (res.errorMessage == null && !raw.isNullOrBlank()) {
                val finalUrl = res.resolvedUrl ?: normalized
                val updatedList = if (addIfMissing && finalUrl.lowercase() !in packUrls.map { it.lowercase() }) {
                    (packUrls + finalUrl).take(CustomStreamBadgeRules.MAX_PACK_URLS)
                } else packUrls
                val updatedEntries = withContext(Dispatchers.Default) {
                    BadgePackCache.savePack(context, finalUrl, raw)
                    updatedList.mapNotNull { BadgePackCache.loadCachedPack(context, it) }
                }
                if (addIfMissing) {
                    updatePackUrls(updatedList)
                    newPackUrlDraft = ""
                }
                cachedPacks = updatedEntries
                packStatusMessage = "Loaded ${res.rules.size} badges across ${res.groups.size.coerceAtLeast(1)} group(s)."
                onNotice("Synced ${res.rules.size} badges")
            } else {
                packStatusMessage = res.errorMessage ?: "Failed to load badge pack."
            }
        }
    }

    // 1. BEHAVIOR & PRIORITY CONTROLS
    NuvioSettingsSection(
        title = "Badge Engine",
        isTablet = isTablet,
        badge = "${activeCombinedRules.size} active",
    ) {
        NuvioSettingsCard(surfaceColor = surfaceColor) {
            NuvioSwitchRow(
                title = "One badge per group",
                description = "When on, only the first matching badge in each groupId displays. Leave off to match Nuvio's default (show all matches).",
                checked = ext.streamBadgeExclusiveGroups,
                accent = accent,
                isTablet = isTablet,
                onCheckedChange = { checked -> onUpdate { it.copy(streamBadgeExclusiveGroups = checked) } },
            )
            NuvioGroupDivider(isTablet = isTablet)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            "Max badges per stream",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = Color.White,
                        )
                        Text(
                            "Prevents crowded stream cards on dense releases.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MythosColors.TextMuted,
                        )
                    }
                    NuvioValuePill(text = "${ext.streamBadgeMaxPerStream}", accent = accent)
                }
                NuvioSegmentedTrack(
                    options = listOf(4, 6, 8, 12, 16, 24),
                    selected = ext.streamBadgeMaxPerStream.coerceIn(1, 24),
                    labelOf = { "$it" },
                    accent = accent,
                    onSelect = { cap -> onUpdate { it.copy(streamBadgeMaxPerStream = cap) } },
                )
            }
        }
    }

    // 2. REMOTE NUVIO BADGE PACKS (UP TO 3)
    NuvioSettingsSection(
        title = "Badge Packs (${packUrls.size}/${CustomStreamBadgeRules.MAX_PACK_URLS})",
        isTablet = isTablet,
        badge = if (remoteRules.isNotEmpty()) "${remoteRules.size} rules" else "HTTPS JSON",
    ) {
        NuvioSettingsCard(surfaceColor = surfaceColor) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (isTablet) 20.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Import Nuvio, Xperience, or Fusion JSON badge packs (up to 3). GitHub blob links are converted to raw URLs automatically.",
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                    color = MythosColors.TextMuted,
                )
                if (packUrls.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        packUrls.forEachIndexed { idx, url ->
                            val cached = cachedPacks.firstOrNull { it.url.equals(url, ignoreCase = true) }
                            val isSyncing = syncingUrl.equals(url, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.045f))
                                    .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(accent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = accent,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = url.substringAfter("://"),
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val meta = if (cached != null) {
                                        "${cached.pack.rules.size} badges · ${cached.pack.groups.size} groups"
                                    } else {
                                        "Not synced yet"
                                    }
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        color = MythosColors.TextMuted,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.07f))
                                        .clickable(enabled = !isSyncing) { syncPack(url, addIfMissing = false) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(
                                            color = accent,
                                            strokeWidth = 1.8.dp,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh pack", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFEF4444).copy(alpha = 0.14f))
                                        .clickable {
                                            BadgePackCache.removePack(context, url)
                                            val remaining = packUrls.filterNot { it.equals(url, ignoreCase = true) }
                                            updatePackUrls(remaining)
                                            cachedPacks = remaining.mapNotNull { BadgePackCache.loadCachedPack(context, it) }
                                            onNotice("Removed badge pack")
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove pack", tint = Color(0xFFFF8A8A), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
                if (packUrls.size < CustomStreamBadgeRules.MAX_PACK_URLS) {
                    MythosInputField(
                        value = newPackUrlDraft,
                        onValueChange = {
                            newPackUrlDraft = it
                            packStatusMessage = null
                        },
                        placeholder = "https://raw.githubusercontent.com/.../badges.json",
                        leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(18.dp)) },
                    )
                    val isAdding = syncingUrl != null && CustomStreamBadgeRules.normalizePackUrl(newPackUrlDraft).equals(syncingUrl, ignoreCase = true)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                syncPack(newPackUrlDraft, addIfMissing = true)
                            },
                            enabled = !isAdding && newPackUrlDraft.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = onAccent),
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            if (isAdding) {
                                CircularProgressIndicator(color = onAccent, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Importing...")
                            } else {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add & Sync Pack", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (newPackUrlDraft.isNotBlank()) {
                            TextButton(onClick = { newPackUrlDraft = ""; packStatusMessage = null }) {
                                Text("Clear", color = MythosColors.TextMuted)
                            }
                        }
                    }
                }
                val statusMsg = packStatusMessage
                if (!statusMsg.isNullOrBlank()) {
                    Text(
                        text = statusMsg,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (statusMsg.startsWith("Loaded")) Color(0xFF4ADE80) else Color(0xFFF5C518),
                    )
                }
            }
        }
    }

    // 3. CREATE / EDIT CUSTOM BADGE STUDIO
    NuvioSettingsSection(
        title = if (editingId == null) "Create Custom Badge" else "Edit Custom Badge",
        isTablet = isTablet,
        badge = if (inlineRules.isEmpty()) "Zero auto badges" else "${inlineRules.size} saved",
    ) {
        NuvioSettingsCard(surfaceColor = surfaceColor) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize()
                    .padding(if (isTablet) 20.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Live chip preview strip
                val previewRule = StreamBadgeRule(
                    id = "preview",
                    label = labelDraft.trim().ifBlank { "REMUX" },
                    regex = patternDraft.trim().ifBlank { "remux" },
                    colorHex = resolvedFillHex,
                    borderColorHex = CustomStreamBadgeRules.cleanVisibleColor(borderColorHex),
                    textColorHex = CustomStreamBadgeRules.cleanVisibleColor(textColorHex),
                    tagStyle = selectedTagStyle,
                    groupId = groupIdDraft.trim(),
                    imageUrl = imageUrlDraft.trim().takeIf { CustomStreamBadgeRules.isSafeImageUrl(it) }.orEmpty(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black.copy(alpha = 0.34f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "LIVE PREVIEW",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp,
                        ),
                        color = MythosColors.TextMuted,
                    )
                    EditorBadgeChipPreview(rule = previewRule, fallbackAccent = accent)
                }

                MythosInputField(
                    value = labelDraft,
                    onValueChange = {
                        labelDraft = it.take(40)
                        editorError = null
                    },
                    placeholder = "Badge label (e.g. REMUX, 4K DV, Atmos)",
                )
                MythosInputField(
                    value = patternDraft,
                    onValueChange = {
                        patternDraft = it
                        editorError = null
                    },
                    placeholder = if (isRegexMode) "Regex (e.g. (?i)\\b(2160p|4k)\\b)" else "Keyword (e.g. remux, HDR10+)",
                )
                if (regexSyntaxHint) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF5C518).copy(alpha = 0.12f))
                            .border(0.6.dp, Color(0xFFF5C518).copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .clickable { isRegexMode = true }
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Looks like regex syntax. Switch to Regex mode?",
                            style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFFDE68A)),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "Switch",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = Color(0xFFF5C518)),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        NuvioSegmentedTrack(
                            options = listOf(false, true),
                            selected = isRegexMode,
                            labelOf = { if (it) "Regex" else "Keyword" },
                            accent = accent,
                            onSelect = {
                                isRegexMode = it
                                editorError = null
                            },
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (caseSensitive) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f))
                            .border(0.75.dp, if (caseSensitive) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.10f), CircleShape)
                            .clickable { caseSensitive = !caseSensitive }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            "Aa",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (caseSensitive) Color.White else MythosColors.TextMuted,
                        )
                    }
                }

                // Tag style selector (Nuvio parity)
                Text(
                    "STYLE",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp),
                    color = MythosColors.TextMuted,
                )
                NuvioSegmentedTrack(
                    options = CustomStreamBadgeRules.TAG_STYLES.map { it.first },
                    selected = selectedTagStyle,
                    labelOf = { key -> CustomStreamBadgeRules.TAG_STYLES.firstOrNull { it.first == key }?.second ?: key },
                    accent = accent,
                    onSelect = { selectedTagStyle = it },
                )

                // Color swatches
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CustomStreamBadgeRules.PRESET_COLORS.forEach { (hex, _) ->
                        val sw = parseHexColor(hex, accent)
                        val isSel = customColorHex.isBlank() && selectedColorHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(sw)
                                .border(
                                    width = if (isSel) 2.dp else 0.75.dp,
                                    color = if (isSel) Color.White else Color.White.copy(alpha = 0.22f),
                                    shape = CircleShape,
                                )
                                .clickable {
                                    customColorHex = ""
                                    selectedColorHex = hex
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSel) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                // Advanced Nuvio options toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showAdvancedEditor = !showAdvancedEditor }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Advanced Nuvio options (Group, Image URL, Hex Alpha)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = accent,
                    )
                    Icon(
                        if (showAdvancedEditor) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                }

                AnimatedVisibility(
                    visible = showAdvancedEditor,
                    enter = expandVertically(),
                    exit = shrinkVertically(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MythosInputField(
                            value = groupIdDraft,
                            onValueChange = { groupIdDraft = it.take(48) },
                            placeholder = "groupId (e.g. resolution, hdr, audio, source)",
                        )
                        if (remoteGroups.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                remoteGroups.take(8).forEach { grp ->
                                    val picked = groupIdDraft.equals(grp.id, ignoreCase = true)
                                    Text(
                                        grp.name,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = if (picked) Color(0xFF0A0B0E) else MythosColors.TextSecondary,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (picked) Color.White else Color.White.copy(alpha = 0.06f))
                                            .clickable { groupIdDraft = grp.id }
                                            .padding(horizontal = 9.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                        MythosInputField(
                            value = imageUrlDraft,
                            onValueChange = { imageUrlDraft = it },
                            placeholder = "Optional badge Image URL (https://... .webp/.png/.svg)",
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(modifier = Modifier.weight(1f)) {
                                MythosInputField(
                                    value = customColorHex,
                                    onValueChange = { customColorHex = it.take(9) },
                                    placeholder = "Fill #AARRGGBB",
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                MythosInputField(
                                    value = borderColorHex,
                                    onValueChange = { borderColorHex = it.take(9) },
                                    placeholder = "Border #HEX",
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                MythosInputField(
                                    value = textColorHex,
                                    onValueChange = { textColorHex = it.take(9) },
                                    placeholder = "Text #HEX",
                                )
                            }
                        }
                    }
                }

                if (!editorError.isNullOrBlank()) {
                    Text(editorError.orEmpty(), style = MaterialTheme.typography.labelSmall, color = Color(0xFFFF8A8A))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            val cleanLabel = labelDraft.trim()
                            val cleanPattern = patternDraft.trim()
                            val cleanImage = imageUrlDraft.trim()
                            when {
                                cleanLabel.isEmpty() -> editorError = "Enter a badge label."
                                cleanPattern.isEmpty() -> editorError = "Enter a keyword or regex pattern."
                                !CustomStreamBadgeRules.isValidPattern(cleanPattern, isRegexMode, caseSensitive) ->
                                    editorError = if (isRegexMode) "Invalid or unsafe regex pattern." else "Pattern is too long."
                                cleanImage.isNotEmpty() && !CustomStreamBadgeRules.isSafeImageUrl(cleanImage) ->
                                    editorError = "Image URL must start with https://"
                                else -> {
                                    val newRule = StreamBadgeRule(
                                        id = editingId ?: "u_${System.currentTimeMillis()}",
                                        label = cleanLabel,
                                        regex = cleanPattern,
                                        colorHex = resolvedFillHex,
                                        isRegex = isRegexMode,
                                        enabled = true,
                                        imageUrl = cleanImage,
                                        borderColorHex = CustomStreamBadgeRules.cleanVisibleColor(borderColorHex),
                                        textColorHex = CustomStreamBadgeRules.cleanVisibleColor(textColorHex),
                                        groupId = groupIdDraft.trim(),
                                        tagStyle = selectedTagStyle,
                                        caseSensitive = caseSensitive,
                                    )
                                    val nextList = if (editingId == null) {
                                        listOf(newRule) + inlineRules
                                    } else {
                                        inlineRules.map { if (it.id == editingId) newRule else it }
                                    }
                                    if (CustomStreamBadgeRules.encodeUserRules(nextList).isBlank()) {
                                        editorError = "Could not save rule — verify label and pattern."
                                    } else {
                                        val wasEdit = editingId != null
                                        mutateInline { current ->
                                            if (editingId == null) listOf(newRule) + current
                                            else current.map { if (it.id == editingId) newRule else it }
                                        }
                                        focusManager.clearFocus()
                                        resetDraft()
                                        onNotice(if (wasEdit) "Updated '${newRule.label}'" else "Added '${newRule.label}'")
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = onAccent),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Icon(if (editingId == null) Icons.Rounded.Add else Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (editingId == null) "Add Badge" else "Save Changes", fontWeight = FontWeight.SemiBold)
                    }
                    if (editingId != null || labelDraft.isNotBlank() || patternDraft.isNotBlank()) {
                        TextButton(onClick = { resetDraft() }) {
                            Text("Cancel", color = MythosColors.TextMuted)
                        }
                    }
                }
            }
        }
    }

    // 4. MY CUSTOM RULES (WITH PRIORITY REORDER & DUPLICATE)
    if (inlineRules.isNotEmpty()) {
        NuvioSettingsSection(
            title = "My Badges (${inlineRules.size})",
            isTablet = isTablet,
            badge = "Priority order",
        ) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                inlineRules.forEachIndexed { idx, rule ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (isTablet) 18.dp else 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                EditorBadgeChipPreview(rule = rule, fallbackAccent = accent)
                                if (rule.groupId.isNotBlank()) {
                                    Text(
                                        rule.groupId,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MythosColors.TextMuted,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.06f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(
                                "${if (rule.isRegex) "regex" else "keyword"}${if (rule.caseSensitive) " · Aa" else ""}: ${rule.regex}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                color = MythosColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        // Priority reorder
                        Icon(
                            Icons.Rounded.ArrowUpward,
                            contentDescription = "Move up",
                            tint = if (idx > 0) Color.White.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.18f),
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .clickable(enabled = idx > 0) {
                                    mutateInline { list ->
                                        val m = list.toMutableList()
                                        if (idx in 1..m.lastIndex) {
                                            val item = m.removeAt(idx)
                                            m.add(idx - 1, item)
                                        }
                                        m
                                    }
                                }
                                .padding(5.dp),
                        )
                        Icon(
                            Icons.Rounded.ArrowDownward,
                            contentDescription = "Move down",
                            tint = if (idx < inlineRules.lastIndex) Color.White.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.18f),
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .clickable(enabled = idx < inlineRules.lastIndex) {
                                    mutateInline { list ->
                                        val m = list.toMutableList()
                                        if (idx in 0 until m.lastIndex) {
                                            val item = m.removeAt(idx)
                                            m.add(idx + 1, item)
                                        }
                                        m
                                    }
                                }
                                .padding(5.dp),
                        )
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = "Edit",
                            tint = Color.White.copy(alpha = 0.80f),
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .clickable {
                                    editingId = rule.id
                                    labelDraft = rule.label
                                    patternDraft = rule.regex
                                    isRegexMode = rule.isRegex
                                    caseSensitive = rule.caseSensitive
                                    selectedTagStyle = rule.tagStyle.ifBlank { "bordered" }
                                    groupIdDraft = rule.groupId
                                    imageUrlDraft = rule.imageUrl
                                    borderColorHex = rule.borderColorHex
                                    textColorHex = rule.textColorHex
                                    val isPreset = CustomStreamBadgeRules.PRESET_COLORS.any { it.first.equals(rule.colorHex, ignoreCase = true) }
                                    if (isPreset || rule.colorHex.isBlank()) {
                                        customColorHex = ""
                                        selectedColorHex = rule.colorHex.ifBlank { CustomStreamBadgeRules.PRESET_COLORS.first().first }
                                    } else {
                                        customColorHex = rule.colorHex
                                    }
                                    showAdvancedEditor = rule.groupId.isNotBlank() || rule.imageUrl.isNotBlank() || rule.borderColorHex.isNotBlank() || rule.textColorHex.isNotBlank() || !isPreset
                                    editorError = null
                                }
                                .padding(5.dp),
                        )
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { on ->
                                mutateInline { list -> list.map { if (it.id == rule.id) it.copy(enabled = on) else it } }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = onAccent,
                                checkedTrackColor = accent,
                                checkedBorderColor = accent,
                                uncheckedThumbColor = Color.White.copy(alpha = 0.78f),
                                uncheckedTrackColor = MythosColors.Mist,
                                uncheckedBorderColor = MythosColors.HairlineSubtle,
                            ),
                        )
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete",
                            tint = Color(0xFFFF8A8A),
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .clickable {
                                    mutateInline { list -> list.filterNot { it.id == rule.id } }
                                    if (editingId == rule.id) resetDraft()
                                }
                                .padding(5.dp),
                        )
                    }
                    if (idx < inlineRules.lastIndex) NuvioGroupDivider(isTablet = isTablet)
                }
            }
        }
    }

    // 5. IMPORTED PACK GROUPS & PER-BADGE TOGGLES (COLLAPSIBLE!)
    if (remoteRules.isNotEmpty()) {
        NuvioSettingsSection(
            title = "Imported Pack Badges",
            isTablet = isTablet,
            badge = "${remoteRules.count { it.enabled && it.id !in disabledRemoteSet }}/${remoteRules.size} on",
        ) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showImportedList = !showImportedList }
                        .padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Browse & mute pack badges",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = Color.White,
                        )
                        Text(
                            "${remoteGroups.size.coerceAtLeast(1)} group(s) across ${cachedPacks.size} pack(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MythosColors.TextMuted,
                        )
                    }
                    Icon(
                        if (showImportedList) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MythosColors.TextMuted,
                    )
                }
                if (showImportedList) {
                    NuvioGroupDivider(isTablet = isTablet)
                    val groupById = remember(remoteGroups) { remoteGroups.associateBy { it.id.lowercase() } }
                    val grouped = remember(remoteRules) {
                        remoteRules.groupBy { it.groupId.trim().lowercase().ifEmpty { "_ungrouped" } }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (isTablet) 18.dp else 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        grouped.entries.forEach { (gKey, rulesInGroup) ->
                            val groupMeta = groupById[gKey]
                            val groupTitle = groupMeta?.name ?: if (gKey == "_ungrouped") "General" else gKey
                            val isExpanded = expandedGroups.getOrPut(gKey) { groupMeta?.isExpanded ?: false }
                            val groupColor = parseHexColor(groupMeta?.colorHex.orEmpty(), accent)
                            val activeInGroup = rulesInGroup.count { it.enabled && it.id !in disabledRemoteSet }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.035f))
                                    .border(0.6.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(14.dp)),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { expandedGroups[gKey] = !isExpanded }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(groupColor),
                                    )
                                    Text(
                                        groupTitle,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        "$activeInGroup/${rulesInGroup.size}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MythosColors.TextMuted,
                                    )
                                    Icon(
                                        if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                        tint = MythosColors.TextMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                if (isExpanded) {
                                    HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.06f))
                                    rulesInGroup.forEachIndexed { rIdx, rule ->
                                        val isMuted = !rule.enabled || rule.id in disabledRemoteSet
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            EditorBadgeChipPreview(rule = rule, fallbackAccent = accent)
                                            Spacer(Modifier.weight(1f))
                                            Switch(
                                                checked = !isMuted,
                                                onCheckedChange = { enable ->
                                                    onUpdate { cur ->
                                                        val nextDisabled = cur.streamBadgeDisabledRemoteIds.toMutableSet()
                                                        if (enable) nextDisabled.remove(rule.id) else nextDisabled.add(rule.id)
                                                        cur.copy(streamBadgeDisabledRemoteIds = nextDisabled.toList())
                                                    }
                                                },
                                                colors = SwitchDefaults.colors(
                                                    checkedThumbColor = onAccent,
                                                    checkedTrackColor = accent,
                                                    checkedBorderColor = accent,
                                                    uncheckedThumbColor = Color.White.copy(alpha = 0.72f),
                                                    uncheckedTrackColor = MythosColors.Mist,
                                                    uncheckedBorderColor = MythosColors.HairlineSubtle,
                                                ),
                                            )
                                        }
                                        if (rIdx < rulesInGroup.lastIndex) {
                                            HorizontalDivider(thickness = 0.4.dp, color = Color.White.copy(alpha = 0.04f))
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

    // 6. LIVE MULTI-FIELD TESTER
    NuvioSettingsSection(title = "Test Stream Title", isTablet = isTablet) {
        NuvioSettingsCard(surfaceColor = surfaceColor) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (isTablet) 20.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MythosInputField(
                    value = testSample,
                    onValueChange = { testSample = it },
                    placeholder = "Paste a stream title / filename to test matching...",
                    leadingIcon = { Icon(Icons.Rounded.Science, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(18.dp)) },
                )
                val draftTestRule = remember(labelDraft, patternDraft, isRegexMode, caseSensitive, resolvedFillHex, selectedTagStyle, groupIdDraft, imageUrlDraft, borderColorHex, textColorHex) {
                    val pat = patternDraft.trim()
                    if (pat.isNotEmpty() && CustomStreamBadgeRules.isValidPattern(pat, isRegexMode, caseSensitive)) {
                        StreamBadgeRule(
                            id = "_draft_test",
                            label = labelDraft.trim().ifBlank { "PREVIEW" },
                            regex = pat,
                            colorHex = resolvedFillHex,
                            isRegex = isRegexMode,
                            enabled = true,
                            imageUrl = imageUrlDraft.trim().takeIf { CustomStreamBadgeRules.isSafeImageUrl(it) }.orEmpty(),
                            borderColorHex = CustomStreamBadgeRules.cleanVisibleColor(borderColorHex),
                            textColorHex = CustomStreamBadgeRules.cleanVisibleColor(textColorHex),
                            groupId = groupIdDraft.trim(),
                            tagStyle = selectedTagStyle,
                            caseSensitive = caseSensitive,
                        )
                    } else null
                }
                val testPool = remember(activeCombinedRules, draftTestRule) {
                    if (draftTestRule != null) listOf(draftTestRule) + activeCombinedRules else activeCombinedRules
                }
                val matched = remember(testSample, testPool, ext.streamBadgeExclusiveGroups, ext.streamBadgeMaxPerStream) {
                    CustomStreamBadgeRules.matchRulesFields(
                        fields = testSample.split('\n'),
                        rules = testPool,
                        maxMatches = ext.streamBadgeMaxPerStream.coerceIn(1, 24),
                        exclusiveGroups = ext.streamBadgeExclusiveGroups,
                    )
                }
                if (matched.isEmpty()) {
                    Text(
                        "No badges matched this sample.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextMuted,
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        matched.forEach { rule ->
                            EditorBadgeChipPreview(rule = rule, fallbackAccent = accent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorBadgeChipPreview(
    rule: StreamBadgeRule,
    fallbackAccent: Color,
) {
    val shape = RoundedCornerShape(6.dp)
    val style = CustomStreamBadgeRules.normalizeTagStyle(rule.tagStyle)
    val fillParsed = CustomStreamBadgeRules.parseArgb(rule.colorHex)
    val borderParsed = CustomStreamBadgeRules.parseArgb(rule.borderColorHex)
    val textParsed = CustomStreamBadgeRules.parseArgb(rule.textColorHex)
    val wantsFill = style == "filled" || style == "filled and bordered"
    val backgroundColor = fillParsed?.takeIf { wantsFill }?.let { Color(it.first) }
    val outlineColor = borderParsed?.let { Color(it.first) }

    if (rule.imageUrl.isNotBlank()) {
        val context = LocalContext.current
        var imgFailed by remember(rule.imageUrl) { mutableStateOf(false) }
        if (!imgFailed) {
            val req = remember(context, rule.imageUrl) {
                ImageRequest.Builder(context)
                    .data(rule.imageUrl)
                    .size(276, 48)
                    .precision(Precision.INEXACT)
                    .build()
            }
            Box(
                modifier = Modifier
                    .height(20.dp)
                    .then(if (backgroundColor != null) Modifier.background(backgroundColor, shape) else Modifier)
                    .then(if (outlineColor != null) Modifier.border(0.5.dp, outlineColor, shape) else Modifier)
                    .padding(horizontal = 3.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = req,
                    contentDescription = rule.label,
                    contentScale = ContentScale.Fit,
                    onError = { imgFailed = true },
                    modifier = Modifier
                        .height(16.dp)
                        .widthIn(min = 34.dp, max = 92.dp)
                        .clip(shape),
                )
            }
            return
        }
    }
    val minimal = style == "none"
    val defaultDark = Color(0xFF0A0C0C)
    val bg = when {
        minimal -> Color.Transparent
        backgroundColor != null -> backgroundColor
        fillParsed != null && style.isEmpty() -> Color(fillParsed.first)
        else -> if (fillParsed == null && style.isNotEmpty() && style != "bordered") fallbackAccent.copy(alpha = 0.22f) else defaultDark
    }
    val border = when {
        minimal -> Color.Transparent
        outlineColor != null -> outlineColor
        else -> bg
    }
    val lum = bg.red * 0.299f + bg.green * 0.587f + bg.blue * 0.114f
    val fg = textParsed?.let { Color(it.first) }
        ?: if (!minimal && fillParsed != null && bg != defaultDark && !fillParsed.second && lum > 0.62f) Color(0xFF0A0B0E) else Color.White

    Box(
        modifier = Modifier
            .height(20.dp)
            .clip(shape)
            .background(bg, shape)
            .then(if (!minimal && border != Color.Transparent) Modifier.border(0.5.dp, border, shape) else Modifier)
            .padding(horizontal = if (minimal) 2.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = rule.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium, lineHeight = 12.sp),
            color = fg,
            maxLines = 1,
        )
    }
}

private fun parseHexColor(colorHex: String, fallback: Color): Color {
    val clean = CustomStreamBadgeRules.cleanVisibleColor(colorHex)
    if (clean.isEmpty()) return fallback
    return runCatching { Color(AndroidColor.parseColor(clean)) }.getOrDefault(fallback)
}
