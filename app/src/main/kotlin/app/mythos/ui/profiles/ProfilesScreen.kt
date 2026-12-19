package app.mythos.ui.profiles

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.LibraryDao
import app.mythos.core.database.ProfileDao
import app.mythos.core.database.ProfileEntity
import app.mythos.core.database.WatchProgressDao
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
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
import java.util.UUID
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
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
                    isPrimary = false, // "default" is the built-in primary; user-created profiles stay deletable
                    pinHash = null,
                    biometricEnabled = false,
                    customBackdropUrl = null,
                ),
            )
        }
    }

    fun updateProfile(entity: ProfileEntity, newName: String, backdropUrl: String) {
        val clean = newName.trim().ifBlank { entity.name }
        viewModelScope.launch {
            profileDao.upsert(entity.copy(name = clean, customBackdropUrl = backdropUrl.trim().ifBlank { null }))
        }
    }

    fun deleteSecondary(id: String) {
        viewModelScope.launch {
            profileDao.deleteSecondary(id)
            if (_activeId.value == id) selectProfile("default")
        }
    }
}

@Composable
fun ProfilesScreen(
    prefs: MythosAppPreferences,
    onBack: () -> Unit,
    viewModel: ProfilesViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    val profiles by viewModel.profiles.collectAsState()
    val savedCount by viewModel.savedCount.collectAsState()
    val watchedCount by viewModel.watchedCount.collectAsState()
    val minutesWatched by viewModel.minutesWatched.collectAsState()
    val avgRating by viewModel.avgRating.collectAsState()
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
            containerColor = MythosColors.Abyss,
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

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color.Transparent).statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.clickable(onClick = onBack))
                Text("Profiles & Insights", style = MaterialTheme.typography.headlineSmall)
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Saved", "$savedCount", Modifier.weight(1f))
                StatCard("Watched", "$watchedCount", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Minutes", "$minutesWatched", Modifier.weight(1f))
                StatCard("Avg Rating", if (avgRating > 0f) "%.1f".format(avgRating) else "—", Modifier.weight(1f))
            }
        }

        item {
            val isDefaultActive = prefs.activeProfileId == "default"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isDefaultActive) tokens.accent.copy(alpha = 0.18f) else MythosColors.Abyss)
                    .clickable { viewModel.selectProfile("default") }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(tokens.accent), contentAlignment = Alignment.Center) {
                        Text("D", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    Column {
                        Text("Default Profile", style = MaterialTheme.typography.titleMedium)
                        Text("Built-in local profile", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                    }
                }
                if (isDefaultActive) Icon(Icons.Rounded.Check, contentDescription = "Active", tint = tokens.accent)
            }
        }

        items(profiles, key = { it.id }) { p ->
            val isActive = prefs.activeProfileId == p.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isActive) tokens.accent.copy(alpha = 0.18f) else MythosColors.Abyss)
                    .clickable { viewModel.selectProfile(p.id) }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(Color(p.avatarColorHex)), contentAlignment = Alignment.Center) {
                        Text(p.name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    Column {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        Text(if (isActive) "Active profile" else "Tap to switch", style = MaterialTheme.typography.labelSmall, color = if (isActive) tokens.accent else MythosColors.TextMuted)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = "Edit",
                        tint = MythosColors.TextSecondary,
                        modifier = Modifier.size(18.dp).clickable {
                            editName = p.name
                            editBackdrop = p.customBackdropUrl.orEmpty()
                            editing = p
                        },
                    )
                    if (!p.isPrimary) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFFF6B6B), modifier = Modifier.size(18.dp).clickable { viewModel.deleteSecondary(p.id) })
                    }
                    if (isActive) Icon(Icons.Rounded.Check, contentDescription = "Active", tint = tokens.accent)
                }
            }
        }

        item {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                placeholder = { Text("New profile name") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { viewModel.createProfile(newName); newName = "" },
                enabled = newName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Create Profile") }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.clip(RoundedCornerShape(14.dp)).background(MythosColors.Abyss).padding(16.dp)) {
        Text(value, style = MaterialTheme.typography.displaySmall)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
    }
}
