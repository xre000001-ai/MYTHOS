package app.mythos.ui.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.components.MythosInputField
import app.mythos.core.designsystem.theme.LocalMythosStrings
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.CatalogRef
import app.mythos.core.model.CollectionTileShape
import app.mythos.core.model.CollectionTmdbSourceType
import app.mythos.core.model.CollectionViewMode
import app.mythos.core.model.MythosCollectionAddonSource
import app.mythos.core.model.MythosCollectionFolder
import app.mythos.core.model.MythosCollectionSpec
import app.mythos.core.model.MythosCollectionTmdbSource
import app.mythos.core.model.NuvioCollectionCodec
import app.mythos.core.model.NuvioExtendedSettings
import app.mythos.core.model.TmdbCollectionFilters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private fun accentOnColor(accent: Color): Color {
    val luma = 0.299f * accent.red + 0.587f * accent.green + 0.114f * accent.blue
    return if (luma > 0.6f) Color(0xFF0A0A0B) else Color.White
}

@Composable
internal fun NuvioCollectionsContent(
    ext: NuvioExtendedSettings,
    orderedCatalogs: List<CatalogRef>,
    accent: Color,
    surfaceColor: Color,
    isTablet: Boolean,
    onUpdate: ((NuvioExtendedSettings) -> NuvioExtendedSettings) -> Unit,
    onNotice: (String) -> Unit,
    onOpenFolder: (collectionId: String, folderId: String) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val collections = ext.collections
    val totalFolders = remember(collections) { collections.sumOf { it.folders.size } }

    var editingCollection by remember { mutableStateOf<MythosCollectionSpec?>(null) }
    var deletingCollection by remember { mutableStateOf<MythosCollectionSpec?>(null) }
    var editingFolderTarget by remember { mutableStateOf<Pair<String, MythosCollectionFolder?>?>(null) }
    var showPasteJsonDialog by remember { mutableStateOf(false) }
    val strings = LocalMythosStrings.current

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = runCatching {
                    val encoded = NuvioCollectionCodec.exportToNuvioJson(collections, pretty = true)
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(encoded.toByteArray(Charsets.UTF_8))
                        } ?: error("Cannot open output stream")
                    }
                }
                onNotice(if (res.isSuccess) "Exported ${collections.size} collection(s) in Nuvio JSON format." else "Export failed: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val res = runCatching {
                    val raw = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            input.bufferedReader(Charsets.UTF_8).readText()
                        } ?: error("Cannot read selected file")
                    }
                    NuvioCollectionCodec.parseWithStats(raw).getOrThrow()
                }
                res.onSuccess { stats ->
                    onUpdate { it.copy(collections = stats.collections) }
                    val traktNote = if (stats.skippedTraktCount > 0) " (${stats.skippedTraktCount} Trakt source(s) skipped)" else ""
                    onNotice("Imported ${stats.collections.size} collection(s), ${stats.folderCount} folder(s)$traktNote.")
                }.onFailure { err ->
                    onNotice("Invalid collections JSON: ${err.message ?: "parse error"}")
                }
            }
        }
    }

    if (showPasteJsonDialog) {
        var jsonDraft by remember { mutableStateOf("") }
        var appendMode by remember { mutableStateOf(false) }
        val preview = remember(jsonDraft) {
            if (jsonDraft.isBlank()) null else NuvioCollectionCodec.parseWithStats(jsonDraft)
        }
        val matchedSummary = remember(preview, orderedCatalogs) {
            preview?.getOrNull()?.let { stats ->
                val allAddonSources = stats.collections.flatMap { c -> c.folders.flatMap { it.resolvedAddonSources() } }
                val matched = allAddonSources.count { NuvioCollectionCodec.matchCatalogRef(it, orderedCatalogs) != null }
                val missingAddons = allAddonSources
                    .filter { NuvioCollectionCodec.matchCatalogRef(it, orderedCatalogs) == null && it.addonId.isNotBlank() }
                    .map { it.addonId }
                    .distinct()
                Triple(matched, allAddonSources.size, missingAddons)
            }
        }
        AlertDialog(
            onDismissRequest = { showPasteJsonDialog = false },
            containerColor = MythosColors.Abyss,
            title = { Text(strings.pasteJson) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Paste Nuvio or MYTHOS collections JSON (array, single object, or {\"collections\":[...]}).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextMuted,
                    )
                    OutlinedTextField(
                        value = jsonDraft,
                        onValueChange = { jsonDraft = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 240.dp),
                        maxLines = 12,
                        placeholder = { Text("[{\"title\":\"Streaming\",\"pinToTop\":true,\"viewMode\":\"ROWS\",\"folders\":[...]}]") },
                        textStyle = MaterialTheme.typography.bodySmall.copy(color = Color.White),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = MythosColors.HairlineSubtle,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                        ),
                    )
                    preview?.fold(
                        onSuccess = { stats ->
                            val traktInfo = if (stats.skippedTraktCount > 0) " · ${stats.skippedTraktCount} Trakt skipped" else ""
                            Text(
                                "Valid: ${stats.collections.size} collection(s), ${stats.folderCount} folder(s), ${stats.sourceCount} source(s)$traktInfo",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF4ADE80),
                            )
                            matchedSummary?.let { (matched, total, missingAddons) ->
                                if (total > 0) {
                                    Text(
                                        if (matched == total) {
                                            "Linked $matched/$total addon source(s) to installed addons."
                                        } else {
                                            "Matched $matched/$total addon source(s). Missing addon(s): ${missingAddons.take(2).joinToString(", ").ifBlank { "check installed addons" }}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (matched == total) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                                    )
                                }
                            }
                        },
                        onFailure = { err ->
                            Text(
                                err.message ?: "Invalid JSON",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFF6B6B),
                            )
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                val clip = clipboard.getText()?.text.orEmpty()
                                if (clip.isNotBlank()) jsonDraft = clip
                            }) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Paste", color = accent)
                            }
                            if (jsonDraft.isNotEmpty()) {
                                TextButton(onClick = { jsonDraft = "" }) {
                                    Text("Clear", color = MythosColors.TextMuted)
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (appendMode) "Append" else "Replace", style = MaterialTheme.typography.labelMedium, color = MythosColors.TextSecondary)
                            Spacer(Modifier.size(6.dp))
                            Switch(
                                checked = appendMode,
                                onCheckedChange = { appendMode = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = accentOnColor(accent),
                                    checkedTrackColor = accent,
                                ),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = preview?.isSuccess == true,
                    onClick = {
                        val stats = preview?.getOrNull() ?: return@Button
                        val imported = stats.collections
                        onUpdate { prev ->
                            if (appendMode) {
                                val existingIds = prev.collections.map { it.id }.toSet()
                                val deduped = imported.map { col ->
                                    if (col.id in existingIds) col.copy(id = UUID.randomUUID().toString()) else col
                                }
                                prev.copy(collections = prev.collections + deduped)
                            } else {
                                prev.copy(collections = imported)
                            }
                        }
                        val traktNote = if (stats.skippedTraktCount > 0) " (${stats.skippedTraktCount} Trakt skipped)" else ""
                        onNotice("Imported ${imported.size} collection(s), ${stats.folderCount} folder(s)$traktNote.")
                        showPasteJsonDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = accentOnColor(accent)),
                ) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { showPasteJsonDialog = false }) { Text("Cancel") } },
        )
    }

    editingCollection?.let { draft ->
        CollectionEditorDialog(
            initial = draft,
            accent = accent,
            onDismiss = { editingCollection = null },
            onSave = { updated ->
                onUpdate { prev ->
                    val exists = prev.collections.any { it.id == updated.id }
                    val nextList = if (exists) {
                        prev.collections.map { if (it.id == updated.id) updated else it }
                    } else {
                        prev.collections + updated
                    }
                    prev.copy(collections = nextList)
                }
                editingCollection = null
                onNotice("Collection \"${updated.name}\" saved.")
            },
        )
    }

    deletingCollection?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingCollection = null },
            containerColor = MythosColors.Abyss,
            title = { Text("Delete Collection?") },
            text = { Text("Remove \"${target.name}\" and its ${target.folders.size} folder(s)?") },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdate { prev -> prev.copy(collections = prev.collections.filterNot { it.id == target.id }) }
                        deletingCollection = null
                        onNotice("Deleted \"${target.name}\".")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF6B6B), contentColor = Color.White),
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deletingCollection = null }) { Text("Cancel") } },
        )
    }

    editingFolderTarget?.let { (collectionId, existingFolder) ->
        FolderEditorDialog(
            initial = existingFolder,
            availableCatalogs = orderedCatalogs,
            accent = accent,
            onDismiss = { editingFolderTarget = null },
            onSave = { updatedFolder ->
                onUpdate { prev ->
                    prev.copy(
                        collections = prev.collections.map { col ->
                            if (col.id != collectionId) col
                            else {
                                val exists = col.folders.any { it.id == updatedFolder.id }
                                val nextFolders = if (exists) {
                                    col.folders.map { if (it.id == updatedFolder.id) updatedFolder else it }
                                } else {
                                    col.folders + updatedFolder
                                }
                                col.copy(folders = nextFolders)
                            }
                        },
                    )
                }
                editingFolderTarget = null
                onNotice("Folder \"${updatedFolder.name}\" saved.")
            },
            onDelete = if (existingFolder != null) {
                {
                    onUpdate { prev ->
                        prev.copy(
                            collections = prev.collections.map { col ->
                                if (col.id != collectionId) col
                                else col.copy(folders = col.folders.filterNot { it.id == existingFolder.id })
                            },
                        )
                    }
                    editingFolderTarget = null
                    onNotice("Folder \"${existingFolder.name}\" deleted.")
                }
            } else null,
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(if (isTablet) 22.dp else 18.dp)) {
        NuvioSettingsSection(title = "Overview", isTablet = isTablet) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                NuvioNavigationRow(
                    title = "Create Collection",
                    description = "${collections.size} collection(s), $totalFolders folder(s) saved locally.",
                    icon = Icons.Rounded.Add,
                    accent = accent,
                    isTablet = isTablet,
                    onClick = {
                        editingCollection = MythosCollectionSpec(
                            id = UUID.randomUUID().toString(),
                            name = "",
                        )
                    },
                )
                NuvioGroupDivider(isTablet = isTablet)
                NuvioNavigationRow(
                    title = "Add Nuvio Starter Pack",
                    description = "Adds \"Streaming & Studios\" with all 11 official Nuvio TMDB presets (Netflix, HBO, Disney+, Marvel, Pixar, etc.).",
                    icon = Icons.Rounded.AutoAwesome,
                    accent = accent,
                    isTablet = isTablet,
                    onClick = {
                        val starter = NuvioCollectionCodec.buildStarterPresetCollection()
                        onUpdate { prev ->
                            val existing = prev.collections.any { it.id == starter.id }
                            val next = if (existing) prev.collections else listOf(starter) + prev.collections
                            prev.copy(collections = next)
                        }
                        onNotice("Added \"Streaming & Studios\" (requires a TMDB API key in Integrations to browse).")
                    },
                )
            }
        }

        NuvioSettingsSection(title = "Your Collections", isTablet = isTablet) {
            if (collections.isEmpty()) {
                NuvioSettingsCard(surfaceColor = surfaceColor) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.CollectionsBookmark, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(22.dp))
                        Column {
                            Text("No collections yet", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text("Create one, tap \"Add Nuvio Starter Pack\", or paste Nuvio JSON below.", style = MaterialTheme.typography.bodySmall, color = MythosColors.TextMuted)
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    collections.forEachIndexed { idx, col ->
                        NuvioSettingsCard(surfaceColor = surfaceColor) {
                            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        val prefix = if (col.coverEmoji.isNotBlank()) "${col.coverEmoji} " else ""
                                        Text(
                                            text = "$prefix${col.name.ifBlank { "Untitled Collection" }}",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${col.folders.size} folder(s) · ${col.viewMode.label}${if (col.pinAboveCatalogs) " · Pinned Top" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MythosColors.TextMuted,
                                        )
                                    }
                                    IconButton(
                                        enabled = idx > 0,
                                        onClick = {
                                            onUpdate { prev ->
                                                val list = prev.collections.toMutableList()
                                                if (idx in 1 until list.size) {
                                                    val tmp = list[idx - 1]; list[idx - 1] = list[idx]; list[idx] = tmp
                                                }
                                                prev.copy(collections = list)
                                            }
                                        },
                                    ) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", tint = if (idx > 0) MythosColors.TextSecondary else MythosColors.TextMuted.copy(alpha = 0.35f), modifier = Modifier.size(18.dp)) }
                                    IconButton(
                                        enabled = idx < collections.lastIndex,
                                        onClick = {
                                            onUpdate { prev ->
                                                val list = prev.collections.toMutableList()
                                                if (idx in 0 until list.lastIndex) {
                                                    val tmp = list[idx + 1]; list[idx + 1] = list[idx]; list[idx] = tmp
                                                }
                                                prev.copy(collections = list)
                                            }
                                        },
                                    ) { Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", tint = if (idx < collections.lastIndex) MythosColors.TextSecondary else MythosColors.TextMuted.copy(alpha = 0.35f), modifier = Modifier.size(18.dp)) }
                                    IconButton(onClick = { editingCollection = col }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit collection", tint = accent, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { deletingCollection = col }) {
                                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Delete collection", tint = Color(0xFFFF6B6B), modifier = Modifier.size(18.dp))
                                    }
                                }
                                HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                                if (col.folders.isEmpty()) {
                                    Text("No folders yet. Add one to attach addon catalogs or TMDB sources.", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                                } else {
                                    col.folders.forEach { folder ->
                                        val addonSrcs = folder.resolvedAddonSources()
                                        val matchedCount = addonSrcs.count { NuvioCollectionCodec.matchCatalogRef(it, orderedCatalogs) != null }
                                        val sourceCount = addonSrcs.size + folder.tmdbSources.size
                                        val linkHint = when {
                                            sourceCount == 0 -> "Empty"
                                            addonSrcs.isEmpty() -> "$sourceCount TMDB"
                                            matchedCount == addonSrcs.size -> "$sourceCount source(s) · Linked"
                                            else -> "$matchedCount/${addonSrcs.size} addon linked"
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MythosColors.Mist.copy(alpha = 0.55f))
                                                .clickable { editingFolderTarget = col.id to folder }
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                val fp = if (folder.coverEmoji.isNotBlank()) "${folder.coverEmoji} " else ""
                                                val mediaBadge = when {
                                                    folder.heroVideoUrl.isNotBlank() || NuvioCollectionCodec.isVideoArtworkUrl(folder.focusGifUrl) -> " · VID"
                                                    folder.focusGifEnabled && folder.focusGifUrl.isNotBlank() -> " · GIF"
                                                    folder.coverImageUrl.isNotBlank() -> " · IMG"
                                                    else -> ""
                                                }
                                                Text("$fp${folder.name}", style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "$linkHint · ${folder.tileShape.label}$mediaBadge",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (addonSrcs.isNotEmpty() && matchedCount < addonSrcs.size) Color(0xFFFBBF24) else MythosColors.TextMuted,
                                                )
                                            }
                                            IconButton(
                                                onClick = { onOpenFolder(col.id, folder.id) },
                                                modifier = Modifier.size(32.dp),
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Open folder", tint = accent, modifier = Modifier.size(18.dp))
                                            }
                                            Icon(Icons.Rounded.Edit, contentDescription = "Edit folder", tint = MythosColors.TextMuted, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                                TextButton(onClick = { editingFolderTarget = col.id to null }) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Add Folder", color = accent)
                                }
                            }
                        }
                    }
                }
            }
        }

        NuvioSettingsSection(title = "Import & Export (Nuvio Format)", isTablet = isTablet) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                NuvioNavigationRow(
                    title = strings.pasteJson,
                    description = "Paste Nuvio or MYTHOS JSON with live validation before importing.",
                    icon = Icons.Rounded.ContentPaste,
                    accent = accent,
                    isTablet = isTablet,
                    onClick = { showPasteJsonDialog = true },
                )
                NuvioGroupDivider(isTablet = isTablet)
                NuvioNavigationRow(
                    title = "Copy Nuvio JSON",
                    description = if (collections.isEmpty()) "No collections to copy." else "Copy ${collections.size} collection(s) in exact Nuvio format.",
                    icon = Icons.Rounded.ContentCopy,
                    accent = accent,
                    isTablet = isTablet,
                    enabled = collections.isNotEmpty(),
                    onClick = {
                        val json = runCatching { NuvioCollectionCodec.exportToNuvioJson(collections, pretty = true) }.getOrNull()
                        if (json.isNullOrBlank()) onNotice("Failed to encode collections JSON.")
                        else {
                            clipboard.setText(AnnotatedString(json))
                            onNotice("Nuvio collections JSON copied to clipboard.")
                        }
                    },
                )
                NuvioGroupDivider(isTablet = isTablet)
                NuvioNavigationRow(
                    title = "Export Collections (JSON)",
                    description = "Save collections in exact NuvioMobile-Enhanced schema.",
                    icon = Icons.Rounded.Upload,
                    accent = accent,
                    isTablet = isTablet,
                    enabled = collections.isNotEmpty(),
                    onClick = { exportLauncher.launch("nuvio-collections.json") },
                )
                NuvioGroupDivider(isTablet = isTablet)
                NuvioNavigationRow(
                    title = "Import Collections (File)",
                    description = "Pick a Nuvio or MYTHOS JSON file from storage.",
                    icon = Icons.Rounded.Download,
                    accent = accent,
                    isTablet = isTablet,
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                )
            }
        }
    }
}

