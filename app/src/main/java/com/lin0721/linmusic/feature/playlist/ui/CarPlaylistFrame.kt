package com.lin0721.linmusic.feature.playlist.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.lin0721.linmusic.core.i18n.S
import com.lin0721.linmusic.core.model.PlaylistDetail
import com.lin0721.linmusic.core.ui.components.*
import com.lin0721.linmusic.core.ui.icons.*
import com.lin0721.linmusic.core.ui.theme.RadiusCompact

internal val LocalPlaylistPlayerDocked = compositionLocalOf { false }

// Keep the track host at one call site when the dock changes width.
@Composable
internal fun PlaylistFrame(
    adaptive: Boolean,
    selection: Boolean,
    info: @Composable (Boolean, Dp) -> Unit,
    controls: @Composable () -> Unit,
    tracks: @Composable () -> Unit
) {
    if (!adaptive) {
        tracks()
        return
    }
    val docked = LocalPlaylistPlayerDocked.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val split = !docked && maxWidth >= 660.dp && maxHeight >= 300.dp
        val left = (maxWidth * .36f).coerceIn(228.dp, 460.dp)
        val cover = minOf(left - 96.dp, maxHeight - 158.dp, 320.dp).coerceAtLeast(92.dp)
        val small = (maxHeight * .16f).coerceIn(48.dp, 84.dp)
        Row(Modifier.fillMaxSize()) {
            if (split) {
                Column(Modifier.width(left).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    info(true, cover)
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                if (selection) {
                    Spacer(Modifier.height(56.dp))
                } else {
                    if (!split) info(false, small)
                    controls()
                }
                Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) { tracks() }
            }
        }
    }
}

@Composable
internal fun CarPlaylistControls(
    playing: Boolean, shuffled: Boolean, canPlay: Boolean,
    onPlay: () -> Unit, onShuffle: () -> Unit, onSearch: () -> Unit
) {
    val p = S.playlist
    Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onPlay, enabled = canPlay, modifier = Modifier.weight(1f).height(46.dp),
            contentPadding = PaddingValues(horizontal = 6.dp)) {
            PlayPauseIcon(isPlaying = playing, tint = LocalContentColor.current, size = 21.dp,
                contentDescription = if (playing) p.pauseDesc else p.playDesc)
            Spacer(Modifier.width(6.dp))
            Text(if (playing) "暂停" else "播放全部", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FilledTonalButton(onClick = onShuffle, enabled = canPlay, modifier = Modifier.weight(1f).height(46.dp),
            contentPadding = PaddingValues(horizontal = 6.dp)) {
            Icon(MelodiaIcons.Shuffle, null, Modifier.size(20.dp),
                tint = if (shuffled) MaterialTheme.colorScheme.primary else LocalContentColor.current)
            Spacer(Modifier.width(6.dp))
            Text(p.shufflePlay, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onSearch) { Icon(MelodiaIcons.Search, p.searchInPlaylistPlaceholder) }
    }
}

@Composable
internal fun CarPlaylistInfo(
    split: Boolean, coverSize: Dp, playlist: PlaylistDetail, totalTrackCount: Int,
    isSubscribed: Boolean, isOwnedPlaylist: Boolean, isLikedSongsPlaylistView: Boolean,
    canSubscribe: Boolean, canComment: Boolean, canShare: Boolean, overlayLikedHeart: Boolean,
    isKugou: Boolean, onCreatorClick: (Long) -> Unit, onBack: () -> Unit,
    onSubscribeClick: () -> Unit, onCommentsClick: () -> Unit, onShareClick: () -> Unit,
    onDownloadClick: () -> Unit, onMoreClick: () -> Unit, onTop: () -> Unit
) {
    val p = S.playlist
    var details by remember(playlist.id) { mutableStateOf(false) }
    val back: @Composable () -> Unit = {
        // Do not inherit an arbitrary LocalContentColor from the page's shell.
        // Reserve a fixed touch target in both the compact and split headers.
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(MelodiaIcons.ChevronLeft, S.common.back, Modifier.size(30.dp),
                tint = MaterialTheme.colorScheme.onSurface)
        }
    }
    val cover: @Composable () -> Unit = {
        val url = playlist.coverImgUrl.toSizedCoverUrl("400y400").orEmpty()
        val preview = LocalCoverPreview.current
        var bounds by remember { mutableStateOf<CoverPreviewBounds?>(null) }
        Box(Modifier.size(coverSize).clip(RoundedCornerShape(RadiusCompact))
            .onGloballyPositioned { bounds = it.toCoverPreviewBounds() }
            .clickable(enabled = url.isNotBlank()) { preview.open(url, playlist.name, bounds) }) {
            if (url.isEmpty()) CoverPlaceholder()
            else AsyncImage(model = url, contentDescription = playlist.name,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (overlayLikedHeart) LikedHeartCoverOverlay(coverSize)
        }
    }
    val title: @Composable () -> Unit = {
        val creator = playlist.creator
        Text(playlist.name, Modifier.clickable(onClick = onTop), fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = if (split) 20.sp else 18.sp, maxLines = if (split) 2 else 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (creator != null && creator.nickname.isNotBlank()) {
                Text(creator.nickname, Modifier.weight(1f, fill = false)
                    .clickable(enabled = !isKugou && creator.userId > 0L) { onCreatorClick(creator.userId) },
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(8.dp))
            }
            Text(p.trackCountSummary(totalTrackCount, if (split) playlist.playCount.takeIf { it > 0 }?.let { p.formatCompactPlayCount(it) } else null), color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp, maxLines = 1, modifier = Modifier.clickable { details = true })
        }
    }
    val actions: @Composable () -> Unit = {
        val common = S.common
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            if (canSubscribe) {
                MelodiaIconButton(onClick = onSubscribeClick) {
                    Icon(
                        imageVector = if (isSubscribed) MelodiaIcons.CheckCircleFilled else MelodiaIcons.AddCircle,
                        contentDescription = if (isSubscribed) p.unsubscribeDesc else p.subscribeDesc,
                        tint = if (isSubscribed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            if (canComment) {
                MelodiaIconButton(onClick = onCommentsClick) {
                    Icon(
                        imageVector = MelodiaIcons.Comment,
                        contentDescription = p.commentsDesc,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            if (canShare) {
                MelodiaIconButton(onClick = onShareClick) {
                    Icon(
                        imageVector = MelodiaIcons.Share,
                        contentDescription = p.shareDesc,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            // 订阅他人的歌单不在顶部放下载入口，收进"更多"里；系统歌单和自建歌单顶部保留
            if (isLikedSongsPlaylistView || isOwnedPlaylist) {
                MelodiaIconButton(onClick = onDownloadClick) {
                    Icon(
                        imageVector = MelodiaIcons.Download,
                        contentDescription = common.download,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            // "更多"固定放最右侧
            if (!isLikedSongsPlaylistView) {
                MelodiaIconButton(onClick = onMoreClick) {
                    Icon(
                        imageVector = MelodiaIcons.MoreVert,
                        contentDescription = p.moreDesc,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
    if (split) {
        Box(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Box(Modifier.align(Alignment.TopCenter)) { cover() }
            back()
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
            title()
            playlist.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, Modifier.clickable { details = true }, fontSize = 12.sp, maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, overflow = TextOverflow.Ellipsis)
            }
            actions()
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            back()
            cover()
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) { title() }
            Box(Modifier.fillMaxWidth(.38f), contentAlignment = Alignment.CenterEnd) { actions() }
        }
    }
    if (details) PlaylistDescriptionSheet(playlist = playlist, overlayLikedHeart = overlayLikedHeart,
        onDismiss = { details = false })
}
