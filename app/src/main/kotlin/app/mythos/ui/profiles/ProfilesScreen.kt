package app.mythos.ui.profiles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.LibraryDao
import app.mythos.core.database.ProfileDao
import app.mythos.core.database.ProfileEntity
import app.mythos.core.database.WatchProgressDao
import app.mythos.core.designsystem.components.MythosInputField
import app.mythos.core.designsystem.components.netflixPress
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.CatalogOrganizer
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.preferences.MythosPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

@kotlin.OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProfilesViewModel @Inject constructor(
    private val profileDao: ProfileDao,
    private val libraryDao: LibraryDao,
    private val watchProgressDao: WatchProgressDao,
    private val prefsRepo: MythosPreferencesRepository,
) : ViewModel() {
    private val _activeId = MutableStateFlow("default")

    val profiles: StateFlow<List<ProfileEntity>> = profileDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val savedCount: StateFlow<Int> = _activeId
        .flatMapLatest { libraryDao.observeLibrary(it) }
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val avgRating: StateFlow<Float> = _activeId
        .flatMapLatest { libraryDao.observeLibrary(it) }
        .map { list ->
            val rated = list.mapNotNull { it.userRating }
            if (rated.isEmpty()) 0f else rated.average().toFloat()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0f)

    val watchedCount: StateFlow<Int> = _activeId
        .flatMapLatest { watchProgressDao.observeHistory(it) }
        .map { list -> list.count { it.isWatched } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val minutesWatched: StateFlow<Int> = _activeId
        .flatMapLatest { watchProgressDao.observeHistory(it) }
        .map { list -> (list.sumOf { it.positionMs.coerceAtLeast(0L) } / 60_000L).toInt() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun syncActive(id: String) {
        val clean = id.ifBlank { "default" }
        if (_activeId.value != clean) _activeId.value = clean
    }

    fun selectProfile(id: String) {
        _activeId.value = id
        viewModelScope.launch { prefsRepo.setActiveProfile(id) }
    }

    fun createProfile(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val colors = listOf(0xFFE50914L, 0xFF3B82F6L, 0xFF10B981L, 0xFFF59E0BL, 0xFF8B5CF6L)
            profileDao.upsert(
                ProfileEntity(
                    id = UUID.randomUUID().toString(),
                    name = clean,
                    avatarColorHex = colors[profiles.value.size % colors.size],
                    isPrimary = false,
                    pinHash = null,
                    biometricEnabled = false,
                    customBackdropUrl = null,
                ),
            )
        }
    }

    fun updateProfile(entity: ProfileEntity, newName: String, backdropUrl: String) {
        val clean = newName.trim().ifBlank { entity.name }
        val cleanBg = backdropUrl.trim().takeIf { CatalogOrganizer.isHttpUrl(it) }
        viewModelScope.launch {
            profileDao.upsert(entity.copy(name = clean, customBackdropUrl = cleanBg))
        }
    }

    fun deleteSecondary(id: String) {
        viewModelScope.launch {
            profileDao.deleteSecondary(id)
            if (_activeId.value == id) selectProfile("default")
        }
    }
}

private data class AvatarTileModel(
    val id: String,
    val name: String,
    val color: Color,
    val entity: ProfileEntity?,
)

@Composable
fun ProfilesScreen(
    prefs: MythosAppPreferences,
    onBack: () -> Unit,
    viewModel: ProfilesViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val savedCount by viewModel.savedCount.collectAsStateWithLifecycle()
    val watchedCount by viewModel.watchedCount.collectAsStateWithLifecycle()
    val minutesWatched by viewModel.minutesWatched.collectAsStateWithLifecycle()
    val avgRating by viewModel.avgRating.collectAsStateWithLifecycle()
    var newName by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<ProfileEntity?>(null) }
    var editName by remember { mutableStateOf("") }
    var editBackdrop by remember { mutableStateOf("") }

    LaunchedEffect(prefs.activeProfileId) {
        viewModel.syncActive(prefs.activeProfileId)
    }

    editing?.let { p ->
        AlertDialog(
            onDismissRequest = { editing = null },
            containerColor = tokens.surfaceColor,
            title = { Text("Edit Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = editBackdrop, onValueChange = { editBackdrop = it }, label = { Text("Custom Background URL (optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.updateProfile(p, editName, editBackdrop); editing = null }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }

    val allTiles = remember(profiles, tokens.accent) {
        buildList {
            add(AvatarTileModel("default", "Default", tokens.accent, null))
            profiles.forEach { p -> add(AvatarTileModel(p.id, p.name, Color(p.avatarColorHex), p)) }
        }
    }
    val cols = when {
        layout.isExpanded -> 4
        layout.isMediumOrWider -> 3
        else -> 2
    }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Transparent),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = layout.edgePadding, end = layout.edgePadding, top = 16.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.clickable(onClick = onBack))
                    Text("Who's Watching?", style = MaterialTheme.typography.displaySmall)
                }
            }

            // Authentic Netflix Avatar Grid
            val rows = allTiles.chunked(cols)
            itemsIndexed(rows, key = { idx, pair -> "prof_row_${idx}_${pair.first().id}" }) { _, rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    rowItems.forEach { tile ->
                        val active = prefs.activeProfileId == tile.id
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .netflixPress { viewModel.selectProfile(tile.id) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(tile.color, tile.color.copy(alpha = 0.55f)),
                                        ),
                                    )
                                    .border(
                                        width = if (active) 3.dp else 1.dp,
                                        color = if (active) Color.White else MythosColors.HairlineSubtle,
                                        shape = RoundedCornerShape(14.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = tile.name.take(1).uppercase(),
                                    fontSize = 44.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White,
                                )
                                if (active) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color.White),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Check, contentDescription = "Active", tint = Color.Black, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = tile.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (active) Color.White else MythosColors.TextSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            tile.entity?.let { entity ->
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Edit",
                                        tint = MythosColors.TextMuted,
                                        modifier = Modifier.size(16.dp).clickable {
                                            editName = entity.name
                                            editBackdrop = entity.customBackdropUrl.orEmpty()
                                            editing = entity
                                        },
                                    )
                                    if (!entity.isPrimary) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete",
                                            tint = Color(0xFFFF6B6B),
                                            modifier = Modifier.size(16.dp).clickable { viewModel.deleteSecondary(entity.id) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    repeat(cols - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }

            item {
                Text("Profile Insights", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(10.dp))
                if (layout.isMediumOrWider) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatCard("Saved", "$savedCount", Modifier.weight(1f))
                        StatCard("Watched", "$watchedCount", Modifier.weight(1f))
                        StatCard("Minutes", "$minutesWatched", Modifier.weight(1f))
                        StatCard("Avg Rating", if (avgRating > 0f) String.format(Locale.US, "%.1f", avgRating) else "—", Modifier.weight(1f))
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatCard("Saved", "$savedCount", Modifier.weight(1f))
                        StatCard("Watched", "$watchedCount", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatCard("Minutes", "$minutesWatched", Modifier.weight(1f))
                        StatCard("Avg Rating", if (avgRating > 0f) String.format(Locale.US, "%.1f", avgRating) else "—", Modifier.weight(1f))
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier.widthIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Add Profile", style = MaterialTheme.typography.titleMedium)
                    MythosInputField(
                        value = newName,
                        onValueChange = { newName = it },
                        placeholder = "New profile name",
                    )
                    Button(
                        onClick = { viewModel.createProfile(newName); newName = "" },
                        enabled = newName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Create Profile") }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    val tokens = LocalMythosTokens.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.surfaceColor)
            .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(14.dp))
            .padding(16.dp),
    ) {
        Text(value, style = MaterialTheme.typography.displaySmall)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
    }
}
