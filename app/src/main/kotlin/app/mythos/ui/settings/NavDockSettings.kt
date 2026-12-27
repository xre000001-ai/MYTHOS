package app.mythos.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.core.designsystem.components.DockDestination
import app.mythos.core.designsystem.components.DockOrbTone
import app.mythos.core.designsystem.components.MythosPillDock
import app.mythos.core.model.NuvioExtendedSettings
import kotlin.math.roundToInt

/**
 * Four bars in one tap. The middle one is the dock exactly as it shipped, so "Standard" is always a
 * way back to what the app looked like before this screen.
 */
private enum class DockPreset(
    val label: String,
    val heightDp: Int,
    val orbDp: Int,
    val gapDp: Int,
    val widthPercent: Int,
) {
    COMPACT("Compact", 52, 52, 44, 90),
    STANDARD("Standard", 64, 64, 52, 100),
    LARGE("Large", 74, 78, 58, 100),
    MINIMAL("Minimal", 48, 44, 40, 82);

    fun applyTo(settings: NuvioExtendedSettings): NuvioExtendedSettings = settings.copy(
        navDockHeightDp = heightDp,
        navOrbSizeDp = orbDp,
        navDockGapDp = gapDp,
        navDockWidthPercent = widthPercent,
    )

    companion object {
        val ALL = DockPreset.entries.toList()

        /**
         * The preset the current numbers came from, or null when they are hand-tuned. It used to
         * fall back to Standard, which meant a bar tuned by hand claimed to be Standard and the
         * only chip that was lit was the one that had never been chosen.
         */
        fun matching(settings: NuvioExtendedSettings): DockPreset? = ALL.firstOrNull {
            it.heightDp == settings.navDockHeightDp &&
                it.orbDp == settings.navOrbSizeDp &&
                it.gapDp == settings.navDockGapDp &&
                it.widthPercent == settings.navDockWidthPercent
        }
    }
}

