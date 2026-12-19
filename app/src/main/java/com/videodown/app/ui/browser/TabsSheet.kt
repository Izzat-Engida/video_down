package com.videodown.app.ui.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.videodown.app.ui.icons.AppIcons
import com.videodown.app.ui.theme.VideoDownTheme

/**
 * Opened by the Tabs button. Page actions on top (Forward, New tab, Share, Settings),
 * the list of open tabs below. The bottom bar has no room for more buttons.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabsSheet(
    tabs: List<TabInfo>,
    currentId: Long,
    onDismiss: () -> Unit,
    onSelect: (Long) -> Unit,
    onClose: (Long) -> Unit,
    onNewTab: () -> Unit,
    onForward: () -> Unit,
    onShare: () -> Unit,
    onSettings: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val current = tabs.firstOrNull { it.id == currentId }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        scrimColor = colors.scrim,
    ) {
        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SheetAction(AppIcons.Forward, "Forward", enabled = current?.canGoForward == true, onClick = onForward)
                SheetAction(AppIcons.Plus, "New tab", onClick = onNewTab)
                SheetAction(AppIcons.Share, "Share", enabled = current?.isHome == false, onClick = onShare)
                SheetAction(AppIcons.Settings, "Settings", onClick = onSettings)
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "Tabs (${tabs.size})",
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                modifier = Modifier.padding(bottom = 8.dp).semantics { heading() },
            )
            LazyColumn(Modifier.heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(tabs, key = { it.id }) { tab ->
                    TabRow(
                        tab = tab,
                        isCurrent = tab.id == currentId,
                        onSelect = { onSelect(tab.id) },
                        onClose = { onClose(tab.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .width(80.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp)
            .alpha(if (enabled) 1f else 0.38f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(48.dp)
                .background(colors.surfaceVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = VideoDownTheme.extra.icon)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurface)
    }
}

@Composable
private fun TabRow(tab: TabInfo, isCurrent: Boolean, onSelect: () -> Unit, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(MaterialTheme.shapes.small)
            .background(if (isCurrent) colors.primaryContainer else Color.Transparent)
            .border(2.dp, if (isCurrent) colors.primary else Color.Transparent, MaterialTheme.shapes.small)
            .semantics { selected = isCurrent }
            .clickable(role = Role.Tab, onClickLabel = "Switch to this tab", onClick = onSelect)
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(40.dp)
                .background(colors.surfaceVariant, MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) {
            if (tab.isHome) {
                Icon(AppIcons.Home, contentDescription = null, tint = VideoDownTheme.extra.icon, modifier = Modifier.size(20.dp))
            } else {
                Text(
                    tab.host.firstOrNull()?.uppercase() ?: "?",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface,
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(tab.displayTitle, style = MaterialTheme.typography.titleSmall, color = colors.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (tab.isHome) "Home" else tab.host, style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
            Icon(AppIcons.Close, contentDescription = "Close ${tab.displayTitle}", tint = VideoDownTheme.extra.icon)
        }
    }
}