@Composable
private fun CollectionEditorDialog(
    initial: MythosCollectionSpec,
    accent: Color,
    onDismiss: () -> Unit,
    onSave: (MythosCollectionSpec) -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial.name) }
    var viewMode by remember(initial) { mutableStateOf(initial.viewMode) }
    var tileShape by remember(initial) { mutableStateOf(initial.tileShape) }
    var applyShapeToAllFolders by remember(initial) { mutableStateOf(false) }
    var showAllTab by remember(initial) { mutableStateOf(initial.showAllTab) }
    var pinToTop by remember(initial) { mutableStateOf(initial.pinAboveCatalogs) }
    var hideTitle by remember(initial) { mutableStateOf(initial.hideTitle) }
    var focusGlowEnabled by remember(initial) { mutableStateOf(initial.focusGlowEnabled) }
    var coverEmoji by remember(initial) { mutableStateOf(initial.coverEmoji) }
    var coverImageUrl by remember(initial) { mutableStateOf(initial.coverImageUrl) }
    var coverGifUrl by remember(initial) { mutableStateOf(initial.coverGifUrl) }
    var showGifWhenConfigured by remember(initial) { mutableStateOf(initial.showGifWhenConfigured) }
    var backdropUrl by remember(initial) { mutableStateOf(initial.backdropImageUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MythosColors.Abyss,
        title = { Text(if (initial.name.isBlank()) "New Collection" else "Edit Collection") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MythosInputField(name, { name = it }, "Collection title")
                NuvioChipGroup("View Mode", CollectionViewMode.entries, viewMode, { it.label }, accent, showDivider = false) { viewMode = it }
                NuvioChipGroup("Default Tile Shape", CollectionTileShape.entries, tileShape, { it.label }, accent, showDivider = false) {
                    tileShape = it
                    if (initial.folders.isNotEmpty()) {
                        applyShapeToAllFolders = true
                    }
                }
                if (initial.folders.isNotEmpty()) {
                    DialogSwitch("Apply \"${tileShape.label}\" Shape to All ${initial.folders.size} Folders", applyShapeToAllFolders, accent) {
                        applyShapeToAllFolders = it
                    }
                }
                DialogSwitch("Pin to Top (above Home catalogs)", pinToTop, accent) { pinToTop = it }
                DialogSwitch("Show \"All\" Tab in Folder View", showAllTab, accent) { showAllTab = it }
                DialogSwitch("Hide Title on Row", hideTitle, accent) { hideTitle = it }
                DialogSwitch("Focus Glow Halo", focusGlowEnabled, accent) { focusGlowEnabled = it }
                DialogSwitch("Play Collection GIF When Configured", showGifWhenConfigured, accent) { showGifWhenConfigured = it }
                MythosInputField(coverEmoji, { coverEmoji = it }, "Emoji (optional)")
                MythosInputField(coverImageUrl, { coverImageUrl = it }, "Fallback cover image URL (optional)")
                MythosInputField(coverGifUrl, { coverGifUrl = it }, "Collection GIF / WebP URL (optional)")
                MythosInputField(backdropUrl, { backdropUrl = it }, "Backdrop image URL (optional)")
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val nextFolders = if (applyShapeToAllFolders) {
                        initial.folders.map { it.copy(tileShape = tileShape) }
                    } else {
                        initial.folders
                    }
                    onSave(
                        initial.copy(
                            name = name.trim(),
                            viewMode = viewMode,
                            tileShape = tileShape,
                            showAllTab = showAllTab,
                            pinAboveCatalogs = pinToTop,
                            hideTitle = hideTitle,
                            focusGlowEnabled = focusGlowEnabled,
                            coverEmoji = coverEmoji.trim(),
                            coverImageUrl = coverImageUrl.trim(),
                            coverGifUrl = coverGifUrl.trim(),
                            showGifWhenConfigured = showGifWhenConfigured,
                            backdropImageUrl = backdropUrl.trim(),
                            folders = nextFolders,
                        ),
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = accentOnColor(accent)),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun FolderEditorDialog(
    initial: MythosCollectionFolder?,
    availableCatalogs: List<CatalogRef>,
    accent: Color,
    onDismiss: () -> Unit,
    onSave: (MythosCollectionFolder) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val folderId = remember(initial) { initial?.id ?: UUID.randomUUID().toString() }
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var tileShape by remember(initial) { mutableStateOf(initial?.tileShape ?: CollectionTileShape.POSTER) }
    var hideTitle by remember(initial) { mutableStateOf(initial?.hideTitle ?: false) }
    var coverEmoji by remember(initial) { mutableStateOf(initial?.coverEmoji.orEmpty()) }
    var coverImageUrl by remember(initial) { mutableStateOf(initial?.coverImageUrl.orEmpty()) }
    var focusGifUrl by remember(initial) { mutableStateOf(initial?.focusGifUrl.orEmpty()) }
    var focusGifEnabled by remember(initial) { mutableStateOf(initial?.focusGifEnabled ?: true) }
    var heroBackdropUrl by remember(initial) { mutableStateOf(initial?.heroBackdropUrl.orEmpty()) }
    var heroVideoUrl by remember(initial) { mutableStateOf(initial?.heroVideoUrl.orEmpty()) }
    var titleLogoUrl by remember(initial) { mutableStateOf(initial?.titleLogoUrl.orEmpty()) }

    var addonSources by remember(initial) { mutableStateOf(initial?.resolvedAddonSources().orEmpty()) }
    var tmdbSources by remember(initial) { mutableStateOf(initial?.tmdbSources.orEmpty()) }
    var newSourceType by remember { mutableStateOf(CollectionTmdbSourceType.PUBLIC_LIST) }
    var newSourceValue by remember { mutableStateOf("") }
    var newSourceTitle by remember { mutableStateOf("") }
    var newSourceMediaType by remember { mutableStateOf("movie") }
    var newSourceSort by remember { mutableStateOf("popularity.desc") }

    val presets = remember { NuvioCollectionCodec.tmdbPresets() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MythosColors.Abyss,
        title = { Text(if (initial == null) "New Folder" else "Edit Folder") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MythosInputField(name, { name = it }, "Folder title")
                NuvioChipGroup("Tile Shape", CollectionTileShape.entries, tileShape, { it.label }, accent, showDivider = false) { tileShape = it }
                DialogSwitch("Hide Title", hideTitle, accent) { hideTitle = it }
                DialogSwitch("Play Animated GIF / WebP on Home Card", focusGifEnabled, accent) { focusGifEnabled = it }
                MythosInputField(coverEmoji, { coverEmoji = it }, "Cover emoji (optional)")
                MythosInputField(focusGifUrl, { focusGifUrl = it }, "Animated GIF / WebP URL (plays on Home card)")
                MythosInputField(coverImageUrl, { coverImageUrl = it }, "Cover / Top Hero Image URL (shown on top when opened)")
                MythosInputField(heroBackdropUrl, { heroBackdropUrl = it }, "Custom Hero Backdrop Override (optional, replaces Cover when opened)")
                MythosInputField(titleLogoUrl, { titleLogoUrl = it }, "Title logo URL (optional)")
                MythosInputField(heroVideoUrl, { heroVideoUrl = it }, "Hero looping video MP4/WebM URL (optional)")
                HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)

                Text("Addon Catalog Sources (${addonSources.size})", style = MaterialTheme.typography.titleSmall, color = Color.White)
                if (availableCatalogs.isEmpty()) {
                    Text("No addon catalogs loaded yet.", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                } else {
                    availableCatalogs.take(40).forEach { cat ->
                        val effectiveAddonId = cat.manifestId.ifBlank { cat.addonId }
                        val existing = addonSources.firstOrNull {
                            (it.addonId.equals(effectiveAddonId, true) || it.addonId.equals(cat.addonId, true)) &&
                                it.catalogId.equals(cat.catalogId, true) &&
                                it.type.equals(cat.type, true)
                        }
                        val checked = existing != null
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        addonSources = if (checked) {
                                            addonSources.filterNot { it == existing }
                                        } else {
                                            addonSources + MythosCollectionAddonSource(
                                                addonId = effectiveAddonId,
                                                type = cat.type,
                                                catalogId = cat.catalogId,
                                                genre = cat.defaultGenre,
                                            )
                                        }
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { want ->
                                        addonSources = if (!want) {
                                            addonSources.filterNot { it == existing }
                                        } else if (!checked) {
                                            addonSources + MythosCollectionAddonSource(
                                                addonId = effectiveAddonId,
                                                type = cat.type,
                                                catalogId = cat.catalogId,
                                                genre = cat.defaultGenre,
                                            )
                                        } else addonSources
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = accent, checkmarkColor = accentOnColor(accent)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cat.originalName, style = MaterialTheme.typography.bodySmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${cat.addonName} · ${cat.type}${if (existing?.genre != null) " · ${existing.genre}" else ""}", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                                }
                            }
                            if (checked && cat.genres.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(start = 42.dp, bottom = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    (listOf("All") + cat.genres.take(20)).forEach { g ->
                                        val isAll = g == "All"
                                        val active = if (isAll) existing?.genre.isNullOrBlank() else existing?.genre.equals(g, true)
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(if (active) accent else MythosColors.Mist)
                                                .clickable {
                                                    addonSources = addonSources.map { src ->
                                                        if (src == existing) src.copy(genre = if (isAll) null else g) else src
                                                    }
                                                }
                                                .padding(horizontal = 10.dp, vertical = 4.dp),
                                        ) {
                                            Text(g, style = MaterialTheme.typography.labelSmall, color = if (active) accentOnColor(accent) else MythosColors.TextSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                Text("TMDB Sources (${tmdbSources.size})", style = MaterialTheme.typography.titleSmall, color = Color.White)
                Text("Quick Nuvio Presets:", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    presets.forEach { preset ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .border(0.5.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                                .clickable {
                                    tmdbSources = tmdbSources + preset.source.copy(id = UUID.randomUUID().toString())
                                    if (name.isBlank()) name = preset.label
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(preset.label, style = MaterialTheme.typography.labelSmall, color = accent)
                        }
                    }
                }
                tmdbSources.forEach { src ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(0.5.dp, MythosColors.HairlineSubtle, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val label = src.title.ifBlank { "${src.type.label}${if (src.value.isNotBlank()) ": ${src.value}" else ""}" }
                            Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val sub = buildString {
                                append(src.type.label)
                                if (src.value.isNotBlank()) append(" · ").append(src.value)
                                if (src.mediaType.isNotBlank()) append(" · ").append(src.mediaType.uppercase())
                                if (src.filters != null) append(" · Filtered")
                            }
                            Text(sub, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                        }
                        TextButton(onClick = { tmdbSources = tmdbSources.filterNot { it.id == src.id } }) {
                            Text("Remove", color = Color(0xFFFF6B6B))
                        }
                    }
                }
                NuvioChipGroup("Add TMDB Source", CollectionTmdbSourceType.entries, newSourceType, { it.label }, accent, showDivider = false) {
                    newSourceType = it
                    if (it == CollectionTmdbSourceType.NETWORK) newSourceMediaType = "tv"
                }
                if (newSourceType != CollectionTmdbSourceType.NETWORK && newSourceType != CollectionTmdbSourceType.COLLECTION) {
                    NuvioChipGroup("Media Type", listOf("movie", "tv"), newSourceMediaType, { if (it == "tv") "TV Series" else "Movies" }, accent, showDivider = false) {
                        newSourceMediaType = it
                    }
                }
                NuvioChipGroup(
                    "Sort",
                    listOf("popularity.desc", "vote_average.desc", "primary_release_date.desc", "original"),
                    newSourceSort,
                    {
                        when (it) {
                            "vote_average.desc" -> "Top Rated"
                            "primary_release_date.desc" -> "Newest"
                            "original" -> "Original"
                            else -> "Popular"
                        }
                    },
                    accent,
                    showDivider = false,
                ) { newSourceSort = it }
                MythosInputField(newSourceValue, { newSourceValue = it }, newSourceType.placeholder)
                MythosInputField(newSourceTitle, { newSourceTitle = it }, "Display title (optional)")
                TextButton(
                    enabled = newSourceValue.isNotBlank() || newSourceType == CollectionTmdbSourceType.CUSTOM,
                    onClick = {
                        val effectiveValue = newSourceValue.trim()
                        val filters = if (newSourceType == CollectionTmdbSourceType.CUSTOM && effectiveValue.isNotBlank() && effectiveValue.all { c -> c.isDigit() || c == ',' }) {
                            TmdbCollectionFilters(withGenres = effectiveValue)
                        } else null
                        tmdbSources = tmdbSources + MythosCollectionTmdbSource(
                            id = UUID.randomUUID().toString(),
                            type = newSourceType,
                            value = effectiveValue,
                            title = newSourceTitle.trim(),
                            mediaType = if (newSourceType == CollectionTmdbSourceType.NETWORK) "tv" else newSourceMediaType,
                            sortBy = newSourceSort,
                            filters = filters,
                        )
                        newSourceValue = ""
                        newSourceTitle = ""
                    },
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Add TMDB Source", color = accent)
                }
                if (onDelete != null) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = onDelete) { Text("Delete Folder", color = Color(0xFFFF6B6B)) }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        MythosCollectionFolder(
                            id = folderId,
                            name = name.trim(),
                            tileShape = tileShape,
                            hideTitle = hideTitle,
                            coverEmoji = coverEmoji.trim(),
                            coverImageUrl = coverImageUrl.trim(),
                            focusGifUrl = focusGifUrl.trim(),
                            focusGifEnabled = focusGifEnabled,
                            heroBackdropUrl = heroBackdropUrl.trim(),
                            heroVideoUrl = heroVideoUrl.trim(),
                            titleLogoUrl = titleLogoUrl.trim(),
                            catalogKeys = addonSources.map { it.key }.distinct(),
                            addonSources = addonSources,
                            tmdbSources = tmdbSources,
                        ),
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = accentOnColor(accent)),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun DialogSwitch(title: String, checked: Boolean, accent: Color, onToggle: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = Color.White, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = accentOnColor(accent),
                checkedTrackColor = accent,
                uncheckedThumbColor = MythosColors.TextMuted,
                uncheckedTrackColor = MythosColors.Mist,
            ),
        )
    }
}
