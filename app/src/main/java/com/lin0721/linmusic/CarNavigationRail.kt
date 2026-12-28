package com.lin0721.linmusic

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.lin0721.linmusic.core.i18n.S
import com.lin0721.linmusic.core.ui.icons.MelodiaIcons
import com.lin0721.linmusic.core.ui.theme.MelodiaColors

internal val CarTopNavigationHeight = 48.dp
internal val LocalCarTopNavigationVisible = compositionLocalOf { false }

@Composable
internal fun CarTopNavigation(
    currentScreen: Screen,
    activeTab: Screen,
    isLocalMode: Boolean,
    avatarUrl: String?,
    onOpenProfile: () -> Unit,
    onNavigate: (Screen) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settingsSelected = currentScreen == Screen.Settings ||
        currentScreen == Screen.Equalizer || currentScreen == Screen.AiGuideSettings
    val libraryScreen = if (isLocalMode) Screen.LocalPlaylists else Screen.Library
    val nav = S.nav
    BoxWithConstraints(modifier.fillMaxWidth().height(CarTopNavigationHeight)) {
        // With unusually large UI scaling or a narrow docked pane, hide labels before shrinking targets.
        val showLabels = maxWidth >= 320.dp
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TopNavButton(
                icon = if (activeTab == Screen.Home && !settingsSelected) MelodiaIcons.HomeFilled else MelodiaIcons.Home,
                label = nav.tabHome, selected = activeTab == Screen.Home && !settingsSelected,
                showLabel = showLabels, onClick = { onNavigate(Screen.Home) }, modifier = Modifier.weight(1f)
            )
            TopNavButton(
                icon = MelodiaIcons.Search, label = nav.tabSearch,
                selected = activeTab == Screen.Search && !settingsSelected,
                showLabel = showLabels, onClick = { onNavigate(Screen.Search) }, modifier = Modifier.weight(1f)
            )
            TopNavButton(
                icon = MelodiaIcons.Library, label = nav.tabLibrary,
                selected = activeTab == libraryScreen && !settingsSelected,
                showLabel = showLabels, onClick = { onNavigate(libraryScreen) }, modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier.width(44.dp).fillMaxHeight().clickable(role = Role.Button, onClick = onOpenProfile),
                contentAlignment = Alignment.Center
            ) {
                if (!avatarUrl.isNullOrBlank()) {
                    AsyncImage(model = avatarUrl, contentDescription = S.home.userAvatarDesc,
                        modifier = Modifier.size(30.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                } else {
                    Icon(MelodiaIcons.Person, contentDescription = S.home.userAvatarDesc,
                        tint = MelodiaColors.TextSecondary, modifier = Modifier.size(24.dp))
                }
            }
            TopNavButton(
                icon = MelodiaIcons.Settings, label = "设置", selected = settingsSelected,
                showLabel = false, onClick = onSettings, modifier = Modifier.width(44.dp)
            )
        }
    }
}

@Composable
private fun TopNavButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (selected) MelodiaColors.Accent else MelodiaColors.TextPrimary
    Row(
        modifier = modifier.fillMaxHeight().selectable(selected = selected, role = Role.Tab, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = if (showLabel) null else label, tint = tint, modifier = Modifier.size(21.dp))
        if (showLabel) {
            Spacer(Modifier.width(5.dp))
            Text(label, color = tint, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