/**
 * The navigation bar's own controls: how tall it is, how much of the width it takes, how big the orb
 * is and how far it rises, its colour, the gap it sits in, the corner, and whether the captions are
 * there at all.
 *
 * Everything here writes into [NuvioExtendedSettings] and the dock reads it back on the next
 * recomposition, so the preview above the sliders is not a drawing of the bar — it is the bar.
 *
 * The defaults are the dock exactly as it was drawn before any of this existed, which is why the
 * first thing on the card is a Reset: nothing can be lost by exploring.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NavDockTuningCard(
    ext: NuvioExtendedSettings,
    accent: Color,
    isTablet: Boolean,
    surfaceColor: Color,
    /** Whether the real dock carries a Live TV tab, so the preview shows the bar it will draw. */
    showLiveTv: Boolean,
    onUpdate: ((NuvioExtendedSettings) -> NuvioExtendedSettings) -> Unit,
) {
    val pad = if (isTablet) 20.dp else 16.dp
    val defaults = remember { NuvioExtendedSettings() }

    NuvioSettingsCard(surfaceColor = surfaceColor) {
        Column(modifier = Modifier.padding(horizontal = pad, vertical = 10.dp)) {

            DockPreview(ext = ext, accent = accent, showLiveTv = showLiveTv)

            // One tap to the answer most people want: the bar in portrait is a tall, full-width
            // thing, and getting it out of the way should not be seven sliders.
            NuvioChipGroup(
                title = "Quick Size",
                options = DockPreset.ALL,
                selected = DockPreset.matching(ext),
                labelOf = { it.label },
                accent = accent,
                showDivider = true,
            ) { preset -> onUpdate { preset.applyTo(it) } }

            // Swatches, not a list of colour names: a colour is easier to pick than to read. The
            // name of the one that is on sits beside the title so the choice is still stated.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Orb Colour", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    DockOrbTone.byIndex(ext.navOrbToneIndex).label,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                )
            }
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Wrapped, not scrolled: eight 30dp swatches plus their gaps are 310dp, which is
                // wider than the gutter of a 360dp phone, and the last two used to be off-screen.
                DockOrbTone.ALL.forEachIndexed { index, tone ->
                    val selected = ext.navOrbToneIndex == index
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(tone.base))
                            .then(
                                if (selected) {
                                    Modifier.border(2.dp, Color.White, CircleShape)
                                } else {
                                    Modifier.border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                },
                            )
                            .clickable { onUpdate { it.copy(navOrbToneIndex = index) } },
                    )
                }
            }

            DockSlider(
                title = "Orb Size",
                value = ext.navOrbSizeDp,
                range = 40..96,
                suffix = "dp",
                accent = accent,
            ) { v -> onUpdate { it.copy(navOrbSizeDp = v) } }

            NuvioChipGroup(
                title = "Orb Size Presets",
                options = listOf(48, 56, 64, 76, 88),
                selected = ext.navOrbSizeDp,
                labelOf = { "$it dp" },
                accent = accent,
                showDivider = true,
            ) { v -> onUpdate { it.copy(navOrbSizeDp = v) } }

            DockSlider(
                title = "Orb Lift",
                value = ext.navOrbLiftDp,
                range = -12..30,
                suffix = "dp",
                accent = accent,
            ) { v -> onUpdate { it.copy(navOrbLiftDp = v) } }

            DockSlider(
                title = "Bar Height",
                value = ext.navDockHeightDp,
                range = 48..84,
                suffix = "dp",
                accent = accent,
            ) { v -> onUpdate { it.copy(navDockHeightDp = v) } }

            NuvioChipGroup(
                title = "Bar Height Presets",
                options = listOf(52, 58, 64, 72, 80),
                selected = ext.navDockHeightDp,
                labelOf = { "$it dp" },
                accent = accent,
                showDivider = true,
            ) { v -> onUpdate { it.copy(navDockHeightDp = v) } }

            // The portrait complaint: the bar ran edge to edge. This is the control for it.
            DockSlider(
                title = "Bar Width",
                value = ext.navDockWidthPercent,
                range = 70..100,
                suffix = "%",
                accent = accent,
            ) { v -> onUpdate { it.copy(navDockWidthPercent = v) } }

            NuvioChipGroup(
                title = "Bar Width Presets",
                options = listOf(78, 86, 92, 100),
                selected = ext.navDockWidthPercent,
                labelOf = { "$it%" },
                accent = accent,
                showDivider = true,
            ) { v -> onUpdate { it.copy(navDockWidthPercent = v) } }

            DockSlider(
                title = "Gap Around Orb",
                value = ext.navDockGapDp,
                range = 30..80,
                suffix = "dp",
                accent = accent,
            ) { v -> onUpdate { it.copy(navDockGapDp = v) } }

            DockSlider(
                title = "Corner Radius",
                value = ext.navDockCornerDp,
                range = 0..32,
                suffix = "dp",
                accent = accent,
            ) { v -> onUpdate { it.copy(navDockCornerDp = v) } }

            DockToggle(
                title = "Captions Under Icons",
                checked = ext.navDockLabels,
                accent = accent,
            ) { v -> onUpdate { it.copy(navDockLabels = v) } }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "Reset to the dock as it shipped",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(0.7.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                    .clickable {
                        onUpdate {
                            it.copy(
                                navDockHeightDp = defaults.navDockHeightDp,
                                navOrbSizeDp = defaults.navOrbSizeDp,
                                navOrbLiftDp = defaults.navOrbLiftDp,
                                navDockGapDp = defaults.navDockGapDp,
                                navDockWidthPercent = defaults.navDockWidthPercent,
                                navDockCornerDp = defaults.navDockCornerDp,
                                navDockLabels = defaults.navDockLabels,
                                navOrbToneIndex = defaults.navOrbToneIndex,
                            )
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

/**
 * The bar itself, at the values being edited. Not a drawing: the same [MythosPillDock] the nav host
 * draws, with nothing to navigate to.
 */
@Composable
private fun DockPreview(ext: NuvioExtendedSettings, accent: Color, showLiveTv: Boolean) {
    // The same five tabs the nav host builds, minus Live TV when it is switched off: a preview that
    // always shows a tab the real bar does not have is a preview of a different bar.
    val sample = remember(showLiveTv) {
        buildList {
            add(DockDestination("preview_home", "Home", Icons.Rounded.Home))
            add(DockDestination("preview_search", "Search", Icons.Rounded.Search))
            if (showLiveTv) {
                add(DockDestination("preview_live", "Live", Icons.Rounded.LiveTv))
            }
            add(DockDestination("preview_library", "Library", Icons.Rounded.Bookmark))
            add(DockDestination("preview_settings", "Settings", Icons.Rounded.Settings))
        }
    }
    Column(modifier = Modifier.padding(bottom = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Live Preview",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
            Text(
                "${ext.navDockWidthPercent}% · ${ext.navDockHeightDp}dp · orb ${ext.navOrbSizeDp}dp",
                style = MaterialTheme.typography.labelSmall,
                color = accent,
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(16.dp))
                // A stand-in for the page the dock floats over, dark enough that the bar reads the
                // way it will on an OLED screen.
                .background(Color(0xFF0A0C12))
                .border(0.7.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            MythosPillDock(
                destinations = sample,
                currentRoute = "preview_home",
                onSelect = {},
                onCenterAction = {},
                transparent = ext.navDockTransparent,
                pillHeight = ext.navDockHeightDp.dp,
                orbSize = ext.navOrbSizeDp.dp,
                orbLift = ext.navOrbLiftDp.dp,
                gap = ext.navDockGapDp.dp,
                cornerRadius = ext.navDockCornerDp.dp,
                widthFraction = ext.navDockWidthPercent / 100f,
                labels = ext.navDockLabels,
                orbTone = DockOrbTone.byIndex(ext.navOrbToneIndex),
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

/**
 * A labelled slider that commits on release. The draft is kept locally so dragging does not write to
 * DataStore on every frame, and keyed on the stored value so a Reset moves the thumb back.
 */
@Composable
private fun DockSlider(
    title: String,
    value: Int,
    range: IntRange,
    suffix: String,
    accent: Color,
    onChange: (Int) -> Unit,
) {
    var draft by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
        Text(
            "${draft.roundToInt()}$suffix",
            style = MaterialTheme.typography.labelMedium,
            color = accent,
        )
    }
    Slider(
        value = draft,
        onValueChange = { draft = it },
        onValueChangeFinished = {
            val rounded = draft.roundToInt().coerceIn(range.first, range.last)
            draft = rounded.toFloat()
            onChange(rounded)
        },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        colors = SliderDefaults.colors(
            thumbColor = accent,
            activeTrackColor = accent,
            inactiveTrackColor = Color.White.copy(alpha = 0.14f),
        ),
    )
}

@Composable
private fun DockToggle(
    title: String,
    checked: Boolean,
    accent: Color,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent),
        )
    }
}
