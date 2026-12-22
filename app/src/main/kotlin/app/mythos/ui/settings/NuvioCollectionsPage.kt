package app.mythos.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import app.mythos.core.model.MythosCollectionFolder
import app.mythos.core.model.MythosCollectionSpec
import app.mythos.core.model.MythosCollectionTmdbSource
import app.mythos.core.model.NuvioExtendedSettings
import app.mythos.core.model.NuvioExtendedSettingsCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.util.UUID

/**
 * Parses MYTHOS collection arrays, single objects, wrapped `{ "collections": [...] }`,
 * AND NuvioMobile-Enhanced collection JSON schemas (`title`/`name`, `catalogSources`/`catalogKeys`, etc.).
 */
internal fun parseCollectionsJsonFlexible(raw: String): Result<List<MythosCollectionSpec>> = runCatching {
    val trimmed = raw.trim()
    require(trimmed.isNotEmpty()) { "Paste JSON text first." }

    // 1. Try direct MYTHOS list format first.
    runCatching {
        return@runCatching NuvioExtendedSettingsCodec.json.decodeFromString(
            ListSerializer(MythosCollectionSpec.serializer()),
            trimmed,
        )
    }.onSuccess { return@runCatching it }

    // 2. Try single MYTHOS object.
    runCatching {
        val single = NuvioExtendedSettingsCodec.json.decodeFromString(
            MythosCollectionSpec.serializer(),
            trimmed,
        )
        if (single.name.isNotBlank() || single.folders.isNotEmpty()) return@runCatching listOf(single)
    }

    // 3. Fallback flexible JsonElement parser (handles Nuvio JSON & `{ "collections": [...] }`).
    val element: JsonElement = NuvioExtendedSettingsCodec.json.parseToJsonElement(trimmed)
    val items: List<JsonObject> = when (element) {
        is JsonArray -> element.mapNotNull { it as? JsonObject }
        is JsonObject -> {
            val wrapped = element["collections"]
            when (wrapped) {
                is JsonArray -> wrapped.mapNotNull { it as? JsonObject }
                is JsonObject -> listOf(wrapped)
                else -> listOf(element)
            }
        }
        else -> error("Expected a JSON object or array of collections.")
    }
    require(items.isNotEmpty()) { "No collection objects found in JSON." }

    items.mapNotNull { obj ->
        val name = obj.str("name", "title").orEmpty().trim()
        val foldersArr = obj["folders"] as? JsonArray
        val parsedFolders = foldersArr?.mapNotNull { fEl ->
            val fObj = fEl as? JsonObject ?: return@mapNotNull null
            val fName = fObj.str("name", "title").orEmpty().trim().ifBlank { "Folder" }
            val parsedTmdbFromSources = mutableListOf<MythosCollectionTmdbSource>()
            val catalogKeys = buildList {
                (fObj["catalogKeys"] as? JsonArray)?.forEach { e ->
                    (e as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let(::add)
                }
                (fObj["catalogSources"] as? JsonArray)?.forEach { e ->
                    when (e) {
                        is JsonPrimitive -> e.contentOrNull?.takeIf { it.isNotBlank() }?.let(::add)
                        is JsonObject -> {
                            val key = e.str("key", "catalogKey")
                                ?: listOfNotNull(e.str("addonId"), e.str("type"), e.str("catalogId", "id"))
                                    .takeIf { it.size == 3 }?.joinToString(":")
                            key?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                        else -> Unit
                    }
                }
                // Real NuvioMobile-Enhanced JSON stores mixed addon/tmdb entries under "sources"
                (fObj["sources"] as? JsonArray)?.forEach { e ->
                    val sObj = e as? JsonObject ?: return@forEach
                    val provider = sObj.str("provider").orEmpty().lowercase()
                    if (provider == "tmdb" || sObj["tmdbSourceType"] != null || sObj["tmdbId"] != null) {
                        val rawType = sObj.str("tmdbSourceType", "type", "mode", "sourceType")
                            .orEmpty().uppercase().replace("-", "_").replace(" ", "_")
                        val mappedType = CollectionTmdbSourceType.entries.firstOrNull { it.name == rawType }
                            ?: when {
                                "LIST" in rawType -> CollectionTmdbSourceType.PUBLIC_LIST
                                "PROD" in rawType || "COMP" in rawType -> CollectionTmdbSourceType.PRODUCTION
                                "NET" in rawType -> CollectionTmdbSourceType.NETWORK
                                "COL" in rawType -> CollectionTmdbSourceType.COLLECTION
                                "DIR" in rawType -> CollectionTmdbSourceType.DIRECTOR
                                "PERS" in rawType || "ACTOR" in rawType -> CollectionTmdbSourceType.PERSON
                                else -> CollectionTmdbSourceType.CUSTOM
                            }
                        val v = sObj.str("tmdbId", "value", "id", "listId", "networkId", "collectionId", "companyId", "personId", "url").orEmpty().trim()
                        if (v.isNotBlank()) {
                            parsedTmdbFromSources += MythosCollectionTmdbSource(
                                id = sObj.str("sourceId").orEmpty().ifBlank { UUID.randomUUID().toString() },
                                type = mappedType,
                                value = v,
                                title = sObj.str("title", "name", "displayTitle").orEmpty().trim(),
                            )
                        }
                    } else if (provider != "trakt") {
                        val key = sObj.str("key", "catalogKey")
                            ?: listOfNotNull(sObj.str("addonId"), sObj.str("type"), sObj.str("catalogId", "id"))
                                .takeIf { it.size == 3 }?.joinToString(":")
                        key?.takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }.distinct()
            val tmdbSources = ((fObj["tmdbSources"] as? JsonArray)?.mapNotNull { tEl ->
                val tObj = tEl as? JsonObject ?: return@mapNotNull null
                val rawType = tObj.str("type", "mode", "sourceType").orEmpty().uppercase().replace("-", "_").replace(" ", "_")
                val mappedType = CollectionTmdbSourceType.entries.firstOrNull { it.name == rawType }
                    ?: when {
                        "LIST" in rawType -> CollectionTmdbSourceType.PUBLIC_LIST
                        "PROD" in rawType || "COMP" in rawType -> CollectionTmdbSourceType.PRODUCTION
                        "NET" in rawType -> CollectionTmdbSourceType.NETWORK
                        "COL" in rawType -> CollectionTmdbSourceType.COLLECTION
                        "DIR" in rawType -> CollectionTmdbSourceType.DIRECTOR
                        "PERS" in rawType || "ACTOR" in rawType -> CollectionTmdbSourceType.PERSON
                        else -> CollectionTmdbSourceType.CUSTOM
                    }
                val value = tObj.str("value", "id", "listId", "networkId", "collectionId", "companyId", "personId", "url").orEmpty().trim()
                if (value.isBlank()) null
                else MythosCollectionTmdbSource(
                    id = tObj.str("sourceId").orEmpty().ifBlank { UUID.randomUUID().toString() },
                    type = mappedType,
                    value = value,
                    title = tObj.str("title", "name", "displayTitle").orEmpty().trim(),
                )
            }.orEmpty()) + parsedTmdbFromSources
            val fShapeRaw = fObj.str("tileShape", "shape", "posterShape").orEmpty().uppercase()
            val fShape = when (fShapeRaw) {
                "LANDSCAPE", "WIDE" -> CollectionTileShape.WIDE
                "SQUARE" -> CollectionTileShape.SQUARE
                else -> CollectionTileShape.entries.firstOrNull { it.name == fShapeRaw } ?: CollectionTileShape.POSTER
            }
            MythosCollectionFolder(
                id = fObj.str("id").orEmpty().ifBlank { UUID.randomUUID().toString() },
                name = fName,
                tileShape = fShape,
                hideTitle = fObj.bool("hideTitle") ?: false,
                coverEmoji = fObj.str("coverEmoji", "emoji").orEmpty(),
                coverImageUrl = fObj.str("coverImageUrl", "coverImage", "imageUrl", "backdropUrl").orEmpty(),
                catalogKeys = catalogKeys,
                tmdbSources = tmdbSources.distinctBy { "${it.type.name}_${it.value}" },
            )
        }.orEmpty()
        if (name.isBlank() && parsedFolders.isEmpty()) return@mapNotNull null
        val vModeRaw = obj.str("viewMode").orEmpty().uppercase()
        val vMode = when (vModeRaw) {
            "TABBED_GRID", "TABS", "GRID" -> CollectionViewMode.TABS
            else -> CollectionViewMode.entries.firstOrNull { it.name == vModeRaw } ?: CollectionViewMode.ROWS
        }
        val cShapeRaw = obj.str("tileShape", "shape", "posterShape").orEmpty().uppercase()
        val cShape = when (cShapeRaw) {
            "LANDSCAPE", "WIDE" -> CollectionTileShape.WIDE
            "SQUARE" -> CollectionTileShape.SQUARE
            else -> CollectionTileShape.entries.firstOrNull { it.name == cShapeRaw } ?: CollectionTileShape.POSTER
        }
        MythosCollectionSpec(
            id = obj.str("id").orEmpty().ifBlank { UUID.randomUUID().toString() },
            name = name.ifBlank { "Imported Collection" },
            viewMode = vMode,
            tileShape = cShape,
            showAllTab = obj.bool("showAllTab") ?: true,
            pinAboveCatalogs = obj.bool("pinAboveCatalogs") ?: false,
            hideTitle = obj.bool("hideTitle") ?: false,
            coverEmoji = obj.str("coverEmoji", "emoji").orEmpty(),
            coverImageUrl = obj.str("coverImageUrl", "coverImage", "imageUrl", "backdropUrl").orEmpty(),
            coverGifUrl = obj.str("coverGifUrl", "gifUrl").orEmpty(),
            showGifWhenConfigured = obj.bool("showGifWhenConfigured") ?: false,
            genreFilter = obj.str("genreFilter", "genre").orEmpty(),
            folders = parsedFolders,
        )
    }.also { parsed ->
        require(parsed.isNotEmpty()) { "Could not find any valid collection entries (expected \"name\" or \"title\")." }
    }
}

private fun JsonObject.str(vararg keys: String): String? {
    for (k in keys) {
        val v = (this[k] as? JsonPrimitive)?.contentOrNull
        if (!v.isNullOrBlank()) return v
    }
    return null
}

private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

private fun accentOnColor(accent: Color): Color {
    val lum = accent.red * 0.299f + accent.green * 0.587f + accent.blue * 0.114f
    return if (lum > 0.55f) Color.Black else Color.White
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
                    val encoded = NuvioExtendedSettingsCodec.json.encodeToString(
                        ListSerializer(MythosCollectionSpec.serializer()),
                        collections,
                    )
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(encoded.toByteArray(Charsets.UTF_8))
                        } ?: error("Cannot open output stream")
                    }
                }
                onNotice(if (res.isSuccess) "Collections exported." else "Export failed: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = runCatching {
                    val raw = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            input.bufferedReader(Charsets.UTF_8).readText()
                        } ?: error("Cannot read selected file")
                    }
                    parseCollectionsJsonFlexible(raw).getOrThrow()
                }
                res.onSuccess { imported ->
                    onUpdate { it.copy(collections = imported) }
                    onNotice("Imported ${imported.size} collection(s).")
                }.onFailure { err ->
                    onNotice("Invalid collections JSON: ${err.message ?: "parse error"}")
                }
            }
        }
    }

    if (showPasteJsonDialog) {
        var jsonDraft by remember { mutableStateOf("") }
        var appendMode by remember { mutableStateOf(true) }
        var parseError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showPasteJsonDialog = false },
            containerColor = MythosColors.Abyss,
            title = { Text(strings.pasteJson) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Paste MYTHOS or Nuvio collection JSON (single object, array, or {\"collections\":[...]}).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextMuted,
                    )
                    TextButton(
                        onClick = {
                            val clip = clipboard.getText()?.text.orEmpty()
                            if (clip.isBlank()) {
                                parseError = "Clipboard is empty."
                            } else {
                                jsonDraft = clip
                                parseError = null
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Paste from Clipboard", color = accent)
                    }
                    MythosInputField(
                        value = jsonDraft,
                        onValueChange = {
                            jsonDraft = it
                            if (parseError != null) parseError = null
                        },
                        placeholder = "[ { \"name\": \"Favorites\", \"folders\": [...] } ]",
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 130.dp, max = 220.dp).verticalScroll(rememberScrollState()),
                    )
                    DialogSwitch("Append to existing collections (off = replace all)", appendMode, accent) {
                        appendMode = it
                    }
                    if (!parseError.isNullOrBlank()) {
                        Text(parseError.orEmpty(), style = MaterialTheme.typography.labelSmall, color = Color(0xFFFF6B6B))
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = jsonDraft.isNotBlank(),
                    onClick = {
                        parseCollectionsJsonFlexible(jsonDraft)
                            .onSuccess { imported ->
                                val withFreshIds = if (appendMode) {
                                    imported.map { c ->
                                        val existingIds = collections.map { it.id }.toSet()
                                        if (c.id in existingIds) c.copy(id = UUID.randomUUID().toString()) else c
                                    }
                                } else imported
                                onUpdate { prev ->
                                    prev.copy(collections = if (appendMode) prev.collections + withFreshIds else withFreshIds)
                                }
                                showPasteJsonDialog = false
                                onNotice("${if (appendMode) "Added" else "Replaced with"} ${withFreshIds.size} collection(s).")
                            }
                            .onFailure { err ->
                                parseError = err.message ?: "Invalid collection JSON."
                            }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = accentOnColor(accent)),
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showPasteJsonDialog = false }) { Text(strings.cancel) }
            },
        )
    }

    val editTarget = editingCollection
    if (editTarget != null) {
        CollectionEditorDialog(
            initial = editTarget,
            accent = accent,
            onDismiss = { editingCollection = null },
            onSave = { updated ->
                onUpdate { prev ->
                    val exists = prev.collections.any { it.id == updated.id }
                    val next = if (exists) prev.collections.map { if (it.id == updated.id) updated else it }
                    else prev.collections + updated
                    prev.copy(collections = next)
                }
                editingCollection = null
                onNotice("Collection \"${updated.name}\" saved.")
            },
        )
    }

    val delTarget = deletingCollection
    if (delTarget != null) {
        AlertDialog(
            onDismissRequest = { deletingCollection = null },
            containerColor = MythosColors.Abyss,
            title = { Text("Delete Collection") },
            text = { Text("Delete \"${delTarget.name}\"? This cannot be undone.", color = MythosColors.TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    onUpdate { prev -> prev.copy(collections = prev.collections.filterNot { it.id == delTarget.id }) }
                    deletingCollection = null
                    onNotice("Deleted \"${delTarget.name}\".")
                }) { Text("Delete", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = { TextButton(onClick = { deletingCollection = null }) { Text("Cancel") } },
        )
    }

    val folderTarget = editingFolderTarget
    if (folderTarget != null) {
        val (collectionId, existingFolder) = folderTarget
        FolderEditorDialog(
            initial = existingFolder,
            availableCatalogs = orderedCatalogs,
            accent = accent,
            onDismiss = { editingFolderTarget = null },
            onSave = { savedFolder ->
                onUpdate { prev ->
                    prev.copy(
                        collections = prev.collections.map { col ->
                            if (col.id != collectionId) col
                            else {
                                val exists = col.folders.any { it.id == savedFolder.id }
                                val nextFolders = if (exists) col.folders.map { if (it.id == savedFolder.id) savedFolder else it }
                                else col.folders + savedFolder
                                col.copy(folders = nextFolders)
                            }
                        },
                    )
                }
                editingFolderTarget = null
                onNotice("Folder \"${savedFolder.name}\" saved.")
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
                            Text("Tap \"Create Collection\" above to group addon catalogs or TMDB sources into custom Home rows & tabs.", style = MaterialTheme.typography.bodySmall, color = MythosColors.TextMuted)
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
                                            text = "${col.folders.size} folder(s) · ${col.viewMode.label} · ${col.tileShape.label}${if (col.pinAboveCatalogs) " · Pinned" else ""}",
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
                                        val sourceCount = folder.catalogKeys.size + folder.tmdbSources.size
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
                                                Text("$fp${folder.name}", style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("$sourceCount source(s) · ${folder.tileShape.label}", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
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
                                TextButton(
                                    onClick = { editingFolderTarget = col.id to null },
                                ) {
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

        NuvioSettingsSection(title = "Import & Export", isTablet = isTablet) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                NuvioNavigationRow(
                    title = strings.pasteJson,
                    description = "Paste MYTHOS or Nuvio collection JSON directly without picking a file.",
                    icon = Icons.Rounded.ContentPaste,
                    accent = accent,
                    isTablet = isTablet,
                    onClick = { showPasteJsonDialog = true },
                )
                NuvioGroupDivider(isTablet = isTablet)
                NuvioNavigationRow(
                    title = "Copy JSON",
                    description = if (collections.isEmpty()) "No collections to copy." else "Copy all ${collections.size} collection(s) as JSON.",
                    icon = Icons.Rounded.ContentCopy,
                    accent = accent,
                    isTablet = isTablet,
                    enabled = collections.isNotEmpty(),
                    onClick = {
                        val json = runCatching {
                            NuvioExtendedSettingsCodec.json.encodeToString(
                                ListSerializer(MythosCollectionSpec.serializer()),
                                collections,
                            )
                        }.getOrNull()
                        if (json.isNullOrBlank()) onNotice("Failed to encode collections JSON.")
                        else {
                            clipboard.setText(AnnotatedString(json))
                            onNotice("Collections JSON copied to clipboard.")
                        }
                    },
                )
                NuvioGroupDivider(isTablet = isTablet)
                NuvioNavigationRow(
                    title = "Export Collections (JSON)",
                    description = "Save collections & folders to a JSON file.",
                    icon = Icons.Rounded.Upload,
                    accent = accent,
                    isTablet = isTablet,
                    enabled = collections.isNotEmpty(),
                    onClick = { exportLauncher.launch("mythos-collections.json") },
                )
                NuvioGroupDivider(isTablet = isTablet)
                NuvioNavigationRow(
                    title = "Import Collections (File)",
                    description = "Pick a JSON file from storage (replaces local collections).",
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
    var showAllTab by remember(initial) { mutableStateOf(initial.showAllTab) }
    var pinAbove by remember(initial) { mutableStateOf(initial.pinAboveCatalogs) }
    var hideTitle by remember(initial) { mutableStateOf(initial.hideTitle) }
    var coverEmoji by remember(initial) { mutableStateOf(initial.coverEmoji) }
    var coverImageUrl by remember(initial) { mutableStateOf(initial.coverImageUrl) }
    var coverGifUrl by remember(initial) { mutableStateOf(initial.coverGifUrl) }
    var showGif by remember(initial) { mutableStateOf(initial.showGifWhenConfigured) }
    var genreFilter by remember(initial) { mutableStateOf(initial.genreFilter) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MythosColors.Abyss,
        title = { Text(if (initial.name.isBlank()) "Create Collection" else "Edit Collection") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MythosInputField(name, { name = it }, "Collection name")
                NuvioChipGroup("View Mode", CollectionViewMode.entries, viewMode, { it.label }, accent, showDivider = false) { viewMode = it }
                NuvioChipGroup("Tile Shape", CollectionTileShape.entries, tileShape, { it.label }, accent, showDivider = false) { tileShape = it }
                DialogSwitch("Show \"All\" Tab", showAllTab, accent) { showAllTab = it }
                DialogSwitch("Pin Above Catalogs", pinAbove, accent) { pinAbove = it }
                DialogSwitch("Hide Title (Cover Only)", hideTitle, accent) { hideTitle = it }
                MythosInputField(coverEmoji, { coverEmoji = it }, "Cover emoji (optional, e.g. 🎬)")
                MythosInputField(coverImageUrl, { coverImageUrl = it }, "Cover image URL (optional)")
                MythosInputField(coverGifUrl, { coverGifUrl = it }, "Animated GIF URL (optional)")
                DialogSwitch("Show GIF When Configured", showGif, accent) { showGif = it }
                MythosInputField(genreFilter, { genreFilter = it }, "Genre filter (blank = all genres)")
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim(),
                            viewMode = viewMode,
                            tileShape = tileShape,
                            showAllTab = showAllTab,
                            pinAboveCatalogs = pinAbove,
                            hideTitle = hideTitle,
                            coverEmoji = coverEmoji.trim(),
                            coverImageUrl = coverImageUrl.trim(),
                            coverGifUrl = coverGifUrl.trim(),
                            showGifWhenConfigured = showGif,
                            genreFilter = genreFilter.trim(),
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
    var selectedCatalogKeys by remember(initial) { mutableStateOf(initial?.catalogKeys?.toSet().orEmpty()) }
    var tmdbSources by remember(initial) { mutableStateOf(initial?.tmdbSources.orEmpty()) }
    var newSourceType by remember { mutableStateOf(CollectionTmdbSourceType.PUBLIC_LIST) }
    var newSourceValue by remember { mutableStateOf("") }
    var newSourceTitle by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MythosColors.Abyss,
        title = { Text(if (initial == null) "New Folder" else "Edit Folder") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MythosInputField(name, { name = it }, "Folder name")
                NuvioChipGroup("Tile Shape", CollectionTileShape.entries, tileShape, { it.label }, accent, showDivider = false) { tileShape = it }
                DialogSwitch("Hide Title", hideTitle, accent) { hideTitle = it }
                MythosInputField(coverEmoji, { coverEmoji = it }, "Cover emoji (optional)")
                MythosInputField(coverImageUrl, { coverImageUrl = it }, "Cover image URL (optional)")
                HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)

                Text("Addon Catalog Sources (${selectedCatalogKeys.size} selected)", style = MaterialTheme.typography.titleSmall, color = Color.White)
                if (availableCatalogs.isEmpty()) {
                    Text("No addon catalogs loaded yet.", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                } else {
                    availableCatalogs.take(40).forEach { cat ->
                        val checked = cat.key in selectedCatalogKeys
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    selectedCatalogKeys = if (checked) selectedCatalogKeys - cat.key else selectedCatalogKeys + cat.key
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedCatalogKeys = if (it) selectedCatalogKeys + cat.key else selectedCatalogKeys - cat.key
                                },
                                colors = CheckboxDefaults.colors(checkedColor = accent, checkmarkColor = accentOnColor(accent)),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cat.originalName, style = MaterialTheme.typography.bodySmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${cat.addonName} · ${cat.type}", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                            }
                        }
                    }
                }

                HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                Text("TMDB Sources (${tmdbSources.size})", style = MaterialTheme.typography.titleSmall, color = Color.White)
                tmdbSources.forEach { src ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(0.5.dp, MythosColors.HairlineSubtle, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(src.title.ifBlank { "${src.type.label}: ${src.value}" }, style = MaterialTheme.typography.bodySmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${src.type.label} · ${src.value}", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                        }
                        TextButton(onClick = { tmdbSources = tmdbSources.filterNot { it.id == src.id } }) {
                            Text("Remove", color = Color(0xFFFF6B6B))
                        }
                    }
                }
                NuvioChipGroup("Add TMDB Source", CollectionTmdbSourceType.entries, newSourceType, { it.label }, accent, showDivider = false) { newSourceType = it }
                MythosInputField(newSourceValue, { newSourceValue = it }, newSourceType.placeholder)
                MythosInputField(newSourceTitle, { newSourceTitle = it }, "Display title (optional)")
                TextButton(
                    enabled = newSourceValue.isNotBlank(),
                    onClick = {
                        tmdbSources = tmdbSources + MythosCollectionTmdbSource(
                            id = UUID.randomUUID().toString(),
                            type = newSourceType,
                            value = newSourceValue.trim(),
                            title = newSourceTitle.trim(),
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
                            catalogKeys = selectedCatalogKeys.toList(),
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
                checkedBorderColor = accent,
            ),
        )
    }
}
