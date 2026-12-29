package com.lin0721.linmusic.core.ui.theme

import android.graphics.Point
import android.view.View
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView

// All values are physical window pixels, independent of the user-selected Activity density.
internal data class CarWindowSafety(val topPx: Int = 0, val bottomPx: Int = 0, val matched: Boolean = false)

// Measured OEM profile: full screen 2560x1600, safe content y=96..1440.
// Only use this fallback for the exact landscape display and a full-width window;
// smaller floating/split windows and other devices continue to use Android's insets.
internal fun calculateCarWindowSafety(
    displayWidth: Int, displayHeight: Int,
    windowLeft: Int, windowTop: Int, windowWidth: Int, windowHeight: Int
): CarWindowSafety {
    if (displayWidth != 2560 || displayHeight != 1600 ||
        windowLeft != 0 || windowWidth != displayWidth ||
        windowTop < 0 || windowHeight <= 0 || windowTop + windowHeight > displayHeight
    ) return CarWindowSafety()
    val top = (96 - windowTop).coerceIn(0, windowHeight)
    val bottom = (windowTop + windowHeight - 1440).coerceIn(0, windowHeight - top)
    return CarWindowSafety(top, bottom, true)
}

@Suppress("DEPRECATION")
private fun readCarWindowSafety(view: View): CarWindowSafety {
    val root = view.rootView
    val display = root.display ?: return CarWindowSafety()
    val screen = Point()
    display.getRealSize(screen)
    val location = IntArray(2)
    root.getLocationOnScreen(location)
    return calculateCarWindowSafety(screen.x, screen.y, location[0], location[1], root.width, root.height)
}

@Composable
internal fun rememberCarWindowSafety(): CarWindowSafety {
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    var safety by remember(view, configuration) { mutableStateOf(readCarWindowSafety(view)) }
    DisposableEffect(view, configuration) {
        val root = view.rootView
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            safety = readCarWindowSafety(view)
        }
        root.addOnLayoutChangeListener(listener)
        safety = readCarWindowSafety(view)
        onDispose { root.removeOnLayoutChangeListener(listener) }
    }
    return safety
}

// Main-window profile, kept separate from the consumed layout insets. Dialogs have their
// own windows, so they should not inherit a docked player's already-consumed padding.
internal val LocalCarWindowSafety = compositionLocalOf { CarWindowSafety() }

@Composable
internal fun carModalWindowInsets(base: WindowInsets): WindowInsets {
    val local = LocalCarWindowSafety.current
    if (!local.matched) return base
    // A full-screen sheet can receive its own real insets and uses the larger value.
    // The main window's residual fallback is zero if the OEM already constrained it.
    return base.union(WindowInsets(top = local.topPx, bottom = local.bottomPx))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun carSheetWindowInsets(): WindowInsets = carModalWindowInsets(BottomSheetDefaults.windowInsets)

// Android already centers dialogs in its reported area. Compensate only the missing
// OEM margins, using layout padding (not a translation that could clip a dialog).
@Composable
internal fun carCenteredDialogModifier(): Modifier {
    val safe = LocalCarWindowSafety.current
    if (!safe.matched) return Modifier
    val density = LocalDensity.current
    val reportedTop = WindowInsets.statusBars.union(WindowInsets.displayCutout).getTop(density)
    val reportedBottom = WindowInsets.navigationBars.getBottom(density)
    return with(density) {
        Modifier.padding(
            top = (safe.topPx - reportedTop).coerceAtLeast(0).toDp(),
            bottom = (safe.bottomPx - reportedBottom).coerceAtLeast(0).toDp()
        )
    }
}
