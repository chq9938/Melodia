package com.lin0721.linmusic

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lin0721.linmusic.core.i18n.S
import com.lin0721.linmusic.core.preferences.BottomBarItem
import com.lin0721.linmusic.core.preferences.BottomBarItemSetting
import com.lin0721.linmusic.core.ui.components.localizedTitle
import com.lin0721.linmusic.core.ui.icons.MelodiaIcons
import com.lin0721.linmusic.core.ui.icons.Download
import com.lin0721.linmusic.core.ui.theme.MelodiaColors

internal val CarTopNavigationHeight = 48.dp
internal val LocalCarTopNavigationVisible = compositionLocalOf { false }
internal val LocalCarNavigationLayout = compositionLocalOf { false }
internal val LocalCarTopSearchVisible = compositionLocalOf { false }
internal val LocalCarLibraryAction = compositionLocalOf<(() -> Unit)?> { null }
internal val LocalCarSettingsAction = compositionLocalOf<(() -> Unit)?> { null }

@Composable
internal fun CarTopNavigation(
    currentScreen: Screen,
    activeTab: Screen,
    isLocalMode: Boolean,
    bottomBarLayout: List<BottomBarItemSetting>,
    iconOnly: Boolean,
    onOpenProfile: () -> Unit,
    onNavigate: (Screen) -> Unit,
    modifier: Modifier = Modifier
) {
    val settingsSelected = currentScreen == Screen.Settings ||
        currentScreen == Screen.Equalizer || currentScreen == Screen.AiGuideSettings
    val nav = S.nav
    // Use the same ordered, normalized preferences as the original bottom navigation.
    val navItems = if (isLocalMode) listOf(
        Triple(nav.localTabLibrary, MelodiaIcons.LocalMusic, Screen.Home),
        Triple(nav.localTabPlaylists, MelodiaIcons.Library, Screen.LocalPlaylists),
        Triple(nav.localTabDownloads, MelodiaIcons.Download, Screen.Downloads),
        Triple(nav.localTabMe, MelodiaIcons.Person, Screen.MyProfile)
    ) else bottomBarLayout.filter { it.visible }.map { setting ->
        val label = setting.item.localizedTitle(nav)
        when (setting.item) {
            BottomBarItem.HOME -> Triple(label, MelodiaIcons.Home, Screen.Home)
            BottomBarItem.SEARCH -> Triple(label, MelodiaIcons.Search, Screen.Search)
            BottomBarItem.LIBRARY -> Triple(label, MelodiaIcons.Library, Screen.Library)
            BottomBarItem.LOCAL_MUSIC -> Triple(label, MelodiaIcons.LocalMusic, Screen.LocalMusic)
            BottomBarItem.DOWNLOADS -> Triple(label, MelodiaIcons.Download, Screen.Downloads)
            BottomBarItem.CLOUD -> Triple(label, MelodiaIcons.Cloud, Screen.Cloud)
            BottomBarItem.PROFILE -> Triple(label, MelodiaIcons.Person, Screen.MyProfile)
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth().height(CarTopNavigationHeight)) {
        val stackLabels = maxWidth < 80.dp * navItems.size
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            navItems.forEach { (label, icon, target) ->
                val sidebarAction = isLocalMode && target == Screen.MyProfile
                val selected = !settingsSelected && !sidebarAction && activeTab == target
                TopNavButton(
                    icon = if (selected && target == Screen.Home && !isLocalMode) MelodiaIcons.HomeFilled else icon,
                    label = label, selected = selected, iconOnly = iconOnly, stackLabels = stackLabels,
                    onClick = { if (sidebarAction) onOpenProfile() else onNavigate(target) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TopNavButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    iconOnly: Boolean,
    stackLabels: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (selected) MelodiaColors.Accent else MelodiaColors.TextPrimary
    val targetModifier = modifier.fillMaxHeight().selectable(selected = selected, role = Role.Tab, onClick = onClick)
    if (!iconOnly && stackLabels) {
        Column(targetModifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(label, color = tint, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    } else {
        Row(targetModifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = if (iconOnly) label else null, tint = tint, modifier = Modifier.size(24.dp))
            if (!iconOnly) {
                Spacer(Modifier.width(5.dp))
                Text(label, color = tint, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
