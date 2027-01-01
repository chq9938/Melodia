package com.lin0721.linmusic.feature.home.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import com.lin0721.linmusic.LocalCarNavigationLayout
import com.lin0721.linmusic.LocalCarPanelWidthMotion
import com.lin0721.linmusic.CarPanelWidthMotion
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lin0721.linmusic.core.ui.components.LikedHeartCoverOverlay
import com.lin0721.linmusic.core.ui.icons.Leaderboard
import com.lin0721.linmusic.core.ui.interaction.pressable
import com.lin0721.linmusic.core.ui.theme.LocalMelodiaOrientationClass
import com.lin0721.linmusic.core.ui.theme.LocalMelodiaWindowSizeClass
import com.lin0721.linmusic.core.ui.theme.MelodiaColors
import com.lin0721.linmusic.core.ui.theme.MelodiaOrientationClass
import com.lin0721.linmusic.core.ui.theme.MelodiaPress
import com.lin0721.linmusic.core.ui.theme.MelodiaWindowSizeClass
import com.lin0721.linmusic.core.ui.theme.MelodiaSpacing
import com.lin0721.linmusic.feature.home.domain.HomeSectionCard

// 紧凑横条列表，不带标题；手机 2 列 4 行、平板竖屏 3 列 3 行、平板横屏 4 列 2 行
// 手机竖排 4 行，压低行高，避免首屏被这一块占满
private val RowHeightCompact = 48.dp
private val RowHeightExpanded = 56.dp
private val ItemGapCompact = 8.dp
private val ItemGapExpanded = 9.dp

