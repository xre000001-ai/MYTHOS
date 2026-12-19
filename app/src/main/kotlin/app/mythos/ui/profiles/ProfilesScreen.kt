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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class ProfilesViewModel @Inject constructor(
    private val profileDao: ProfileDao,
    libraryDao: LibraryDao,
    watchProgressDao: WatchProgressDao,
) : ViewModel() {
    val profiles: StateFlow<List<ProfileEntity>> = profileDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val savedCount: StateFlow<Int> = libraryDao.observeLibrary("default")
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val watchedCount: StateFlow<Int> = watchProgressDao.observeHistory("default")
        .map { list -> list.count { it.isWatched } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun createProfile(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val colors = listOf(0xFFE50914L, 0xFF3B82F6L, 0xFF10B981L, 0xFFF59E0BL)
            profileDao.upsert(
                ProfileEntity(
                    id = UUID.randomUUID().toString(),
                    name = clean,
                    avatarColorHex = colors[profiles.value.size % colors.size],
                    isPrimary = profiles.value.isEmpty(),
                    pinHash = null,
                    biometricEnabled = false,
                    customBackdropUrl = null,
                ),
            )
        }
    }
}

/**
 * Real SQLite Room-backed Profiles & Insights.
 */
@Composable
fun ProfilesScreen(
    onBack: () -> Unit,
    viewModel: ProfilesViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    val profiles by viewModel.profiles.collectAsState()
    val savedCount by viewModel.savedCount.collectAsState()
    val watchedCount by viewModel.watchedCount.collectAsState()
    var newName by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.clickable(onClick = onBack))
                Text("Profiles", style = MaterialTheme.typography.headlineSmall)
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Saved in List", "$savedCount", Modifier.weight(1f))
                StatCard("Watched Titles", "$watchedCount", Modifier.weight(1f))
            }
        }

        if (profiles.isEmpty()) {
            item {
                Text(
                    "No custom profiles yet. Create one below.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MythosColors.TextMuted,
                )
            }
        } else {
            items(profiles, key = { it.id }) { p ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MythosColors.Abyss)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color(p.avatarColorHex)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(p.name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    Column {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        Text(if (p.isPrimary) "Primary profile" else "Local profile", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                    }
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
                onClick = {
                    viewModel.createProfile(newName)
                    newName = ""
                },
                enabled = newName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Create Profile")
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MythosColors.Abyss)
            .padding(16.dp),
    ) {
        Text(value, style = MaterialTheme.typography.displaySmall)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
    }
}
