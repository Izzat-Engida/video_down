package com.videodown.app.ui.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.videodown.app.ui.icons.AppIcons
import com.videodown.app.ui.theme.VideoDownTheme

private data class Shortcut(val name: String, val note: String, val url: String)

// Sites with free-to-download videos: good for testing Steps 3–5 legally.
private val shortcuts = listOf(
    Shortcut("Pexels Videos", "Free stock videos", "https://www.pexels.com/videos/"),
    Shortcut("Internet Archive", "Public-domain films", "https://archive.org/details/feature_films"),
    Shortcut("Wikimedia Commons", "Openly licensed clips", "https://commons.wikimedia.org/wiki/Category:Videos"),
    Shortcut("Mixkit", "Free stock footage", "https://mixkit.co/free-stock-video/"),
)

/** What a new tab shows before any page is opened. */
@Composable
fun HomePage(onSearch: () -> Unit, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Spacer(Modifier.height(40.dp))
        Box(
            Modifier
                .size(64.dp)
                .background(colors.primaryContainer, MaterialTheme.shapes.large),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Download, contentDescription = null, tint = colors.primary, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text("VideoDown", style = MaterialTheme.typography.displaySmall, color = colors.onBackground,
            modifier = Modifier.semantics { heading() })
        Text(
            "Open any page. When it has a video, a card appears so you can save it.",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        Surface(
            onClick = onSearch,
            shape = CircleShape,
            color = colors.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(AppIcons.Search, contentDescription = null, tint = colors.onSurfaceVariant)
                Text("Search or type a URL", style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("Free videos to try", style = MaterialTheme.typography.labelMedium, color = colors.primary,
            modifier = Modifier.semantics { heading() })
        shortcuts.forEach { s ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clip(MaterialTheme.shapes.small)
                    .clickable(role = Role.Button, onClickLabel = "Open ${s.name}") { onOpen(s.url) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(48.dp)
                        .background(colors.surfaceVariant, MaterialTheme.shapes.small),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Globe, contentDescription = null, tint = VideoDownTheme.extra.icon)
                }
                Column(Modifier.weight(1f)) {
                    Text(s.name, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                    Text(s.note, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                Icon(AppIcons.Forward, contentDescription = null, tint = colors.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
