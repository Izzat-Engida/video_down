package com.videodown.app.ui.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.videodown.app.data.DetectedVideo
import com.videodown.app.data.FakeData
import com.videodown.app.data.QualityOption
import com.videodown.app.ui.components.RoundIconButton
import com.videodown.app.ui.components.Thumbnail
import com.videodown.app.ui.icons.AppIcons

/**
 * Browser screen. In Step 1 the page is a drawn stand-in; Step 2 puts a real WebView here.
 * The "Video found" card floats above the bottom bar like in the design.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    detected: List<DetectedVideo>,
    cardVisible: Boolean,
    onDismissCard: () -> Unit,
    onDownload: (DetectedVideo, QualityOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAll by rememberSaveable { mutableStateOf(false) }

    Box(modifier.fillMaxSize()) {
        FakePage(Modifier.fillMaxSize())

        val main = detected.firstOrNull()
        if (cardVisible && main != null) {
            VideoFoundCard(
                video = main,
                moreCount = detected.size - 1,
                onDismiss = onDismissCard,
                onDownload = { onDownload(main, it) },
                onShowAll = { showAll = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(8.dp),
            )
        }
    }

    if (showAll) {
        ModalBottomSheet(
            onDismissRequest = { showAll = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            scrimColor = MaterialTheme.colorScheme.scrim,
        ) {
            AllVideosSheet(
                videos = detected,
                onDownload = { v ->
                    onDownload(v, v.options.first())
                },
                onDownloadAll = {
                    detected.forEach { onDownload(it, it.options.first()) }
                    showAll = false
                },
            )
        }
    }
}

/** Stand-in for a web page with a video, matching the design mock. */
@Composable
private fun FakePage(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.verticalScroll(rememberScrollState())) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(colors.surface),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(64.dp)
                    .background(colors.onSurface.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Play, contentDescription = "Play video", tint = colors.onSurface)
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(FakeData.PAGE_TITLE, style = MaterialTheme.typography.headlineSmall, color = colors.onSurface)
            Text(FakeData.PAGE_META, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            listOf(0.88f, 0.72f, 0.8f, 0.6f).forEach { w ->
                Box(
                    Modifier
                        .fillMaxWidth(w)
                        .height(8.dp)
                        .background(colors.surfaceVariant, CircleShape),
                )
            }
        }
        // Room to scroll the page out from under the floating "Video found" card.
        Spacer(Modifier.height(280.dp))
    }
}

@Composable
private fun VideoFoundCard(
    video: DetectedVideo,
    moreCount: Int,
    onDismiss: () -> Unit,
    onDownload: (QualityOption) -> Unit,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var picked by rememberSaveable(video.id) { mutableStateOf(video.options.first().label) }
    val chosen = video.options.firstOrNull { it.label == picked } ?: video.options.first()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .size(48.dp)
                        .background(colors.primaryContainer, MaterialTheme.shapes.small),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.VideoFile, contentDescription = null, tint = colors.onSurface)
                }
                Column(Modifier.weight(1f)) {
                    Text("Video found", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                    Text(
                        "${video.fileName} · ${video.format} · ${video.durationLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                RoundIconButton(AppIcons.Close, "Dismiss", onDismiss)
            }

            // Quality picker: a radio group, so screen readers announce "1080p, selected".
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                video.options.forEach { opt ->
                    val on = opt.label == chosen.label
                    Column(
                        Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(if (on) colors.primaryContainer else colors.surfaceVariant)
                            .border(2.dp, if (on) colors.primary else Color.Transparent, MaterialTheme.shapes.small)
                            .selectable(selected = on, role = Role.RadioButton) { picked = opt.label },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(opt.label, color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium)
                        Text("${opt.sizeMb} MB", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                            color = colors.onSurfaceVariant)
                    }
                }
            }

            Button(
                onClick = { onDownload(chosen) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
            ) {
                Icon(AppIcons.Download, contentDescription = null, modifier = Modifier.size(24.dp))
                Spacer(Modifier.size(8.dp))
                Text("Download ${chosen.label} · ${chosen.sizeMb} MB", style = MaterialTheme.typography.labelLarge)
            }

            if (moreCount > 0) {
                TextButton(onClick = onShowAll, modifier = Modifier.align(Alignment.CenterHorizontally).height(48.dp)) {
                    Text(
                        "$moreCount more video${if (moreCount > 1) "s" else ""} on this page",
                        style = MaterialTheme.typography.labelMedium.copy(textDecoration = TextDecoration.Underline),
                        color = colors.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun AllVideosSheet(
    videos: List<DetectedVideo>,
    onDownload: (DetectedVideo) -> Unit,
    onDownloadAll: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .navigationBarsPadding()
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("${videos.size} videos on this page", style = MaterialTheme.typography.headlineSmall, color = colors.onSurface)
        Text(FakeData.PAGE_HOST, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        videos.forEach { v ->
            val opt = v.options.first()
            Row(
                Modifier.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Thumbnail(v.thumbColor) {
                    Icon(AppIcons.Play, null, tint = Color.White, modifier = Modifier.size(16.dp).align(Alignment.Center))
                }
                Column(Modifier.weight(1f)) {
                    Text(v.fileName, style = MaterialTheme.typography.titleSmall, color = colors.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (v.isStream) "Stream (${v.format}) · up to ${opt.label} · ~${opt.sizeMb} MB"
                        else "${opt.label} · ${v.format} · ${opt.sizeMb} MB",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                RoundIconButton(
                    AppIcons.Download, "Download ${v.fileName}", { onDownload(v) },
                    container = colors.primary, tint = colors.onPrimary,
                )
            }
        }
        OutlinedButton(
            onClick = onDownloadAll,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .height(48.dp),
            shape = CircleShape,
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline),
        ) {
            Text("Download all (${videos.size})", style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
        }
    }
}
