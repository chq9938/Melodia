package com.lin0721.linmusic.feature.player.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.lin0721.linmusic.core.preferences.UiScale

// Density of the host Activity already includes this main-interface scale.
internal val LocalAppliedMainUiScale = staticCompositionLocalOf { UiScale.DEFAULT_PERCENT }
