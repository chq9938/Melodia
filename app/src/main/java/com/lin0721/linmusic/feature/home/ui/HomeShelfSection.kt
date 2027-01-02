package com.lin0721.linmusic.feature.home.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.imageLoader
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.withFrameNanos
import com.lin0721.linmusic.CarStartupPreparation
import com.lin0721.linmusic.CAR_HOME_WARM_TIMEOUT_MS
import com.lin0721.linmusic.LocalCarPanelWidthMotion
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.flow.collectLatest
import coil3.compose.AsyncImage
import coil3.request.crossfade
import com.lin0721.linmusic.LocalCarNavigationLayout
import coil3.request.ImageRequest
import com.lin0721.linmusic.core.i18n.S
import com.lin0721.linmusic.core.i18n.strings.HomeStrings
import com.lin0721.linmusic.core.ui.components.CoverPlaceholder
import com.lin0721.linmusic.core.ui.interaction.pressable
import com.lin0721.linmusic.core.ui.theme.LayoutReflowDurationMs
import com.lin0721.linmusic.core.ui.theme.LocalMelodiaOrientationClass
import com.lin0721.linmusic.core.ui.theme.LocalMelodiaWindowSizeClass
import com.lin0721.linmusic.core.ui.theme.MelodiaColors
import com.lin0721.linmusic.core.ui.theme.MelodiaOrientationClass
import com.lin0721.linmusic.core.ui.theme.MelodiaPress
import com.lin0721.linmusic.core.ui.theme.MelodiaSpacing
import com.lin0721.linmusic.core.ui.theme.MelodiaWindowSizeClass
import com.lin0721.linmusic.core.ui.theme.RadiusCompact
import com.lin0721.linmusic.core.ui.theme.uiTween
import com.lin0721.linmusic.feature.home.domain.HomeCardKind
import com.lin0721.linmusic.feature.home.domain.HomeSection
import com.lin0721.linmusic.feature.home.domain.HomeSectionCard
import com.lin0721.linmusic.core.ui.icons.MelodiaIcons
import com.lin0721.linmusic.core.ui.icons.Play

// 每屏可见卡片数，带小数是为了让最右一张露出一截，提示还能横滑
private const val VISIBLE_CARDS_COMPACT = 2.3f
private const val VISIBLE_CARDS_EXPANDED_PORTRAIT = 4.3f
private const val VISIBLE_CARDS_EXPANDED_LANDSCAPE = 6.3f

// 封面解码尺寸固定，与链接请求的 400y400 对齐，不随卡片宽度变化
private const val SHELF_COVER_DECODE_SIZE_PX = 400
private val HomeDecodeBuckets = intArrayOf(128, 160, 200, 256, 320, 400)

private val MinCardWidth = 96.dp

internal val HomeCardGap = 12.dp
internal val HomeEdgePadding = 20.dp

// 区块之间的统一间距，由各区块自己在顶部留出
internal val HomeSectionSpacing = MelodiaSpacing.lg

// 首页横滑卡片宽度：按容器宽度与断点反推，保证每屏露出固定张数。
// 平板播放面板开合时容器宽度会突变，宽度平滑过渡而非一帧跳变
@Composable
private fun visibleHomeCards(): Float {
    val windowSizeClass = LocalMelodiaWindowSizeClass.current
    val orientationClass = LocalMelodiaOrientationClass.current
    val motion = LocalCarPanelWidthMotion.current
    if (LocalCarNavigationLayout.current && motion != null) {
        val configuration = LocalConfiguration.current
        val start = if (configuration.screenWidthDp >= configuration.screenHeightDp)
            VISIBLE_CARDS_EXPANDED_LANDSCAPE else VISIBLE_CARDS_EXPANDED_PORTRAIT
        val end = if (configuration.screenWidthDp - motion.reservedWidthDp >= 600f)
            VISIBLE_CARDS_EXPANDED_PORTRAIT else VISIBLE_CARDS_COMPACT
        val p = motion.progress().coerceIn(0f, 1f)
        return start + (end - start) * p
    }
    return when {
        windowSizeClass == MelodiaWindowSizeClass.Expanded && orientationClass == MelodiaOrientationClass.Landscape ->
            VISIBLE_CARDS_EXPANDED_LANDSCAPE
        windowSizeClass == MelodiaWindowSizeClass.Expanded -> VISIBLE_CARDS_EXPANDED_PORTRAIT
        else -> VISIBLE_CARDS_COMPACT
    }
}

private fun shelfWidth(containerWidth: Dp, visibleCards: Float): Dp =
    ((containerWidth - HomeEdgePadding - HomeCardGap * (visibleCards - 0.3f)) / visibleCards)
        .coerceAtLeast(MinCardWidth)

