package com.lin0721.linmusic.feature.home.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.lin0721.linmusic.core.ui.components.MelodiaButton
import com.lin0721.linmusic.core.ui.theme.MelodiaColors
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.foundation.lazy.LazyListState
import com.lin0721.linmusic.LocalCarStartupPreparation
import com.lin0721.linmusic.LocalCarPanelMotionActive
import com.lin0721.linmusic.CAR_ARTWORK_IDLE_MS
import com.lin0721.linmusic.carArtworkCanStart
import kotlinx.coroutines.delay
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.unit.dp
import com.lin0721.linmusic.LocalBottomOverlayInset
import com.lin0721.linmusic.LocalCarNavigationLayout
import com.lin0721.linmusic.core.i18n.S
import com.lin0721.linmusic.core.model.Album
import com.lin0721.linmusic.core.player.PersonalFmMode
import com.lin0721.linmusic.core.source.MusicPlatform
import com.lin0721.linmusic.core.ui.components.LoadMoreError
import com.lin0721.linmusic.core.ui.components.LocalCarHomeScroll
import com.lin0721.linmusic.feature.home.data.DailySong
import com.lin0721.linmusic.feature.home.data.PersonalizedPlaylist
import com.lin0721.linmusic.feature.home.domain.HomeCardKind
import com.lin0721.linmusic.feature.home.domain.HomeSection
import com.lin0721.linmusic.feature.home.domain.HomeSectionCard
import kotlinx.coroutines.flow.distinctUntilChanged

