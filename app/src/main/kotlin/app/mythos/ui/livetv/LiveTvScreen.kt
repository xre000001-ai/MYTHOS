package app.mythos.ui.livetv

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.components.HairlineProgressBar
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors

private data class DemoChannel(
    val number: Int,
    val name: String,
    val category: String,
    val nowPlaying: String,
    val progress: Float,
)

@Composable
fun LiveTvScreen(
    onPlayChannel: () -> Unit,
) {
    val tokens = LocalMythosTokens.current
    val channels = listOf(
        DemoChannel(1, "Open Science Network", "Documentary", "Deep Trench Telemetry — Live Feed", 0.68f),
        DemoChannel(2, "Orbital Telemetry TV", "Space", "Low Earth Orbit Horizon Cam", 0.42f),
        DemoChannel(3, "World Cinema Public", "Movies", "Restored 1920s Silent Classics", 0.25f),
        DemoChannel(4, "Studio Acoustics", "Music", "Midnight Ambient Session", 0.81f),
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = tokens.screenEdgePadding, end = tokens.screenEdgePadding, top = 12.dp, bottom = 112.dp),
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(MythosColors.LivePulse))
                Text("Live TV & EPG", style = MaterialTheme.typography.displaySmall)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Add your own M3U8 playlist, Xtream server, or XMLTV guide in Settings → Sources.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(22.dp))
        }

        items(channels, key = { it.number }) { ch ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onPlayChannel)
                    .padding(vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${ch.number.toString().padStart(2, '0')}  ${ch.name}", style = MaterialTheme.typography.titleMedium)
                    Text(ch.category.uppercase(), style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                }
                Spacer(Modifier.height(5.dp))
                Text("NOW · ${ch.nowPlaying}", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                HairlineProgressBar(progress = ch.progress)
            }
        }
    }
}