@Composable
fun RecentPlaySection(
    items: List<HomeSectionCard>,
    isPersonalFm: Boolean,
    onClick: (HomeSectionCard) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val motion = LocalCarPanelWidthMotion.current
    if (LocalCarNavigationLayout.current && motion != null) {
        CarRecentPlayGrid(items, onClick, modifier, motion)
        return
    }

    val windowSizeClass = LocalMelodiaWindowSizeClass.current
    val orientationClass = LocalMelodiaOrientationClass.current
    val (columns, rows) = when {
        windowSizeClass == MelodiaWindowSizeClass.Expanded && orientationClass == MelodiaOrientationClass.Landscape -> 4 to 2
        windowSizeClass == MelodiaWindowSizeClass.Expanded -> 3 to 3
        else -> 2 to 4
    }

    val isCompact = windowSizeClass == MelodiaWindowSizeClass.Compact
    val rowHeight = if (isCompact) RowHeightCompact else RowHeightExpanded
    val itemGap = if (isCompact) ItemGapCompact else ItemGapExpanded

    val shownItems = items.take(columns * rows)

    Column(modifier = modifier.fillMaxWidth().padding(top = MelodiaSpacing.sm)) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HomeEdgePadding),
            horizontalArrangement = Arrangement.spacedBy(itemGap),
            verticalArrangement = Arrangement.spacedBy(itemGap),
            maxItemsInEachRow = columns
        ) {
            shownItems.forEach { item ->
                key("${item.kind}_${item.entityId}") {
                    RecentPlayRow(
                        item = item,
                        rowHeight = rowHeight,
                        isActive = false,
                        modifier = Modifier
                            .weight(1f)
                            .homeReflowBounds(),
                        onClick = { onClick(item) }
                    )
                }
            }
            // 残行补齐等宽占位，避免最后一行被拉宽
            repeat((columns - shownItems.size % columns) % columns) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

// The recent-play grid also changes column count as the dock opens. Calculate both
// endpoint grids and interpolate each card, rather than switching FlowRow columns
// on a single frame. No extra lookahead pass or duplicate cards.
@Composable
private fun CarRecentPlayGrid(
    items: List<HomeSectionCard>,
    onClick: (HomeSectionCard) -> Unit,
    modifier: Modifier,
    motion: CarPanelWidthMotion
) {
    val configuration = LocalConfiguration.current
    val landscape = configuration.screenWidthDp >= configuration.screenHeightDp
    val compactEnd = configuration.screenWidthDp - motion.reservedWidthDp < 600f
    val startColumns = if (landscape) 4 else 3
    val endColumns = if (compactEnd) 2 else 3
    val startCount = minOf(items.size, startColumns * (if (landscape) 2 else 3))
    val endCount = minOf(items.size, endColumns * (if (compactEnd) 4 else 3))
    val count = maxOf(startCount, endCount)
    val endHeight = if (compactEnd) RowHeightCompact else RowHeightExpanded
    val endGap = if (compactEnd) ItemGapCompact else ItemGapExpanded
    Layout(
        modifier = modifier.fillMaxWidth().padding(top = MelodiaSpacing.sm)
            .padding(horizontal = HomeEdgePadding).clipToBounds(),
        content = {
            items.take(count).forEachIndexed { index, item ->
                key(item.kind, item.entityId, index) {
                    // Endpoint constraints supplied by the layout determine actual card height.
                    RecentPlayRow(item, RowHeightExpanded, false, onClick = { onClick(item) })
                }
            }
        }
    ) { measurables, constraints ->
        val p = motion.progress().coerceIn(0f, 1f)
        val available = constraints.maxWidth
        val reserved = motion.reservedWidthDp.dp.toPx()
        val fullWidth = available + reserved * p
        val dockWidth = (fullWidth - reserved).coerceAtLeast(0f)
        val aGap = ItemGapExpanded.toPx()
        val bGap = endGap.toPx()
        val aHeight = RowHeightExpanded.toPx()
        val bHeight = endHeight.toPx()
        val aWidth = ((fullWidth - aGap * (startColumns - 1)) / startColumns).coerceAtLeast(0f)
        val bWidth = ((dockWidth - bGap * (endColumns - 1)) / endColumns).coerceAtLeast(0f)
        fun blend(a: Float, b: Float): Float = a + (b - a) * p
        fun rows(n: Int, columns: Int): Int = (n + columns - 1) / columns
        fun gridHeight(n: Int, columns: Int, height: Float, gap: Float): Float {
            val r = rows(n, columns)
            return r * height + (r - 1).coerceAtLeast(0) * gap
        }
        val cellWidth = blend(aWidth, bWidth).roundToInt().coerceAtLeast(0)
        val cellHeight = blend(aHeight, bHeight).roundToInt().coerceAtLeast(0)
        val height = blend(gridHeight(startCount, startColumns, aHeight, aGap),
            gridHeight(endCount, endColumns, bHeight, bGap)).roundToInt()
                .coerceIn(constraints.minHeight, constraints.maxHeight)
        val children = measurables.map { it.measure(Constraints.fixed(cellWidth, cellHeight)) }
        layout(available, height) {
            children.forEachIndexed { index, child ->
                val alpha = when {
                    index >= startCount -> p
                    index >= endCount -> 1f - p
                    else -> 1f
                }
                if (alpha > 0f) {
                    val x = blend(index % startColumns * (aWidth + aGap),
                        index % endColumns * (bWidth + bGap)).roundToInt()
                    val y = blend(index / startColumns * (aHeight + aGap),
                        index / endColumns * (bHeight + bGap)).roundToInt()
                    if (alpha >= 1f) child.placeRelative(x, y)
                    else child.placeRelativeWithLayer(x, y) { this.alpha = alpha }
                }
            }
        }
    }
}

@Composable
private fun RecentPlayRow(
    item: HomeSectionCard,
    rowHeight: Dp,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val rowBg = if (isActive) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    } else {
        MelodiaColors.Overlay.copy(alpha = 0.1f)
    }
    Row(
        modifier = modifier
            .height(rowHeight)
            .pressable(MelodiaPress.Card) { onClick() }
            .clip(RoundedCornerShape(4.dp))
            .background(rowBg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(rowHeight)) {
            HomeFeedCover(
                url = item.coverUrl,
                description = null,
                decodeSize = homeCoverDecodeSize(rowHeight, 200),
                modifier = Modifier.fillMaxSize()
            )
            if (item.overlayLikedHeart && item.coverUrl.isNotBlank()) {
                LikedHeartCoverOverlay(rowHeight)
            }
        }
        Text(
            text = item.title,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 15.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp, end = 8.dp)
        )
    }
}
