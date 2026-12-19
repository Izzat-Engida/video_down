package com.videodown.app.ui.downloads

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.videodown.app.data.DownloadItem
import com.videodown.app.data.DownloadState
import com.videodown.app.detect.rememberThumbnail
import com.videodown.app.ui.components.DurationChip
import com.videodown.app.ui.components.ProgressRing
import com.videodown.app.ui.components.RoundIconButton
import com.videodown.app.ui.components.Thumbnail
import com.videodown.app.ui.components.formatMb
import com.videodown.app.ui.icons.AppIcons
import com.videodown.app.ui.theme.VideoDownTheme

@Composable
fun DownloadsScreen(
    active: List<DownloadItem>,
    done: List<DownloadItem>,
    onTogglePause: (Long) -> Unit,
    onCancel: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onPlay: (DownloadItem) -> Unit,
    onShare: (DownloadItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val running = active.count { it.state == DownloadState.Running || it.state == DownloadState.Queued }
    var confirmDelete by remember { mutableStateOf<DownloadItem?>(null) }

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
                IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp)) {
                    Icon(AppIcons.Settings, "Settings", tint = VideoDownTheme.extra.icon)
                }
            }
        }

        if (active.isEmpty() && done.isEmpty()) {
            item { EmptyState() }
        }

        items(active, key = { it.id }) { d ->
            ActiveCard(
                d,
                onTogglePause = { onTogglePause(d.id) },
                onCancel = { onCancel(d.id) },
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        if (done.isNotEmpty()) {
            item {
                Text(
                    "Saved in Movies/VideoDown",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp).semantics { heading() },
                )
            }
            items(done, key = { it.id }) { d ->
                SavedRow(d, onPlay = { onPlay(d) }, onShare = { onShare(d) }, onDelete = { confirmDelete = d })
            }
        }
    }

    confirmDelete?.let { d ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this video?") },
            text = { Text("\"${d.fileName}\" will be removed from your phone.") },
            confirmButton = {
                TextButton(onClick = { onDelete(d.id); confirmDelete = null }) {
                    Text("Delete", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Keep", color = colors.onSurface) }
            },
            containerColor = colors.surface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun ActiveCard(d: DownloadItem, onTogglePause: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val moving = d.state == DownloadState.Running || d.state == DownloadState.Queued
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, if (d.state == DownloadState.Failed) colors.error.copy(alpha = 0.5f) else colors.outline),
    ) {
        Row(
            Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ProgressRing(
                progress = d.progress,
                color = when (d.state) {
                    DownloadState.Running -> colors.primary
                    DownloadState.Failed -> colors.error
                    else -> VideoDownTheme.extra.paused
                },
                label = "${d.fileName}, ${d.percent} percent",
                showPercent = d.sizeKnown,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(d.fileName, style = MaterialTheme.typography.titleSmall, color = colors.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    statusLine(d),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (d.state == DownloadState.Failed) colors.error else colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            RoundIconButton(
                icon = when {
                    moving -> AppIcons.Pause
                    d.state == DownloadState.Failed -> AppIcons.Reload
                    else -> AppIcons.PlayOutline
                },
                contentDescription = when {
                    moving -> "Pause download"
                    d.state == DownloadState.Failed -> "Retry download"
                    else -> "Resume download"
                },
                onClick = onTogglePause,
                tint = colors.onSurface,
            )
            IconButton(onClick = onCancel, modifier = Modifier.size(48.dp)) {
                Icon(AppIcons.Close, "Cancel download", tint = VideoDownTheme.extra.icon)
            }
        }
    }
}

private fun statusLine(d: DownloadItem): String {
    val progress = when {
        d.isStream && d.partsTotal > 0 -> "${d.partsDone} of ${d.partsTotal} parts · ${d.downloadedMb.toInt()} MB"
        d.isStream -> "Reading the stream…"
        d.totalMb > 0f -> "${d.downloadedMb.toInt()} of ${formatMb(d.totalMb)} MB"
        else -> "${d.downloadedMb.toInt()} MB"
    }
    return when (d.state) {
        DownloadState.Queued -> "Waiting to start…"
        DownloadState.Paused -> "Paused · $progress"
        DownloadState.Failed -> d.error ?: "Failed"
        DownloadState.Running -> d.note ?: "$progress · ${"%.1f".format(d.speedMbPerSec)} MB/s"
        DownloadState.Done -> "Saved"
    }
}

@Composable
private fun SavedRow(d: DownloadItem, onPlay: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "Play", onClick = onPlay)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Thumbnail(d.thumbColor, image = rememberThumbnail(d.thumb)) { DurationChip(d.durationLabel) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(d.fileName, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(d.quality, "${formatMb(d.totalMb)} MB", d.savedLabel).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                    Icon(AppIcons.More, "More options for ${d.fileName}", tint = colors.onSurface)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = colors.surfaceVariant) {
                    DropdownMenuItem(
                        text = { Text("Play") },
                        leadingIcon = { Icon(AppIcons.PlayOutline, null) },
                        onClick = { menu = false; onPlay() },
                    )
                    DropdownMenuItem(
                        text = { Text("Share") },
                        leadingIcon = { Icon(AppIcons.Share, null) },
                        onClick = { menu = false; onShare() },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = colors.error) },
                        leadingIcon = { Icon(AppIcons.Close, null, tint = colors.error) },
                        onClick = { menu = false; onDelete() },
                    )
                }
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
