package com.lin0721.linmusic.feature.settings.ui

import com.lin0721.linmusic.core.i18n.AppI18n
import com.lin0721.linmusic.core.i18n.EnStrings
import com.lin0721.linmusic.core.i18n.ZhCnStrings
import com.lin0721.linmusic.core.i18n.strings.SettingsStrings
import com.lin0721.linmusic.feature.settings.ui.SettingsSubMenu.*

// 按当前浏览平台过滤设置：本地模式隐藏在线专属项，仅本地模式显示本地专属分类
object SettingsPlatformFilter {

    private val carHiddenEntryIds = setOf(
        "appearance_predictive_back", "system_lockscreen", "system_clipboard_link",
        "lyrics_fluid_cloud", "lyrics_flyme_status_bar",
        "playback_notification_buttons", "playback_exclusive_usb",
        "lyrics_lyric_info", "lyrics_bluetooth", "lyrics_lyricon",
        "playback_dynamic_cover", "playback_mv_background", "playback_mv_resolution", "playback_mv_display_mode",
        "system_car_mode", "appearance_sidebar_message",
        "appearance_search_default_kw", "appearance_hot_search", "appearance_playlist_tags", "appearance_search_suggestion",
        "appearance_home_search_btn", "appearance_language", "appearance_font", "appearance_skin",
        "network_mobile_alert", "quality_download", "quality_download_fallback"
    )
    private val carHiddenSections = mapOf(SYSTEM to setOf(0), LYRICS to setOf(1), DOWNLOAD_STORAGE to setOf(0))

    private val onlineOnlySubMenus = setOf(QUALITY_SOURCES)
    private val localOnlySubMenus = setOf(LOCAL_SCAN)

    // 按分组下标登记，与语言无关
    private val onlineOnlySectionIndices: Map<SettingsSubMenu, Set<Int>> = mapOf(
        ACCOUNT to setOf(1),
        DOWNLOAD_STORAGE to setOf(0),
        NETWORK to setOf(0, 1)
    )

    // 按搜索索引稳定 ID 登记，与语言无关
    private val onlineOnlyEntryIds: Set<String> = setOf(
        "playback_auto_play_next",
        "appearance_home_for_you",
        "appearance_search_default_kw",
        "appearance_hot_search",
        "appearance_playlist_tags",
        "appearance_search_suggestion",
        "system_clipboard_link"
    )

    // 兼容按条目标题过滤的调用方，同时覆盖中英文标题
    private val onlineOnlyItemsBySubMenu: Map<SettingsSubMenu, Set<String>> by lazy {
        mapOf(
            PLAYBACK to titlesFor("playback_auto_play_next"),
            APPEARANCE to titlesFor(
                "appearance_home_for_you",
                "appearance_search_default_kw",
                "appearance_hot_search",
                "appearance_playlist_tags",
                "appearance_search_suggestion"
            ),
            SYSTEM to titlesFor("system_clipboard_link")
        )
    }

    private fun titlesFor(vararg ids: String): Set<String> {
        val idSet = ids.toSet()
        return buildSet {
            ZhCnStrings.settings.searchEntries.filter { it.id in idSet }.forEach { add(it.title) }
            EnStrings.settings.searchEntries.filter { it.id in idSet }.forEach { add(it.title) }
        }
    }

    fun isSubMenuVisible(subMenu: SettingsSubMenu, localMode: Boolean): Boolean =
        subMenu != AI_GUIDE && if (localMode) subMenu !in onlineOnlySubMenus else subMenu !in localOnlySubMenus

    fun isSectionVisible(subMenu: SettingsSubMenu, sectionIndex: Int, localMode: Boolean): Boolean =
        isSubMenuVisible(subMenu, localMode) &&
            sectionIndex !in carHiddenSections[subMenu].orEmpty() &&
            !(localMode && sectionIndex in onlineOnlySectionIndices[subMenu].orEmpty())

    fun isSectionVisible(subMenu: SettingsSubMenu, section: String, localMode: Boolean): Boolean {
        if (!isSubMenuVisible(subMenu, localMode)) return false
        val index = subMenu.text(AppI18n.current.settings).sectionTitles.indexOf(section).takeIf { it >= 0 }
            ?: subMenu.text(ZhCnStrings.settings).sectionTitles.indexOf(section).takeIf { it >= 0 }
            ?: subMenu.text(EnStrings.settings).sectionTitles.indexOf(section)
        return index < 0 || isSectionVisible(subMenu, index, localMode)
    }

    fun isItemVisible(subMenu: SettingsSubMenu, title: String, localMode: Boolean): Boolean =
        !(localMode && title in onlineOnlyItemsBySubMenu[subMenu].orEmpty())

    fun visibleSubMenus(localMode: Boolean): List<SettingsSubMenu> =
        SettingsSubMenu.entries.filter { isSubMenuVisible(it, localMode) }

    // 主菜单副标题取前两个可见分组
    fun subtitle(
        subMenu: SettingsSubMenu,
        localMode: Boolean,
        strings: SettingsStrings = AppI18n.current.settings
    ): String = subMenu.text(strings).sectionTitles
        .filterIndexed { index, _ -> isSectionVisible(subMenu, index, localMode) }
        .take(2)
        .joinToString(strings.listSeparator)

    fun isEntryVisible(entry: SettingsSearchEntry, localMode: Boolean): Boolean =
        isSectionVisible(entry.subMenu, entry.sectionIndex, localMode) &&
            entry.id !in carHiddenEntryIds &&
            !(localMode && entry.id in onlineOnlyEntryIds)
}
