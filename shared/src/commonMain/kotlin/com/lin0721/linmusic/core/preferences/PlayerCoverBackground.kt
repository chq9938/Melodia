package com.lin0721.linmusic.core.preferences

/** Built-in player backdrop preference, independent of cover art / MV settings. */
enum class PlayerCoverBackground(val key: String) {
    DEFAULT("default"), FULL_COVER("full_cover"), BLUR("blur"), DYNAMIC_BLUR("dynamic_blur");

    companion object {
        fun fromKey(key: String?): PlayerCoverBackground = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}
