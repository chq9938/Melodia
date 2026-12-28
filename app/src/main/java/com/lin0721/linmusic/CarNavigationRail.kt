package com.lin0721.linmusic

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.lin0721.linmusic.core.i18n.S
import com.lin0721.linmusic.core.ui.icons.MelodiaIcons
import com.lin0721.linmusic.core.ui.theme.MelodiaColors

internal val CarNavigationRailWidth = 48.dp

@Composable
internal fun CarNavigationRail(
    currentScreen: Screen,
    activeTab: Screen,
    isLocalMode: Boolean,
    onNavigate: (Screen) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settingsSelected = currentScreen == Screen.Settings
    val libraryScreen = if (isLocalMode) Screen.LocalPlaylists else Screen.Library
    val nav = S.nav
    Column(
        modifier = modifier.width(CarNavigationRailWidth)
            .clip(RoundedCornerShape(10.dp))
            .background(MelodiaColors.Surface.copy(alpha = 0.45f)),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        RailButton(
            icon = if (activeTab == Screen.Home && !settingsSelected) MelodiaIcons.HomeFilled else MelodiaIcons.Home,
            label = nav.tabHome, selected = activeTab == Screen.Home && !settingsSelected,
            onClick = { onNavigate(Screen.Home) }
        )
        RailButton(
            icon = MelodiaIcons.Search, label = nav.tabSearch,
            selected = activeTab == Screen.Search && !settingsSelected,
            onClick = { onNavigate(Screen.Search) }
        )
        RailButton(
            icon = MelodiaIcons.Library, label = nav.tabLibrary,
            selected = activeTab == libraryScreen && !settingsSelected,
            onClick = { onNavigate(libraryScreen) }
        )
        Spacer(Modifier.weight(1f))
        RailButton(
            icon = MelodiaIcons.Settings, label = "设置",
            selected = settingsSelected, onClick = onSettings
        )
    }
}

@Composable
private fun RailButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier.size(48.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) MelodiaColors.Accent.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) MelodiaColors.Accent else MelodiaColors.TextSecondary,
            modifier = Modifier.size(23.dp)
        )
    }
}
