package com.videodown.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.videodown.app.ui.browser.TabInfo
import com.videodown.app.ui.icons.AppIcons
import com.videodown.app.ui.theme.VideoDownTheme

/**
 * The bottom browser bar: Back · address · Downloads · Tabs.
 * While typing an address it becomes one wide field with a Cancel button.
 * A thin lime line on top shows page-load progress.
 */
@Composable
fun BrowserBar(
    tab: TabInfo?,                 // null on the Downloads screen (shows the search placeholder)
    tabCount: Int,
    activeDownloads: Int,
    downloadsSelected: Boolean,
    editing: Boolean,
    canGoBack: Boolean,
    onEditingChange: (Boolean) -> Unit,
    onSubmit: (String) -> Unit,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onStop: () -> Unit,
    onDownloads: () -> Unit,
    onTabs: () -> Unit,
    modifier: Modifier = Modifier,
    blockedCount: Int = 0,
    onSiteInfo: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val icon = VideoDownTheme.extra.icon

    Column(modifier.background(colors.background).windowInsetsPadding(WindowInsets.navigationBars)) {
        if (tab != null && tab.loading && !editing) {
            LinearProgressIndicator(
                progress = { (tab.progress.coerceIn(5, 100)) / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = colors.primary,
                trackColor = colors.outlineVariant,
                drawStopIndicator = {},
                gapSize = 0.dp,
            )
        } else {
            HorizontalDivider(color = colors.outlineVariant, thickness = 2.dp)
        }

        Row(
            Modifier
                .fillMaxWidth()
                .height(78.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (editing) {
                AddressEditor(
                    initial = tab?.url.orEmpty(),
                    onSubmit = { onSubmit(it); onEditingChange(false) },
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onEditingChange(false) }, modifier = Modifier.size(48.dp)) {
                    Icon(AppIcons.Close, "Cancel", tint = icon)
                }
            } else {
            IconButton(onClick = onBack, enabled = canGoBack, modifier = Modifier.size(48.dp)) {
                Icon(AppIcons.Back, "Back", tint = if (canGoBack) icon else icon.copy(alpha = 0.35f))
            }

            AddressPill(
                tab = tab,
                blockedCount = blockedCount,
                onSiteInfo = onSiteInfo,
                onClick = { onEditingChange(true) },
                onReload = onReload,
                onStop = onStop,
                modifier = Modifier.weight(1f),
            )

            Box(contentAlignment = Alignment.Center) {
                IconButton(
                    onClick = onDownloads,
                    modifier = Modifier
                        .size(48.dp)
                        .background(if (downloadsSelected) colors.primaryContainer else Color.Transparent, CircleShape),
                ) {
                    Icon(
                        AppIcons.Download,
                        contentDescription = if (activeDownloads > 0) "Downloads, $activeDownloads active" else "Downloads",
                        tint = if (downloadsSelected) colors.primary else icon,
                    )
                }
                if (!downloadsSelected) {
                    CountBadge(activeDownloads, Modifier.align(Alignment.TopEnd).padding(top = 2.dp))
                }
            }

            IconButton(onClick = onTabs, modifier = Modifier.size(48.dp)) {
                Box(
                    Modifier
                        .size(24.dp)
                        .border(2.dp, icon, RoundedCornerShape(6.dp))
                        .semantics { contentDescription = "Tabs and menu, $tabCount open" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (tabCount > 9) "9+" else "$tabCount", style = MaterialTheme.typography.labelSmall, color = icon)
                }
            }
            }
        }
    }
}

@Composable
private fun AddressPill(
    tab: TabInfo?,
    blockedCount: Int,
    onSiteInfo: () -> Unit,
    onClick: () -> Unit,
    onReload: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val onPage = tab != null && !tab.isHome
    Row(
        modifier
            .height(48.dp)
            .background(colors.surfaceVariant, CircleShape)
            .clickable(role = Role.Button, onClickLabel = "Edit address", onClick = onClick)
            .padding(start = if (onPage) 0.dp else 16.dp, end = if (onPage) 0.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (onPage) 0.dp else 8.dp),
    ) {
        if (!onPage) {
            Icon(AppIcons.Search, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
        } else {
            // Site info: secure or not + ads blocked. The lime number is how many were blocked.
            val secure = tab!!.isSecure
            val label = (if (secure) "Secure site" else "Not secure") +
                (if (blockedCount > 0) ", $blockedCount ads blocked" else "") + ". Site info"
            Box(contentAlignment = Alignment.Center) {
                IconButton(onClick = onSiteInfo, modifier = Modifier.size(48.dp)) {
                    Icon(
                        if (secure) AppIcons.Lock else AppIcons.LockOpen,
                        contentDescription = label,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (blockedCount > 0) {
                    Text(
                        if (blockedCount > 99) "99+" else "$blockedCount",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize * 0.85f),
                        color = colors.onPrimary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 6.dp, end = 2.dp)
                            .background(colors.primary, CircleShape)
                            .padding(horizontal = 4.dp),
                    )
                }
            }
        }
        Text(
            text = if (onPage) tab!!.host else "Search or type a URL",
            style = MaterialTheme.typography.bodyLarge,
            color = if (onPage) colors.onSurface else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onPage) {
            IconButton(onClick = if (tab!!.loading) onStop else onReload, modifier = Modifier.size(48.dp)) {
                Icon(
                    if (tab.loading) AppIcons.Close else AppIcons.Reload,
                    contentDescription = if (tab.loading) "Stop loading" else "Reload",
                    tint = VideoDownTheme.extra.icon,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun AddressEditor(initial: String, onSubmit: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    // Start with the whole URL selected, so typing replaces it (like every browser).
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Box(
        modifier
            .height(48.dp)
            .background(colors.surfaceVariant, CircleShape)
            .border(2.dp, colors.primary, CircleShape)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.text.isEmpty()) {
            Text("Search or type a URL", style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
        }
        BasicTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onGo = { onSubmit(value.text) }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .semantics { contentDescription = "Address" },
        )
    }
}