// 首页信息流骨架：单个 LazyColumn 承载平台无关的 HomeSection 序列，顶栏由 HomeScreen 统一渲染。
// 货架与最近播放的网格用 FlowRow 而非懒加载网格：嵌进 LazyColumn 会因无界高度约束崩溃；
// 所有卡片同处一个父级，列数变化时卡片保持身份，才能从旧位置平滑过渡到新排版
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeContent(
    uiState: HomeUiState,
    onOpenLocalMusic: () -> Unit = {},
    sections: List<HomeSection>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onQuickCardClick: (HomeSectionCard) -> Unit,
    onDailyOpen: (MusicPlatform) -> Unit,
    onDailyPlay: () -> Unit,
    onShelfCardClick: (HomeSection.Shelf, HomeSectionCard) -> Unit,
    onShelfCardPlay: (HomeSection.Shelf, HomeSectionCard) -> Unit,
    onShelfCardPlayNext: (HomeSectionCard) -> Unit,
    onPlaylistClick: (Long, Boolean) -> Unit,
    onPersonalFmClick: () -> Unit,
    onRoamingClick: () -> Unit,
    personalFmMode: PersonalFmMode,
    fmCoverUrls: List<String>,
    isPersonalFm: Boolean,
    isFmPlaying: Boolean,
    roamingCoverUrl: String,
    hotTopCoverUrl: String,
    radarPlaylist: PersonalizedPlaylist?,
    isRoamingPlaying: Boolean,
    showForYou: Boolean,
    showQuickSkeleton: Boolean = true
) {
    val listState = rememberLazyListState()
    val isCarLayout = LocalCarNavigationLayout.current
    val feed = (uiState as? HomeUiState.Success)?.data
    val startup = LocalCarStartupPreparation.current
    val preparing = startup?.active == true
    val panelMoving = LocalCarPanelMotionActive.current
    val horizontalRows = remember { mutableStateMapOf<Any, Boolean>() }
    val horizontalScrolling by remember { derivedStateOf { horizontalRows.values.any { it } } }
    var artworkIdle by remember { mutableStateOf(false) }
    LaunchedEffect(preparing, panelMoving, listState.isScrollInProgress, horizontalScrolling, feed != null) {
        artworkIdle = false
        if (carArtworkCanStart(preparing, panelMoving, listState.isScrollInProgress || horizontalScrolling, feed != null)) {
            delay(CAR_ARTWORK_IDLE_MS)
            artworkIdle = true
        }
    }
    val sweep = remember { androidx.compose.runtime.mutableFloatStateOf(-55f) }
    val coverPresentation = if (isCarLayout) rememberHomeCoverPresentation(
        preparing, panelMoving, listState.isScrollInProgress || horizontalScrolling
    ) else null
    val (quickReveal, cardReveal) = if (isCarLayout) {
        rememberFeedReveal(uiState is HomeUiState.Loading && !preparing, feed != null, listState)
    } else Modifier to Modifier
    if (isCarLayout && preparing && startup != null) {
        WarmCarStartupShelves(listState, sections,
            uiState is HomeUiState.Error || feed?.browsePlatform == MusicPlatform.LOCAL ||
                (feed != null && sections.isNotEmpty()), startup)
    } else if (isCarLayout && feed != null && !panelMoving && !horizontalScrolling) {
        WarmNextShelf(listState, sections)
    }
    val homeScrolling = LocalCarHomeScroll.current
    LaunchedEffect(listState, homeScrolling, isCarLayout) {
        if (!isCarLayout || homeScrolling == null) return@LaunchedEffect
        try {
            snapshotFlow { listState.isScrollInProgress || horizontalRows.values.any { it } }
                .distinctUntilChanged()
                .collect { homeScrolling.value = it }
        } finally {
            homeScrolling.value = false
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        HomeFeedLayout(isCarLayout, sweep, horizontalRows, coverPresentation) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = LocalBottomOverlayInset.current + 16.dp)
            ) {
                when (uiState) {
                    is HomeUiState.Loading -> item(key = "home_loading") {
                        if (isCarLayout) CarHomeSkeleton(listState, showQuickSkeleton, showForYou)
                        else LoadingIndicator()
                    }

                    is HomeUiState.Error -> item {
                        ErrorContent(message = uiState.message, onRetry = onRetry)
                    }

                    is HomeUiState.Success -> {
                        val data = uiState.data
                        if (data.browsePlatform == MusicPlatform.LOCAL) {
                            item {
                                val h = S.home
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 64.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = h.localModeTitle,
                                        color = MelodiaColors.TextPrimary,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = h.localModeSubtitle,
                                        color = MelodiaColors.TextSecondary,
                                        fontSize = 13.sp
                                    )
                                    MelodiaButton(onClick = onOpenLocalMusic) {
                                        Text(h.openLocalMusic)
                                    }
                                }
                            }
                        } else {
                            items(
                                items = sections,
                                key = { it.key },
                                contentType = { section -> when (section) {
                                    is HomeSection.Quick -> "quick"
                                    is HomeSection.Daily -> "daily"
                                    is HomeSection.Shelf -> "shelf"
                                } }
                            ) { section ->
                                when (section) {
                                    is HomeSection.Quick -> {
                                        RecentPlaySection(
                                            items = section.items,
                                            isPersonalFm = isPersonalFm,
                                            onClick = onQuickCardClick,
                                            modifier = if (isCarLayout) quickReveal else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                                        )
                                    }

                                    is HomeSection.Daily -> {
                                        val dailySongs = remember(section.items, data.dailySongs, section.platform) {
                                            if (section.platform == MusicPlatform.NETEASE && data.dailySongs.isNotEmpty()) {
                                                data.dailySongs
                                            } else {
                                                section.items.mapIndexed { index, card ->
                                                    DailySong(
                                                        id = card.entityId.toLongOrNull() ?: index.toLong(),
                                                        name = card.title,
                                                        al = Album(picUrl = card.coverUrl)
                                                    )
                                                }
                                            }
                                        }
                                        HomeHighlightsSection(
                                            modifier = if (isCarLayout) cardReveal else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                                            dailySongs = dailySongs,
                                            toplists = data.toplistItems,
                                            radarPlaylist = radarPlaylist,
                                            personalFmMode = personalFmMode,
                                            fmCoverUrls = fmCoverUrls,
                                            isFmPlaying = isFmPlaying,
                                            roamingCoverUrl = roamingCoverUrl,
                                            hotTopCoverUrl = hotTopCoverUrl,
                                            isRoamingPlaying = isRoamingPlaying,
                                            onDailyOpen = { onDailyOpen(section.platform) },
                                            onDailyPlay = onDailyPlay,
                                            onHotlistClick = { onPlaylistClick(it, false) },
                                            onPersonalFmClick = onPersonalFmClick,
                                            onRadarClick = { onPlaylistClick(it, false) },
                                            onRoamingClick = onRoamingClick,
                                            showForYou = showForYou && section.platform == MusicPlatform.NETEASE,
                                            allowArtworkMotion = !isCarLayout || artworkIdle
                                        )
                                    }

                                    is HomeSection.Shelf -> {
                                        HomeShelfSection(
                                            shelf = section,
                                            modifier = if (isCarLayout) cardReveal else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                                            onCardClick = { card ->
                                                if (card.kind == HomeCardKind.SONG || card.kind == HomeCardKind.VOICE) {
                                                    onShelfCardPlay(section, card)
                                                } else {
                                                    onShelfCardClick(section, card)
                                                }
                                            },
                                            onCardPlay = { card -> onShelfCardPlay(section, card) },
                                            onCardPlayNext = onShelfCardPlayNext
                                        )
                                    }
                                }
                            }

                            if (data.isLoadingMore) {
                                item { HomeShelfLoadingMore() }
                            }
                            data.loadMoreError?.let { message ->
                                item(key = "load_more_error") { LoadMoreError(message, onLoadMore) }
                            }
                        }
                    }
                }
            }
        }
    }

    // 翻页条件只能进 LaunchedEffect 的 key，不能塞进 snapshotFlow 的闭包——
    // uiState 是入参而非 State，闭包会一直捕获创建时那一份，翻页将永远触发不了。
    val canLoadMore = feed != null && feed.browsePlatform == MusicPlatform.NETEASE && feed.hasMore && !feed.isLoadingMore && feed.loadMoreError == null

    LaunchedEffect(listState, canLoadMore, preparing, panelMoving, horizontalScrolling) {
        if (!canLoadMore || preparing || panelMoving || horizontalScrolling) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            // 距底部两个区块时预取
            lastVisible >= info.totalItemsCount - 2
        }
            .distinctUntilChanged()
            .collect { if (it) onLoadMore() }
    }
}

