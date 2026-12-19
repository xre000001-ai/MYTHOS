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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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

private data class ProfileCardModel(
    val id: String,
    val name: String,
    val subtitle: String,
    val color: Color,
    val locked: Boolean,
)

@Composable
fun ProfilesScreen(onBack: () -> Unit) {
    val tokens = LocalMythosTokens.current
    var activeId by remember { mutableStateOf("owner") }
    val profiles = remember {
        listOf(
            ProfileCardModel("owner", "Primary", "4K HDR · PIN & Biometric", Color(0xFFE50914), locked = false),
            ProfileCardModel("cinema", "Cinema Room", "Atmos · OLED Profile", Color(0xFF3B82F6), locked = true),
            ProfileCardModel("kids", "Kids", "G / PG Rated Only", Color(0xFF10B981), locked = false),
        )
    }
    val tasteDna = remember {
        listOf(
            "Sci-Fi & Thriller" to 0.86f,
            "Drama & Crime" to 0.72f,
            "Documentary" to 0.54f,
            "Animation" to 0.42f,
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.clickable(onClick = onBack))
                Text("Profiles & Insights", style = MaterialTheme.typography.headlineSmall)
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                profiles.forEach { p ->
                    val selected = p.id == activeId
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) p.color.copy(alpha = 0.16f) else MythosColors.Abyss)
                            .clickable { activeId = p.id }
                            .padding(vertical = 18.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(p.color),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(p.name.take(1), style = MaterialTheme.typography.headlineSmall, color = Color.White)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium)
                            if (p.locked) Icon(Icons.Rounded.Lock, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(13.dp))
                        }
                        Text(p.subtitle, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted, maxLines = 1)
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MythosColors.Abyss)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(28.dp))
                Column {
                    Text("Biometric Unlock Ready", style = MaterialTheme.typography.titleMedium)
                    Text("Uses AndroidX BiometricPrompt with PIN fallback. Data stays local on device.", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MythosColors.Abyss)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Taste DNA", style = MaterialTheme.typography.titleMedium)
                tasteDna.forEach { (label, pct) ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(label, style = MaterialTheme.typography.labelMedium)
                            Text("${(pct * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                        }
                        LinearProgressIndicator(
                            progress = { pct },
                            color = tokens.accent,
                            trackColor = Color.White.copy(alpha = 0.08f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                        )
                    }
                }
            }
        }
    }
}
