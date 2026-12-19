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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.videodown.app.ui.icons.AppIcons
import com.videodown.app.ui.theme.VideoDownTheme

/**
 * The bottom browser bar from the design: Back · address field · Downloads (with badge) · Tabs.
 * It sits at the bottom so the address and downloads are reachable with one thumb.
 */
@Composable
fun BrowserBar(
    url: String?,                       // null = show "Search or type a URL"
    downloadsSelected: Boolean,
    activeDownloads: Int,
    onBack: () -> Unit,
    onSubmitUrl: (String) -> Unit,
    onAddressClick: (() -> Unit)?,      // when set, tapping the field calls this instead of editing
    onDownloads: () -> Unit,
    onTabs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.background(colors.background).windowInsetsPadding(WindowInsets.navigationBars)) {
        HorizontalDivider(color = colors.outlineVariant)
        Row(
            Modifier
                .fillMaxWidth()
                .height(80.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(AppIcons.Back, "Back", tint = VideoDownTheme.extra.icon)
            }

            AddressField(
                url = url,
                onSubmit = onSubmitUrl,
                onClickInstead = onAddressClick,
                modifier = Modifier.weight(1f),
            )

            Box(contentAlignment = Alignment.Center) {
                IconButton(
                    onClick = onDownloads,
                    modifier = Modifier
                        .size(48.dp)
                        .background(if (downloadsSelected) colors.primaryContainer else colors.background, CircleShape),
                ) {
                    Icon(
                        AppIcons.Download,
                        contentDescription = if (activeDownloads > 0) "Downloads, $activeDownloads active" else "Downloads",
                        tint = if (downloadsSelected) colors.primary else VideoDownTheme.extra.icon,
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
                        .border(2.dp, VideoDownTheme.extra.icon, RoundedCornerShape(6.dp))
                        .semantics { contentDescription = "Tabs, 1 open" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("1", style = MaterialTheme.typography.labelSmall, color = VideoDownTheme.extra.icon)
                }
            }
        }
    }
}

@Composable
private fun AddressField(
    url: String?,
    onSubmit: (String) -> Unit,
    onClickInstead: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var editing by remember { mutableStateOf(false) }
    var hadFocus by remember { mutableStateOf(false) }
    var text by remember(url) { mutableStateOf(url.orEmpty()) }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    val shell = modifier
        .height(48.dp)
        .background(colors.surfaceVariant, CircleShape)
        .padding(horizontal = 16.dp)

    if (editing) {
        LaunchedEffect(Unit) { focus.requestFocus() }
        Box(shell, contentAlignment = Alignment.CenterStart) {
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = {
                    onSubmit(text)
                    editing = false
                    focusManager.clearFocus()
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .onFocusChanged {
                        // The field reports "not focused" once before it gains focus; ignore that one.
                        if (it.isFocused) hadFocus = true else if (hadFocus) { editing = false; hadFocus = false }
                    }
                    .semantics { contentDescription = "Address" },
            )
        }
    } else {
        Row(
            shell.clickable(role = Role.Button, onClickLabel = "Edit address") {
                if (onClickInstead != null) onClickInstead() else editing = true
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                if (url == null) AppIcons.Search else AppIcons.Lock,
                contentDescription = if (url == null) null else "Secure connection",
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = url?.substringBefore('/') ?: "Search or type a URL",
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize * 0.94f),
                color = if (url == null) colors.onSurfaceVariant else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
