package com.videodown.app.ui.browser

import android.net.Uri
import android.webkit.CookieManager
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.videodown.app.data.DetectedVideo
import com.videodown.app.data.QualityOption
import com.videodown.app.ui.components.formatSize
import com.videodown.app.ui.icons.AppIcons

/**
 * Plays a detected video in a small window before downloading it, so you can check it's the
 * right one. Uses the same cookies / Referer as the page so protected files still play.
 */
@Composable
fun VideoPreviewDialog(
    video: DetectedVideo,
    option: QualityOption,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = MaterialTheme.shapes.large,
            color = colors.surface,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(MaterialTheme.shapes.small)
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!failed) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setVideoURI(Uri.parse(option.url), previewHeaders(video, option.url))
                                    setOnPreparedListener { mp ->
                                        ready = true
                                        mp.isLooping = true
                                        start()
                                    }
                                    setOnErrorListener { _, _, _ -> failed = true; true }
                                }
                            },
                            onRelease = { it.stopPlayback() },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (!ready && !failed) CircularProgressIndicator(color = colors.primary)
                    if (failed) {
                        Text(
                            if (video.format == "DASH") "DASH streams can't be previewed yet."
                            else "This video can't be previewed here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }

                Column {
                    Text(video.fileName, style = MaterialTheme.typography.titleSmall, color = colors.onSurface,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(option.label, video.format, option.sizeMb?.let { (if (option.approx) "~" else "") + formatSize(it) }.orEmpty(), video.durationLabel)
                            .filter { it.isNotBlank() }.distinct().joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = CircleShape,
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline),
                    ) {
                        Text("Close", style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
                    }
                    Button(
                        onClick = onDownload,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                    ) {
                        Icon(AppIcons.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Download", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

private fun previewHeaders(video: DetectedVideo, url: String): Map<String, String> {
    val h = HashMap(video.headers)
    if (h.keys.none { it.equals("Referer", true) } && video.pageUrl.isNotEmpty()) h["Referer"] = video.pageUrl
    CookieManager.getInstance().getCookie(url)?.let { h["Cookie"] = it }
    return h
}
