package com.videodown.app.ui.downloads

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.videodown.app.data.DownloadItem
import com.videodown.app.data.DownloadState
import com.videodown.app.ui.components.DurationChip
import com.videodown.app.ui.components.ProgressRing
import com.videodown.app.ui.components.RoundIconButton
import com.videodown.app.ui.components.Thumbnail
import com.videodown.app.detect.rememberThumbnail
import com.videodown.app.ui.components.formatMb
import com.videodown.app.ui.icons.AppIcons
import com.videodown.app.ui.theme.VideoDownTheme

@Composable
fun DownloadsScreen(
    active: List<DownloadItem>,
    done: List<DownloadItem>,
    onTogglePause: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onPlay: (DownloadItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val running = active.count { it.state == DownloadState.Running }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        item {
            Row(
                Modifier.padding(start = 16.dp, end = 8.dp, top = 24.dp, bottom = 8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Downloads", style = MaterialTheme.typography.displaySmall, color = colors.onBackground,
                        modifier = Modifier.semantics { heading() })
                    Text("$running running · ${done.size} saved", style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant)
                }
                RoundIconButton(AppIcons.Search, "Search downloads", onClick = {})
                IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp)) {
                    Icon(AppIcons.Settings, "Settings", tint = VideoDownTheme.extra.icon)
                }
            }
        }

        if (active.isEmpty() && done.isEmpty()) {
            item { EmptyState() }
        }

        items(active, key = { it.id }) { d ->
            ActiveCard(d, onTogglePause = { onTogglePause(d.id) },
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
        }

        if (done.isNotEmpty()) {
            item {
                Row(
                    Modifier.padding(start = 16.dp, end = 4.dp, top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Saved", style = MaterialTheme.typography.titleMedium, color = colors.onBackground,
                        modifier = Modifier.weight(1f).semantics { heading() })
                    TextButton(onClick = {}, modifier = Modifier.height(48.dp)) {
                        Text("See all", style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
                    }
                }
            }
            items(done, key = { it.id }) { d ->
                SavedRow(d, onPlay = { onPlay(d) })
            }
        }
    }
}

@Composable
private fun ActiveCard(d: DownloadItem, onTogglePause: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val running = d.state == DownloadState.Running
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ProgressRing(
                progress = d.progress,
                color = if (running) colors.primary else VideoDownTheme.extra.paused,
                label = "${d.fileName}, ${d.percent} percent",
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(d.fileName, style = MaterialTheme.typography.titleSmall, color = colors.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(statusLine(d), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            RoundIconButton(
                icon = if (running) AppIcons.Pause else AppIcons.PlayOutline,
                contentDescription = if (running) "Pause download" else "Resume download",
                onClick = onTogglePause,
                tint = colors.onSurface,
            )
        }
    }
}

private fun statusLine(d: DownloadItem): String = when {
    d.state == DownloadState.Paused && d.isStream -> "Paused · HLS · ${d.partsDone} of ${d.partsTotal} parts"
    d.state == DownloadState.Paused -> "Paused · ${formatMb(d.downloadedMb)} of ${formatMb(d.totalMb)} MB"
    else -> "${d.downloadedMb.toInt()} of ${formatMb(d.totalMb)} MB · ${"%.1f".format(d.speedMbPerSec)} MB/s"
}

@Composable
private fun SavedRow(d: DownloadItem, onPlay: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(
            Modifier.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Thumbnail(d.thumbColor, image = rememberThumbnail(d.thumb)) { DurationChip(d.durationLabel) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(d.fileName, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${d.quality} · ${formatMb(d.totalMb)} MB · ${d.savedLabel}",
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            IconButton(onClick = onPlay, modifier = Modifier.size(48.dp)) {
                Icon(AppIcons.PlayOutline, "Play ${d.fileName}", tint = colors.onSurface)
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
}

@Composable
private fun EmptyState() {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(AppIcons.Download, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(48.dp))
            Text("No downloads yet", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text("Open a page with a video and tap Download.", style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant)
        }
    }
}