@Composable
internal fun rememberHomeCardWidth(containerWidth: Dp): Dp {
    val target = shelfWidth(containerWidth, visibleHomeCards())
    if (LocalCarNavigationLayout.current) {
        val panel = LocalCarPanelWidthMotion.current
        val moving = panel?.progress()?.let { it > 0f && it < 1f } == true
        return com.lin0721.linmusic.carHomeCardWidthDp(target.value, moving).dp
    }
    val width by animateDpAsState(
        targetValue = target,
        animationSpec = uiTween(LayoutReflowDurationMs, easing = FastOutSlowInEasing),
        label = "home_card_width"
    )
    return width
}

@Composable
internal fun HomeSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(bottom = 12.dp)
    )
}

// 一个货架：标题 + 横滑卡片。横向 LazyRow 宽度有界，可以安全嵌进外层 LazyColumn
@Composable
fun HomeShelfSection(
    shelf: HomeSection.Shelf,
    onCardClick: (HomeSectionCard) -> Unit,
    onCardPlay: (HomeSectionCard) -> Unit,
    onCardPlayNext: (HomeSectionCard) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth().padding(top = HomeSectionSpacing)) {
        val cardWidth = rememberHomeCardWidth(maxWidth)
        // Keep request keys fixed through the dock reflow; do not re-decode on each width change.
        val decodeSize = SHELF_COVER_DECODE_SIZE_PX
        val rowState = rememberLazyListState()
        TrackHomeHorizontalScroll(rowState)
        Column(modifier = Modifier.fillMaxWidth()) {
            HomeSectionTitle(
                text = shelf.title,
                modifier = Modifier.padding(horizontal = HomeEdgePadding)
            )
            LazyRow(
                state = rowState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = HomeEdgePadding),
                horizontalArrangement = Arrangement.spacedBy(HomeCardGap)
            ) {
                // 服务端会把同一资源投放到多个位次，key 必须带类型与下标才不会撞
                itemsIndexed(
                    items = shelf.cards,
                    key = { index, card -> "${card.kind}_${card.entityId}_$index" },
                    contentType = { _, card -> card.kind }
                ) { index, card ->
                    HomeShelfCard(
                        card = card,
                        rank = (index + 1).takeIf { shelf.showRank },
                        decodeSize = decodeSize,
                        modifier = Modifier.width(cardWidth),
                        onClick = { onCardClick(card) },
                        onPlay = { onCardPlay(card) },
                        onPlayNext = { onCardPlayNext(card) }
                    )
                }
            }
        }
    }
}

private fun HomeSectionCard.typeLabel(h: HomeStrings): String = when (kind) {
    HomeCardKind.PLAYLIST -> h.kindPlaylist
    HomeCardKind.ALBUM -> h.kindAlbum
    HomeCardKind.SONG -> h.kindSong
    HomeCardKind.VOICE -> h.kindVoice
    HomeCardKind.RANK -> h.kindRank
}

@Composable
private fun HomeShelfCard(
    card: HomeSectionCard,
    rank: Int?,
    decodeSize: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val supportsPlayNext = card.kind != HomeCardKind.RANK
    val h = S.home

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pressable(MelodiaPress.Card, onLongClick = { menuExpanded = true }) { onClick() }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(RadiusCompact))
            ) {
                HomeFeedCover(
                    url = card.coverUrl,
                    description = card.title,
                    decodeSize = decodeSize,
                    modifier = Modifier.fillMaxSize()
                )

                // 歌曲与播客单集点一下直接播放，给个播放符号说清楚；歌单与专辑是进详情页，不加
                if (card.kind == HomeCardKind.SONG || card.kind == HomeCardKind.VOICE) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = MelodiaIcons.Play,
                            contentDescription = null,
                            tint = MelodiaColors.OnAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            val typeLabel = card.typeLabel(h)
            Text(
                text = rank?.let { "$typeLabel · $it" } ?: typeLabel,
                color = MelodiaColors.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                modifier = Modifier.padding(top = 7.dp)
            )

            Text(
                text = card.title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp)
            )

            if (card.caption.isNotBlank()) {
                Text(
                    text = card.caption,
                    color = MelodiaColors.TextSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            DropdownMenuItem(
                text = { Text(h.playNow) },
                onClick = {
                    menuExpanded = false
                    onPlay()
                }
            )
            if (supportsPlayNext) {
                DropdownMenuItem(
                    text = { Text(h.playNext) },
                    onClick = {
                        menuExpanded = false
                        onPlayNext()
                    }
                )
            }
        }
    }
}