// 车机布局固定，不需要预测布局的额外测量；非车机仍保留原来的排版动画。
@Composable
private fun HomeFeedLayout(
    isCarLayout: Boolean, sweep: androidx.compose.runtime.MutableFloatState,
    horizontalRows: SnapshotStateMap<Any, Boolean>, coverPresentation: HomeCoverPresentation?,
    content: @Composable () -> Unit
) {
    if (isCarLayout) {
        CompositionLocalProvider(
            LocalHomeSweep provides sweep,
            LocalHomeHorizontalRows provides horizontalRows,
            LocalHomeCoverPresentation provides coverPresentation
        ) { content() }
    } else {
        LookaheadScope {
            CompositionLocalProvider(LocalHomeLookaheadScope provides this) { content() }
        }
    }
}

// Track every visible horizontal row independently so one idle row cannot cancel
// another row's active gesture. No pointer interception or changes to scrolling.
private val LocalHomeHorizontalRows = compositionLocalOf<SnapshotStateMap<Any, Boolean>?> { null }

@Composable
internal fun TrackHomeHorizontalScroll(state: LazyListState) {
    val rows = LocalHomeHorizontalRows.current ?: return
    val key = remember(state) { Any() }
    DisposableEffect(rows, key) {
        onDispose { rows.remove(key) }
    }
    LaunchedEffect(rows, key, state) {
        snapshotFlow { state.isScrollInProgress }.distinctUntilChanged().collect { moving ->
            if (moving) rows[key] = true else rows.remove(key)
        }
    }
}
