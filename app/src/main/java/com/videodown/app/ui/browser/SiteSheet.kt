package com.videodown.app.ui.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.videodown.app.ui.icons.AppIcons
import com.videodown.app.ui.theme.VideoDownTheme

/**
 * Opened from the lock button in the address bar: is the connection secure, how many
 * ads/trackers were blocked on this page, and a switch to allow ads on this site.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteSheet(
    tab: TabInfo,
    blockedCount: Int,
    blockerOn: Boolean,
    siteAllowed: Boolean,
    onDismiss: () -> Unit,
    onSetSiteAllowed: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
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
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(tab.host, style = MaterialTheme.typography.headlineSmall, color = colors.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
            Spacer8()

            InfoRow(
                icon = if (tab.isSecure) AppIcons.Lock else AppIcons.LockOpen,
                title = if (tab.isSecure) "Connection is secure" else "Connection is not secure",
                subtitle = if (tab.isSecure) "Information you send to this site is private."
                else "Don't enter passwords or payment details on this site.",
            )
            HorizontalDivider(color = colors.outlineVariant)

            val active = blockerOn && !siteAllowed
            InfoRow(
                icon = AppIcons.Shield,
                title = when {
                    !blockerOn -> "Ad blocker is off"
                    siteAllowed -> "Ads allowed on this site"
                    blockedCount == 1 -> "1 ad or tracker blocked"
                    else -> "$blockedCount ads and trackers blocked"
                },
                subtitle = if (active) "On this page" else "Nothing is blocked here",
                accent = active && blockedCount > 0,
            )

            if (blockerOn) {
                // The whole row is the switch (big touch target).
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .toggleable(value = !siteAllowed, role = Role.Switch) { block -> onSetSiteAllowed(!block) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(Modifier.weight(1f).padding(start = 40.dp)) {
                        Text("Block ads on this site", style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                        Text("Turn off if the site doesn't work right. The page reloads.",
                            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                    Switch(
                        checked = !siteAllowed,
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
            HorizontalDivider(color = colors.outlineVariant)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(role = Role.Button, onClick = onOpenSettings),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(AppIcons.Settings, contentDescription = null, tint = VideoDownTheme.extra.icon)
                Text("Ad blocker settings", style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            }
        }
    }
}

@Composable
private fun Spacer8() = Box(Modifier.size(8.dp))

@Composable
private fun InfoRow(icon: ImageVector, title: String, subtitle: String, accent: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier
                .size(24.dp)
                .background(androidx.compose.ui.graphics.Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (accent) colors.primary else VideoDownTheme.extra.icon)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}
