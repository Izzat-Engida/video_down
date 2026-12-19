package com.videodown.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.videodown.app.adblock.AdBlocker
import com.videodown.app.ui.icons.AppIcons
import com.videodown.app.ui.theme.VideoDownTheme

/** Step 1: switches work but are not saved yet. Step 6 stores them (DataStore). */
@Composable
fun SettingsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    var wifiOnly by rememberSaveable { mutableStateOf(false) }
    var askQuality by rememberSaveable { mutableStateOf(true) }
    var autoDetect by rememberSaveable { mutableStateOf(true) }
    val adblockOn by AdBlocker.enabled.collectAsStateWithLifecycle()
    val domainCount by AdBlocker.domainCount.collectAsStateWithLifecycle()
    val allowedSites by AdBlocker.allowedSites.collectAsStateWithLifecycle()
    var parallel by rememberSaveable { mutableIntStateOf(3) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.padding(start = 4.dp, top = 8.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(AppIcons.Back, "Back", tint = VideoDownTheme.extra.icon)
            }
        }
        Text(
            "Settings",
            style = MaterialTheme.typography.displaySmall,
            color = colors.onBackground,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() },
        )

        Section("Downloads")
        ValueRow(AppIcons.Folder, "Save to", "Movies/VideoDown", onClick = {})
        ValueRow(AppIcons.Layers, "Downloads at once", "$parallel", onClick = { parallel = parallel % 5 + 1 })
        SwitchRow(AppIcons.Wifi, "Wi-Fi only", "Pause downloads on mobile data", wifiOnly) { wifiOnly = it }
        SwitchRow(AppIcons.Quality, "Ask for quality", "Otherwise the best quality is used", askQuality) { askQuality = it }

        Section("Browser")
        SwitchRow(AppIcons.Radar, "Find videos automatically", "Show the card when a page has videos", autoDetect) { autoDetect = it }

        Section("Ad blocker")
        SwitchRow(AppIcons.Shield, "Block ads and trackers", "Also stops pop-ups and redirects to ad sites", adblockOn) {
            AdBlocker.setEnabled(it)
        }
        ValueRow(
            AppIcons.Layers,
            "Block list",
            if (domainCount > 0) "%,d domains · StevenBlack/hosts (MIT)".format(domainCount) else "Loading…",
            onClick = null,
        )
        ValueRow(
            AppIcons.Globe,
            "Sites allowed to show ads",
            when (allowedSites.size) {
                0 -> "None"
                1 -> "1 site · tap to clear"
                else -> "${allowedSites.size} sites · tap to clear"
            },
            onClick = if (allowedSites.isEmpty()) null else ({ AdBlocker.clearAllowedSites() }),
        )

        Section("About")
        ValueRow(AppIcons.Info, "Version", "0.6.0 (Step 6 preview)", onClick = null)
        Text(
            "Videos protected with DRM can't be downloaded. Only save videos you have the right to keep.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp).semantics { heading() },
    )
}

@Composable
private fun RowShell(icon: ImageVector, modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Column {
        Row(
            modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(icon, contentDescription = null, tint = VideoDownTheme.extra.icon)
            content()
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 56.dp))
    }
}

@Composable
private fun ValueRow(icon: ImageVector, title: String, value: String, onClick: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    val m = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    RowShell(icon, m) {
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    // The whole row is the toggle (bigger touch target); the Switch itself just shows state.
    RowShell(icon, Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onPrimary,
                checkedTrackColor = colors.primary,
                uncheckedThumbColor = colors.onSurfaceVariant,
                uncheckedTrackColor = colors.surfaceVariant,
                uncheckedBorderColor = colors.outline,
            ),
        )
    }
}
