package com.lin0721.linmusic.core.preferences

/** Panel width, not a font or density scale. Percent refers to the normal docking width. */
object PlayerPanelSizing {
    const val MIN_PERCENT = 50
    const val MAX_PERCENT = 150
    const val DEFAULT_PERCENT = 100

    fun normalizePercent(percent: Int): Int = percent.coerceIn(MIN_PERCENT, MAX_PERCENT)

    fun widthInHostDp(baseWidth: Float, hostScreenWidth: Float, mainUiPercent: Int, panelPercent: Int): Float {
        val mainFactor = UiScale.toFactor(mainUiPercent)
        val requested = baseWidth * normalizePercent(panelPercent) / 100f / mainFactor
        // Avoid covering all of the main interface on smaller head units.
        return requested.coerceAtMost(hostScreenWidth.coerceAtLeast(1f) * 0.60f)
    }
}
