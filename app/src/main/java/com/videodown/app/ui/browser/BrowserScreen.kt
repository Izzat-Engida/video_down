package com.videodown.app.ui.browser

import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.videodown.app.data.DetectedVideo
import com.videodown.app.data.QualityOption
import com.videodown.app.ui.components.RoundIconButton
import com.videodown.app.detect.rememberThumbnail
import com.videodown.app.ui.components.PreviewThumbnail
import com.videodown.app.ui.components.formatSize
import com.videodown.app.ui.icons.AppIcons

/**
 * Browser screen: the Home page for a new tab, otherwise the tab's live WebView.
 * The "Video found" card floats above the bottom bar when the page has videos
 * (filled by real detection in Step 3).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    tab: TabInfo,
    webView: WebView?,
    detected: List<DetectedVideo>,
    cardVisible: Boolean,
    onSearch: () -> Unit,
    onOpen: (String) -> Unit,
    onRetry: () -> Unit,
    onDismissCard: () -> Unit,
    onShowCard: () -> Unit,
    onDownload: (DetectedVideo, QualityOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Pair<DetectedVideo, QualityOption>?>(null) }

    Box(modifier.fillMaxSize()) {
        if (tab.isHome || webView == null) {
            HomePage(onSearch = onSearch, onOpen = onOpen)
        } else {
            key(webView) { WebPage(webView, Modifier.fillMaxSize()) }
        }

        tab.error?.let { ErrorPanel(it, onRetry, Modifier.fillMaxSize()) }

        val main = detected.firstOrNull()
        if (!cardVisible && main != null && !tab.isHome && tab.error == null) {
            // Card closed: a small button keeps the videos one tap away.
            Surface(
                onClick = onShowCard,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .height(48.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(AppIcons.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(
                        if (detected.size == 1) "1 video" else "${detected.size} videos",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
        if (cardVisible && main != null && !tab.isHome && tab.error == null) {
            VideoFoundCard(
                video = main,
                moreCount = detected.size - 1,
                onDismiss = onDismissCard,
                onDownload = { onDownload(main, it) },
                onShowAll = { showAll = true },
                onPreview = { preview = main to it },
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
                host = tab.host,
                onDownload = { v -> onDownload(v, v.options.first()) },
                onPreview = { v -> preview = v to v.options.first() },
                onDownloadAll = {
                    detected.forEach { onDownload(it, it.options.first()) }
                    showAll = false
                },
            )
        }
    }

    preview?.let { (video, option) ->
        VideoPreviewDialog(
            video = video,
            option = option,
            onDismiss = { preview = null },
            onDownload = {
                preview = null
                showAll = false
                onDownload(video, option)
            },
        )
    }
}

@Composable
private fun ErrorPanel(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.background(colors.background), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(AppIcons.Globe, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(48.dp))
            Text("Can't open this page", style = MaterialTheme.typography.headlineSmall, color = colors.onSurface)
            Text(friendlyError(message), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onRetry,
                modifier = Modifier.height(48.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
            ) {
                Icon(AppIcons.Reload, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text("Try again", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** WebView errors are things like "net::ERR_NAME_NOT_RESOLVED"; say what they mean. */
private fun friendlyError(raw: String): String = when {
    "NAME_NOT_RESOLVED" in raw -> "The address couldn't be found. Check the spelling."
    "INTERNET_DISCONNECTED" in raw -> "You're offline. Check your connection."
    "TIMED_OUT" in raw -> "The site took too long to answer."
    "CONNECTION_REFUSED" in raw -> "The site refused the connection."
    "CLEARTEXT" in raw -> "This site isn't secure and was blocked."
    raw.startsWith("net::") -> "Something went wrong loading the page ($raw)."
    else -> raw
}

@Composable
private fun VideoFoundCard(
    video: DetectedVideo,
    moreCount: Int,
    onDismiss: () -> Unit,
    onDownload: (QualityOption) -> Unit,
    onShowAll: () -> Unit,
    onPreview: (QualityOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val options = video.options.take(4)
    // Stream qualities share one playlist URL, so a choice is identified by URL + quality id.
    fun key(o: QualityOption) = o.url + "#" + o.variantId.orEmpty()
    var picked by rememberSaveable(video.id) { mutableStateOf(key(options.first())) }
    val chosen = options.firstOrNull { key(it) == picked } ?: options.first()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PreviewThumbnail(
                    color = video.thumbColor,
                    image = rememberThumbnail(video.thumbSource()),
                    label = "Preview video",
                    onClick = { onPreview(chosen) },
                )
                Column(Modifier.weight(1f)) {
                    Text("Video found", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                    Text(
                        listOf(video.fileName, video.format, video.durationLabel).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                RoundIconButton(AppIcons.Close, "Dismiss", onDismiss)
            }

            // Quality picker: a radio group, so screen readers announce "1080p, selected".
            // Hidden when there is only one choice (nothing to pick).
            if (options.size > 1) Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { opt ->
                    val on = key(opt) == key(chosen)
                    Column(
                        Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(if (on) colors.primaryContainer else colors.surfaceVariant)
                            .border(2.dp, if (on) colors.primary else Color.Transparent, MaterialTheme.shapes.small)
                            .selectable(selected = on, role = Role.RadioButton) { picked = key(opt) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(opt.label, color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(sizeText(opt.sizeMb, opt.approx), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                            color = colors.onSurfaceVariant)
                    }
                }
            }

            val blocked = video.blockedReason
            Button(
                onClick = { onDownload(chosen) },
                enabled = blocked == null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    disabledContainerColor = colors.surfaceVariant,
                    disabledContentColor = colors.onSurfaceVariant,
                ),
            ) {
                if (blocked == null) {
                    Icon(AppIcons.Download, contentDescription = null, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.size(8.dp))
                }
                Text(
                    when {
                        blocked != null -> blocked
                        chosen.sizeMb != null -> "Download ${chosen.label} · ${sizeText(chosen.sizeMb, chosen.approx)}"
                        else -> "Download ${chosen.label}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
    host: String,
    onDownload: (DetectedVideo) -> Unit,
    onPreview: (DetectedVideo) -> Unit,
    onDownloadAll: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .navigationBarsPadding()
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("${videos.size} videos on this page", style = MaterialTheme.typography.headlineSmall, color = colors.onSurface)
        Text(host, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        videos.forEach { v ->
            val opt = v.options.first()
            Row(
                Modifier.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PreviewThumbnail(
                    color = v.thumbColor,
                    image = rememberThumbnail(v.thumbSource()),
                    label = "Preview ${v.fileName}",
                    onClick = { onPreview(v) },
                )
                Column(Modifier.weight(1f)) {
                    Text(v.fileName, style = MaterialTheme.typography.titleSmall, color = colors.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        v.blockedReason ?: listOf(
                            opt.label,
                            if (v.isStream) "${v.format} stream" else v.format,
                            opt.sizeMb?.let { sizeText(it, opt.approx) }.orEmpty(),
                            v.durationLabel,
                        ).filter { it.isNotBlank() && it != "Stream" }.distinct().joinToString(" · "),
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
            border = BorderStroke(1.dp, colors.outline),
        ) {
            Text("Download all (${videos.size})", style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
        }
    }
}

private fun sizeText(mb: Int?, approx: Boolean = false): String =
    mb?.let { (if (approx) "~" else "") + formatSize(it) } ?: "size ?"
