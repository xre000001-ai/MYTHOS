package app.mythos.ui.addons

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors

data class VerifiedAddonEntry(
    val id: String,
    val name: String,
    val category: String,
    val manifestUrl: String,
    val description: String,
    val defaultEnabled: Boolean = false,
)

private val VERIFIED_DIRECTORY = listOf(
    VerifiedAddonEntry(
        "com.linvo.cinemeta",
        "Cinemeta",
        "Official · Catalog & Meta",
        "https://v3-cinemeta.strem.io/manifest.json",
        "Official Stremio movie & series metadata catalog (IMDb/TMDB/TVDB).",
        defaultEnabled = true,
    ),
    VerifiedAddonEntry(
        "pw.ers.netflix-catalog",
        "Streaming Catalogs",
        "Community · Discovery",
        "https://7a82163c306e-stremio-netflix-catalog-addon.baby-beamup.club/manifest.json",
        "Trending movies & series across Netflix, HBO Max, Disney+, Prime & Apple TV+.",
    ),
    VerifiedAddonEntry(
        "org.stremio.watchhub",
        "WatchHub (Opt-in)",
        "External Links · Written Terms",
        "https://watchhub.strem.io/manifest.json",
        "Optional externalUrl links for official services. Disabled by default; review WatchHub API authorization terms before enabling.",
        defaultEnabled = false,
    ),
    VerifiedAddonEntry(
        "org.stremio.pubdomainmovies",
        "Public Domain Movies",
        "Official · 500+ Classics",
        "https://caching.stremio.net/publicdomainmovies.now.sh/manifest.json",
        "Classic public-domain catalog (torrent infoHash safely flagged; direct HTTP/HLS only).",
    ),
    VerifiedAddonEntry(
        "org.stremio.opensubtitlesv3",
        "OpenSubtitles v3",
        "Official · Subtitles",
        "https://opensubtitles-v3.strem.io/manifest.json",
        "Multi-language SRT subtitle lookup keyed by IMDb ID.",
        defaultEnabled = true,
    ),
)

@Composable
fun AddonsScreen() {
    val tokens = LocalMythosTokens.current
    var urlInput by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    val enabledIds = remember {
        mutableStateListOf<String>().apply {
            addAll(VERIFIED_DIRECTORY.filter { it.defaultEnabled }.map { it.id })
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Addons", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(15.dp))
                Text(
                    "Stremio v3 HTTPS JSON only · zero script execution · no P2P swarm",
                    style = MaterialTheme.typography.labelSmall,
                    color = MythosColors.TextMuted,
                )
            }
            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                placeholder = { Text("https://your-addon/manifest.json") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val trimmed = urlInput.trim()
                    statusMsg = when {
                        !trimmed.startsWith("https://") -> "Blocked: addon manifests must use https://"
                        !trimmed.endsWith("manifest.json") -> "Tip: Stremio URLs normally end in /manifest.json"
                        else -> "Queued HTTPS validation for $trimmed"
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Verify & Install Manifest")
            }
            statusMsg?.let { msg ->
                Spacer(Modifier.height(6.dp))
                Text(msg, style = MaterialTheme.typography.labelSmall, color = tokens.accent)
            }
            Spacer(Modifier.height(10.dp))
            Text("Verified Official & Legal Directory", style = MaterialTheme.typography.headlineSmall)
        }

        items(VERIFIED_DIRECTORY, key = { it.id }) { addon ->
            val enabled = enabledIds.contains(addon.id)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MythosColors.Abyss)
                    .clickable {
                        if (enabled) enabledIds.remove(addon.id) else enabledIds.add(addon.id)
                    }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = if (enabled) Icons.Rounded.CheckCircle else Icons.Rounded.Extension,
                    contentDescription = null,
                    tint = if (enabled) tokens.accent else MythosColors.TextMuted,
                    modifier = Modifier.size(26.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(addon.name, style = MaterialTheme.typography.titleMedium)
                    Text(addon.category, style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                    Spacer(Modifier.height(2.dp))
                    Text(addon.description, style = MaterialTheme.typography.labelMedium, color = MythosColors.TextSecondary, maxLines = 2)
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        if (enabled) enabledIds.remove(addon.id) else enabledIds.add(addon.id)
                    },
                )
            }
        }
    }
}
