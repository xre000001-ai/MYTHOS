package app.mythos.ui.settings

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.NuvioExtendedSettings
import app.mythos.core.sources.remote.CustomStreamBadgeRules
import app.mythos.core.sources.remote.StreamBadgeRule
import kotlinx.coroutines.launch
import java.util.UUID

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
    val scope = rememberCoroutineScope()
    val cachePrefs = remember(context) {
        context.getSharedPreferences("mythos_badge_rules", Context.MODE_PRIVATE)
    }

    val inlineRules = remember(ext.customBadgeRulesJson) {
        CustomStreamBadgeRules.decodeUserRules(ext.customBadgeRulesJson)
    }
    var remoteRules by remember(ext.streamBadgeRuleUrl) {
        val url = ext.streamBadgeRuleUrl.trim()
        val cached = if (url.isNotBlank() && cachePrefs.getString("url", null) == url) {
            CustomStreamBadgeRules.parseRules(cachePrefs.getString("json", "").orEmpty())
        } else emptyList()
        mutableStateOf(cached)
    }

    var labelDraft by remember { mutableStateOf("") }
    var patternDraft by remember { mutableStateOf("") }
    var isRegexMode by remember { mutableStateOf(false) }
    var selectedColorHex by remember { mutableStateOf(CustomStreamBadgeRules.PRESET_COLORS.first().first) }
    var editingRuleId by remember { mutableStateOf<String?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }

    var urlDraft by remember(ext.streamBadgeRuleUrl) { mutableStateOf(ext.streamBadgeRuleUrl) }
    var isFetching by remember { mutableStateOf(false) }
    var urlStatus by remember { mutableStateOf<String?>(null) }
    var urlIsError by remember { mutableStateOf(false) }

    var testSample by remember { mutableStateOf("") }

    val allActiveRules = remember(inlineRules, remoteRules) {
        CustomStreamBadgeRules.mergeRules(inlineRules, remoteRules)
    }

    val looksLikeRegexInKeywordMode = remember(patternDraft, isRegexMode) {
        !isRegexMode && CustomStreamBadgeRules.looksLikeRegex(patternDraft)
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = accent,
        unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedContainerColor = Color.White.copy(alpha = 0.04f),
        unfocusedContainerColor = Color.White.copy(alpha = 0.03f),
        cursorColor = accent,
    )

    val horiz = if (isTablet) 20.dp else 16.dp

    /** Computes the mutation atomically against the latest stored JSON so rapid taps never overwrite each other. */
    fun mutateInline(transform: (List<StreamBadgeRule>) -> List<StreamBadgeRule>) {
        onUpdate { current ->
            val latest = CustomStreamBadgeRules.decodeUserRules(current.customBadgeRulesJson)
            val next = transform(latest)
            val encoded = CustomStreamBadgeRules.encodeUserRules(next)
            current.copy(customBadgeRulesJson = encoded)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Add Custom Badge Card
        NuvioSettingsCard(surfaceColor = surfaceColor) {
            Column(
                modifier = Modifier.padding(horizontal = horiz, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Add Custom Stream Badge", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                        Text(
                            "MYTHOS adds zero automatic badges. Only rules you create or import appear on streams.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MythosColors.TextMuted,
                        )
                    }
                    val previewColor = parseSettingsBadgeColor(selectedColorHex, accent)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(previewColor.copy(alpha = 0.22f))
                            .border(0.8.dp, previewColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = labelDraft.trim().ifBlank { "PREVIEW" }.take(18),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }

                OutlinedTextField(
                    value = labelDraft,
                    onValueChange = { labelDraft = it.take(24); formError = null },
                    label = { Text("Badge Label") },
                    placeholder = { Text("e.g. REMUX, HINDI, 4K, DUAL") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = patternDraft,
                    onValueChange = { patternDraft = it.take(300); formError = null },
                    label = { Text(if (isRegexMode) "Regex Pattern" else "Match Keyword") },
                    placeholder = { Text(if (isRegexMode) "e.g. 2160p|\\b4k\\b" else "e.g. remux") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (looksLikeRegexInKeywordMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFF59E0B).copy(alpha = 0.12f))
                            .border(0.6.dp, Color(0xFFF59E0B).copy(alpha = 0.40f), RoundedCornerShape(8.dp))
                            .clickable { isRegexMode = true; formError = null }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = "Regex syntax detected. Tap to switch to Regex mode.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFCD34D),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "Use Regex",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    listOf(false to "Keyword", true to "Regex").forEach { (regexFlag, modeLabel) ->
                        val selected = isRegexMode == regexFlag
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (selected) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f))
                                .border(0.8.dp, if (selected) accent else Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                                .clickable { isRegexMode = regexFlag; formError = null }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = modeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) Color.White else MythosColors.TextSecondary,
                            )
                        }
                    }

                    CustomStreamBadgeRules.PRESET_COLORS.forEach { (hex, _) ->
                        val c = parseSettingsBadgeColor(hex, accent)
                        val selected = selectedColorHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(if (selected) 2.dp else 0.75.dp, if (selected) Color.White else Color.White.copy(alpha = 0.25f), CircleShape)
                                .clickable { selectedColorHex = hex },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                if (formError != null) {
                    Text(formError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Color(0xFFFF6B6B))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val cleanLabel = labelDraft.trim()
                            val cleanPattern = patternDraft.trim()
                            val editId = editingRuleId
                            when {
                                cleanLabel.isEmpty() -> formError = "Enter a badge label."
                                cleanPattern.isEmpty() -> formError = "Enter a keyword or regex pattern."
                                !CustomStreamBadgeRules.isValidPattern(cleanPattern, isRegexMode) ->
                                    formError = "Invalid regex syntax. Switch to Keyword or fix pattern."
                                inlineRules.any { it.id != editId && it.label.equals(cleanLabel, ignoreCase = true) } ->
                                    formError = "A rule named \"$cleanLabel\" already exists."
                                else -> {
                                    val rule = StreamBadgeRule(
                                        id = editId ?: UUID.randomUUID().toString().take(8),
                                        label = cleanLabel,
                                        regex = cleanPattern,
                                        colorHex = selectedColorHex,
                                        isRegex = isRegexMode,
                                        enabled = if (editId != null) inlineRules.firstOrNull { it.id == editId }?.enabled ?: true else true,
                                    )
                                    val encodedCheck = CustomStreamBadgeRules.encodeUserRules(
                                        if (editId != null) inlineRules.map { if (it.id == editId) rule else it }
                                        else inlineRules + rule,
                                    )
                                    if (encodedCheck.isBlank()) {
                                        formError = "Could not save badge rule. Check your label and pattern."
                                    } else {
                                        mutateInline { latest ->
                                            val withoutConflict = latest.filterNot {
                                                it.id == rule.id || it.label.equals(rule.label, ignoreCase = true)
                                            }
                                            if (editId != null) {
                                                val idx = latest.indexOfFirst { it.id == editId }
                                                if (idx >= 0) {
                                                    latest.toMutableList().apply { set(idx, rule) }
                                                        .distinctBy { it.label.lowercase() }
                                                } else withoutConflict + rule
                                            } else {
                                                withoutConflict + rule
                                            }
                                        }
                                        labelDraft = ""
                                        patternDraft = ""
                                        editingRuleId = null
                                        formError = null
                                        onNotice(if (editId != null) "Updated badge \"$cleanLabel\"." else "Added custom badge \"$cleanLabel\".")
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(if (editingRuleId != null) Icons.Rounded.Check else Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (editingRuleId != null) "Save Changes" else "Add Badge Rule", fontWeight = FontWeight.SemiBold)
                    }
                    if (editingRuleId != null) {
                        OutlinedButton(
                            onClick = {
                                editingRuleId = null
                                labelDraft = ""
                                patternDraft = ""
                                formError = null
                            },
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("Cancel", color = MythosColors.TextSecondary)
                        }
                    }
                }
            }
        }

        // 2. Active Rules List + Live Tester (tester stays visible even with 0 saved rules so drafts can be previewed!)
        NuvioSettingsCard(surfaceColor = surfaceColor) {
            Column(modifier = Modifier.padding(horizontal = horiz, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (allActiveRules.isEmpty()) "Live Rule Tester" else "Your Rules (${allActiveRules.size} active)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                    if (inlineRules.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                mutateInline { emptyList() }
                                if (editingRuleId != null) {
                                    editingRuleId = null
                                    labelDraft = ""
                                    patternDraft = ""
                                }
                                onNotice("Cleared inline badge rules.")
                            },
                        ) { Text("Clear all", color = Color(0xFFFF6B6B), style = MaterialTheme.typography.labelSmall) }
                    }
                }

                if (inlineRules.isEmpty() && remoteRules.isEmpty()) {
                    Text(
                        "No rules saved yet. Add a rule above or paste a stream title below to preview your draft.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MythosColors.TextMuted,
                    )
                }

                inlineRules.forEachIndexed { idx, rule ->
                    val c = parseSettingsBadgeColor(rule.colorHex, accent)
                    val isEditingThis = editingRuleId == rule.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isEditingThis) accent.copy(alpha = 0.12f) else Color.Transparent)
                            .clickable {
                                editingRuleId = rule.id
                                labelDraft = rule.label
                                patternDraft = rule.regex
                                isRegexMode = rule.isRegex
                                selectedColorHex = rule.colorHex.ifBlank { CustomStreamBadgeRules.PRESET_COLORS.first().first }
                                formError = null
                            }
                            .padding(vertical = 8.dp, horizontal = if (isEditingThis) 6.dp else 0.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(c.copy(alpha = if (rule.enabled) 0.24f else 0.08f))
                                .border(0.75.dp, c.copy(alpha = if (rule.enabled) 0.65f else 0.25f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = rule.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                                color = if (rule.enabled) Color.White else MythosColors.TextMuted,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rule.regex,
                                style = MaterialTheme.typography.bodySmall,
                                color = MythosColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = (if (rule.isRegex) "Regex" else "Keyword") + " · tap to edit",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MythosColors.TextMuted,
                            )
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { checked ->
                                mutateInline { latest ->
                                    latest.map { if (it.id == rule.id) it.copy(enabled = checked) else it }
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = accent,
                            ),
                        )
                        IconButton(
                            onClick = {
                                mutateInline { latest -> latest.filterNot { it.id == rule.id } }
                                if (editingRuleId == rule.id) {
                                    editingRuleId = null
                                    labelDraft = ""
                                    patternDraft = ""
                                }
                                onNotice("Removed \"${rule.label}\".")
                            },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFFF6B6B), modifier = Modifier.size(18.dp))
                        }
                    }
                    if (idx < inlineRules.lastIndex || remoteRules.isNotEmpty()) {
                        HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                    }
                }

                if (remoteRules.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Imported from URL (${remoteRules.size} rules)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MythosColors.TextMuted,
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        remoteRules.take(24).forEach { r ->
                            SettingsBadgePreviewChip(rule = r, accent = accent)
                        }
                        if (remoteRules.size > 24) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    "+${remoteRules.size - 24} more",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MythosColors.TextSecondary,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = testSample,
                    onValueChange = { testSample = it },
                    label = { Text("Test a stream title") },
                    placeholder = { Text("Paste single or multi-line stream description...") },
                    singleLine = false,
                    minLines = 1,
                    maxLines = 3,
                    colors = fieldColors,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (testSample.isNotBlank()) {
                    val draftRule = remember(labelDraft, patternDraft, isRegexMode, selectedColorHex) {
                        val pat = patternDraft.trim()
                        if (pat.isNotEmpty() && CustomStreamBadgeRules.isValidPattern(pat, isRegexMode)) {
                            StreamBadgeRule(
                                id = "__draft__",
                                label = labelDraft.trim().ifBlank { "DRAFT" }.take(24),
                                regex = pat,
                                colorHex = selectedColorHex,
                                isRegex = isRegexMode,
                                enabled = true,
                            )
                        } else null
                    }
                    val testPool = remember(allActiveRules, draftRule) {
                        if (draftRule != null) listOf(draftRule) + allActiveRules else allActiveRules
                    }
                    val matches = remember(testSample, testPool) {
                        CustomStreamBadgeRules.matchRules(testSample, testPool)
                    }
                    Spacer(Modifier.height(8.dp))
                    if (matches.isEmpty()) {
                        Text("No badge rules matched this title.", style = MaterialTheme.typography.bodySmall, color = MythosColors.TextMuted)
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            matches.forEach { m ->
                                SettingsBadgePreviewChip(rule = m, accent = accent)
                            }
                        }
                    }
                }
            }
        }

        // 3. Remote HTTPS JSON Import
        NuvioSettingsCard(surfaceColor = surfaceColor) {
            Column(
                modifier = Modifier.padding(horizontal = horiz, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Import Rules from HTTPS JSON URL", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                Text(
                    "Supports Xperience / Fusion badge packs (filters + imageURL) and standard {\"rules\":[...]} JSON.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MythosColors.TextMuted,
                )
                OutlinedTextField(
                    value = urlDraft,
                    onValueChange = { urlDraft = it; urlStatus = null; urlIsError = false },
                    placeholder = { Text("https://example.com/stream-badges.json") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (urlStatus != null) {
                    Text(
                        text = urlStatus.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (urlIsError) Color(0xFFFF6B6B) else Color(0xFF4ADE80),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !isFetching,
                        onClick = {
                            val clean = urlDraft.trim()
                            if (clean.isEmpty()) {
                                urlStatus = "Enter an HTTPS JSON URL first."
                                urlIsError = true
                                return@Button
                            }
                            if (!CustomStreamBadgeRules.isSafeRuleUrl(clean)) {
                                urlStatus = "URL must start with https://"
                                urlIsError = true
                                return@Button
                            }
                            isFetching = true
                            urlStatus = "Fetching rules..."
                            urlIsError = false
                            scope.launch {
                                val res = CustomStreamBadgeRules.fetchRulesWithDiagnostics(clean)
                                isFetching = false
                                if (res.errorMessage != null) {
                                    urlStatus = res.errorMessage
                                    urlIsError = true
                                } else {
                                    remoteRules = res.rules
                                    onUpdate { it.copy(streamBadgeRuleUrl = clean) }
                                    cachePrefs.edit()
                                        .putString("url", clean)
                                        .putString("json", res.rawJson.orEmpty())
                                        .putLong("ts", System.currentTimeMillis())
                                        .apply()
                                    urlStatus = "Loaded ${res.rules.size} rules successfully."
                                    urlIsError = false
                                    onNotice("Imported ${res.rules.size} badge rules.")
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (isFetching) "Fetching..." else "Fetch & Save")
                    }
                    if (urlDraft.isNotBlank() || ext.streamBadgeRuleUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                urlDraft = ""
                                remoteRules = emptyList()
                                urlStatus = "URL cleared."
                                urlIsError = false
                                onUpdate { it.copy(streamBadgeRuleUrl = "") }
                                cachePrefs.edit().remove("url").remove("json").remove("ts").apply()
                                onNotice("Remote badge URL cleared.")
                            },
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("Clear", color = MythosColors.TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsBadgePreviewChip(
    rule: StreamBadgeRule,
    accent: Color,
) {
    if (rule.imageUrl.isNotBlank()) {
        val context = LocalContext.current
        var failed by remember(rule.imageUrl) { mutableStateOf(false) }
        if (!failed) {
            val req = remember(context, rule.imageUrl) {
                ImageRequest.Builder(context)
                    .data(rule.imageUrl)
                    .size(360, 96)
                    .precision(Precision.INEXACT)
                    .build()
            }
            AsyncImage(
                model = req,
                contentDescription = rule.label,
                contentScale = ContentScale.Fit,
                onError = { failed = true },
                modifier = Modifier
                    .height(22.dp)
                    .widthIn(min = 24.dp, max = 112.dp),
            )
            return
        }
    }
    val c = parseSettingsBadgeColor(rule.colorHex, accent)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(c.copy(alpha = 0.22f))
            .border(0.75.dp, c.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = rule.label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.sp),
            color = Color.White,
        )
    }
}

private fun parseSettingsBadgeColor(hex: String, fallback: Color): Color {
    val clean = hex.trim()
    if (clean.isEmpty()) return fallback
    return runCatching {
        Color(AndroidColor.parseColor(if (clean.startsWith("#")) clean else "#$clean"))
    }.getOrDefault(fallback)
}