// 翻页加载中的占位，服务端翻完两页后不再出现
@Composable
fun HomeShelfLoadingMore() {
    Box(
        modifier = Modifier.fillMaxWidth().height(72.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

// 用少量稳定的尺寸档位兼顾清晰度与内存缓存复用，避免每次布局变更重新请求图片。
@Composable
internal fun homeCoverDecodeSize(renderWidth: Dp, maxSize: Int): Int {
    if (!LocalCarNavigationLayout.current) return maxSize
    val pixels = with(LocalDensity.current) { renderWidth.roundToPx() }
    // A card keeps its original decode bucket through panel width changes.
    return remember(maxSize, LocalDensity.current) { decodeBucket(pixels, maxSize) }
}

private fun decodeBucket(pixels: Int, maxSize: Int): Int {
    return HomeDecodeBuckets.firstOrNull { it >= pixels && it <= maxSize } ?: maxSize
}

// AsyncImage 不需要 SubcomposeAsyncImage 的多阶段测量；静态占位与图片尺寸不变。
@Composable
internal fun HomeFeedCover(url: String, description: String?, decodeSize: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val request = remember(context, url, decodeSize) {
        homeFeedImageRequest(context, url, decodeSize)
    }
    var stage by remember(request) { mutableStateOf(HomeCoverStage.Loading) }
    val effects = LocalHomeCoverPresentation.current
    val reveal = rememberHomeCoverReveal(stage)
    val revealing by remember(reveal) { derivedStateOf { reveal.value < .999f } }
    Box(modifier) {
        when {
            url.isBlank() || stage == HomeCoverStage.Error -> CoverPlaceholder()
            stage == HomeCoverStage.Loading && effects != null ->
                HomeCoverSkeleton(Modifier.matchParentSize())
            stage == HomeCoverStage.Loading -> CoverPlaceholder()
            stage == HomeCoverStage.Fresh && effects?.fadeEnabled == true && revealing ->
                HomeCoverSkeleton(Modifier.matchParentSize(), waiting = false)
        }
        if (url.isNotBlank()) {
            AsyncImage(
                model = request,
                contentDescription = description,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    alpha = if (stage == HomeCoverStage.Fresh && effects?.fadeEnabled == true)
                        reveal.value else 1f
                },
                contentScale = ContentScale.Crop,
                onLoading = { stage = HomeCoverStage.Loading },
                onSuccess = { stage = homeCoverStage(it.result.dataSource) },
                onError = { stage = HomeCoverStage.Error }
            )
        }
    }
}

private fun homeFeedImageRequest(context: android.content.Context, url: String, size: Int): ImageRequest =
    ImageRequest.Builder(context)
        .data(url.withCoverParam("${size}y${size}"))
        .size(size)
        .crossfade(false)
        .build()

// Warm visible and adjacent shelves while the logo still covers the page.
// The same exact Coil request is used by the real card. Two workers and a
// deadline keep weak networks or very long feeds from delaying entry.
@Composable
internal fun WarmCarStartupShelves(
    list: LazyListState, sections: List<HomeSection>, feedReady: Boolean,
    startup: CarStartupPreparation
) {
    val context = LocalContext.current
    val count = visibleHomeCards().toInt() + 2
    LaunchedEffect(startup, feedReady, sections, count) {
        if (!feedReady || startup.homeReady) return@LaunchedEffect
        withTimeoutOrNull(CAR_HOME_WARM_TIMEOUT_MS) {
            val first = if (sections.isNotEmpty()) {
                snapshotFlow { list.layoutInfo.visibleItemsInfo.firstOrNull()?.index }.first { it != null } ?: 0
            } else 0
            val urls = sections.drop(first.coerceAtLeast(0))
                .filterIsInstance<HomeSection.Shelf>().take(3)
                .flatMap { it.cards.take(count) }.map { it.coverUrl }
                .filter { it.isNotBlank() }.distinct()
            coroutineScope {
                (0..1).map { worker ->
                    async {
                        urls.filterIndexed { index, _ -> index % 2 == worker }.forEach { url ->
                            context.imageLoader.execute(homeFeedImageRequest(context, url, SHELF_COVER_DECODE_SIZE_PX))
                        }
                    }
                }.awaitAll()
            }
        }
        withFrameNanos { }
        startup.homeReady = true
    }
}

// Stay one shelf ahead at most. Cancel queued work on scroll, feed change or background.
@Composable
internal fun WarmNextShelf(list: LazyListState, sections: List<HomeSection>) {
    val context = LocalContext.current
    val count = visibleHomeCards()
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(list, sections, count, owner, context) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var hasWarmed = false
            snapshotFlow {
                val layout = list.layoutInfo
                val last = layout.visibleItemsInfo.lastOrNull()
                if (list.isScrollInProgress || last == null || layout.viewportSize.width <= 0) null
                else (last.index + 1) to layout.viewportSize.width
            }.collectLatest { target ->
                if (target == null) return@collectLatest
                val shelf = sections.getOrNull(target.first) as? HomeSection.Shelf ?: return@collectLatest
                delay(if (hasWarmed) 320L else 900L)
                hasWarmed = true
                val loader = context.imageLoader
                for (card in shelf.cards.take(count.toInt() + 1)) {
                    val url = card.coverUrl
                    if (url.isBlank()) continue
                    loader.execute(homeFeedImageRequest(context, url, SHELF_COVER_DECODE_SIZE_PX))
                    delay(32)
                }
            }
        }
    }
}
