// SPDX-License-Identifier: GPL-3.0-only
package com.lin0721.linmusic.feature.settings.ui

import com.lin0721.linmusic.core.ui.theme.carCenteredDialogModifier
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.SubcomposeAsyncImage
import io.github.currencortex.music.data.effects.NativeEffectTile
import kotlin.math.sin
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lin0721.linmusic.core.player.careffects.CarEffects
import com.lin0721.linmusic.core.player.careffects.CarEffectUi

@Composable
internal fun CarOfficialEffectsPanel() {
    val context = LocalContext.current
    val state by CarEffects.ui.collectAsStateWithLifecycle()
    var opened by remember { mutableStateOf(false) }
    var consent by remember { mutableStateOf(false) }
    var alternatives by remember { mutableStateOf(false) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { CarEffects.importEngine(context, it) }
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                CarEffectArt(seed = 12L, modifier = Modifier.size(76.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("原版音效 · 车机增强", style = MaterialTheme.typography.titleLarge)
                    Text(state.selected ?: "原声", style = MaterialTheme.typography.titleMedium)
                }
            }
            Text(state.status, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (state.ready) "兼容 ARM64 原版引擎已加载" else "首次使用需要下载兼容引擎，无需安装其他 APK")
            state.downloadProgress?.let { progress ->
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text("${(progress * 100).toInt()}%")
            }
            if (!state.ready) {
                Button(onClick = { consent = true }, enabled = !state.busy && !state.engineDownloading, modifier = Modifier.fillMaxWidth()) {
                    Text("在线下载音效引擎 · 约 2.4 MB")
                }
                OutlinedButton(onClick = { alternatives = true }, enabled = !state.busy && !state.engineDownloading, modifier = Modifier.fillMaxWidth()) {
                    Text("其他导入方式")
                }
            }
            Button(onClick = { opened = true }, enabled = !state.busy && !state.engineDownloading, modifier = Modifier.fillMaxWidth()) {
                Text("官方精选音效")
            }
            CarOriginalSoundButton(
                selected = state.selectedId == null,
                enabled = !state.busy,
                onClick = CarEffects::disable
            )
            Text("音效直接处理解码 PCM；会员音效需验证网易云账号权益。", style = MaterialTheme.typography.bodySmall)
        }
    }
    if (consent) AlertDialog(
        modifier = carCenteredDialogModifier(),
        onDismissRequest = { consent = false },
        title = { Text("下载兼容原版引擎") },
        text = { Text("从流声音乐 CurrentMusicX 的公开仓库或 CDN／备用镜像下载两个固定版本 ARM64 库（约 2.4 MB），自动切换线路，校验 SHA-256 后直接加载，不安装 APK。请仅在有权使用这些资源时继续。网易云会员音效仍需账号实际权益。") },
        confirmButton = { TextButton(onClick = { consent = false; CarEffects.downloadEngine(context) }) { Text("同意并下载") } },
        dismissButton = { TextButton(onClick = { consent = false }) { Text("取消") } }
    )
    if (alternatives) AlertDialog(
        modifier = carCenteredDialogModifier(),
        onDismissRequest = { alternatives = false },
        title = { Text("导入兼容引擎") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("仅导入你有权使用的网易云 9.5.30 ARM64 引擎。所有来源均验证 SHA-256。")
                OutlinedButton(onClick = { alternatives = false; CarEffects.importInstalledEngine(context) }, modifier = Modifier.fillMaxWidth()) {
                    Text("检测已安装的网易云音乐")
                }
                OutlinedButton(onClick = { alternatives = false; CarEffects.importDownloadsEngine(context) }, modifier = Modifier.fillMaxWidth()) {
                    Text("自动查找下载目录")
                }
                OutlinedButton(onClick = {
                    alternatives = false
                    try { importer.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "application/zip", "*/*")) }
                    catch (_: android.content.ActivityNotFoundException) { consent = true }
                }, modifier = Modifier.fillMaxWidth()) { Text("手动选择 APK") }
            }
        },
        confirmButton = { TextButton(onClick = { alternatives = false }) { Text("关闭") } }
    )
    if (opened) CarOfficialEffectsPicker(onDismiss = { opened = false })
}

@Composable
internal fun CarOfficialEffectsPicker(onDismiss: () -> Unit) {
    val state by CarEffects.ui.collectAsStateWithLifecycle()
    // Do not measure the preset list or fetch its catalog until the engine is ready.
    // Keep this dialog composable alive across download completion, so it transitions
    // directly to the normal picker without a second click.
    if (!state.ready || state.engineDownloading) {
        CarEngineInstallDialog(state = state, onDismiss = onDismiss)
        return
    }
    LaunchedEffect(Unit) { CarEffects.refresh() }
    AlertDialog(
        modifier = carCenteredDialogModifier(),
        onDismissRequest = onDismiss,
        title = { Text("官方精选音效") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(state.status)
                state.selected?.let { Text("当前音效：$it", style = MaterialTheme.typography.labelMedium) }
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { CarOriginalSoundButton(state.selectedId == null, !state.busy, CarEffects::disable) }
                    items(state.items, key = { it.id }) { effect ->
                        val isSelected = state.selectedId == effect.id
                        val accent = Color(0xFFE34A50)
                        val surface = MaterialTheme.colorScheme.surface
                        val onSurface = MaterialTheme.colorScheme.onSurface
                        val selectedBackground = accent.copy(alpha = 0.15f)
                        val cardShape = RoundedCornerShape(16.dp)
                        OutlinedButton(
                            onClick = { CarEffects.select(effect.id) },
                            enabled = state.ready && !state.busy && !effect.smart,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 78.dp)
                                .semantics { selected = isSelected },
                            shape = cardShape,
                            border = BorderStroke(
                                if (isSelected) 2.dp else 1.dp,
                                if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isSelected) selectedBackground else surface,
                                contentColor = onSurface,
                                disabledContainerColor = if (isSelected) selectedBackground else surface,
                                disabledContentColor = onSurface.copy(alpha = 0.7f)
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CarEffectThumbnail(effect, Modifier.size(56.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(effect.name, style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isSelected) accent else onSurface,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false))
                                        CarMembershipBadge(effect.membership)
                                    }
                                    if (effect.description.isNotBlank()) Text(effect.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (effect.smart) Text("此版本暂不支持智能音效", style = MaterialTheme.typography.labelSmall)
                                }
                                CarEffectSelectionMark(isSelected, accent)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        },
        dismissButton = { TextButton(onClick = { CarEffects.refresh() }, enabled = !state.busy) { Text("刷新") } }
    )
}


@Composable
private fun CarEngineInstallDialog(state: CarEffectUi, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val downloading = state.engineDownloading
    val failed = state.engineDownloadError != null && !downloading
    AlertDialog(
        modifier = carCenteredDialogModifier(),
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CarEffectArt(seed = 12L, modifier = Modifier.size(40.dp))
                Text(when {
                    downloading -> "正在下载音效引擎"
                    failed -> "音效引擎下载失败"
                    else -> "音效引擎未安装"
                }, style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    downloading -> {
                        Text(state.status, style = MaterialTheme.typography.bodyMedium)
                        val progress = state.downloadProgress
                        if (progress == null) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                            Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                        }
                        Text("可关闭此窗口，下载会继续。音乐仍正常播放。",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    failed -> {
                        Text(state.engineDownloadError.orEmpty(), color = MaterialTheme.colorScheme.error)
                        Text("请检查网络后重试，音乐继续以原声播放。")
                    }
                    else -> {
                        Text("首次使用需下载兼容音效引擎，约 2.4 MB。下载期间不影响音乐播放。")
                        Text("当前音效：原声", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (!downloading) {
                    if (state.busy) Text("音效引擎正在处理中，请稍候。")
                    Text("从流声音乐 CurrentMusicX 公开仓库或备用线路下载固定版本 ARM64 库，校验 SHA-256 后加载，不安装 APK。请仅在有权使用这些资源时继续；会员音效仍需实际账号权益。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            if (downloading) {
                TextButton(onClick = onDismiss) { Text("后台下载") }
            } else {
                Button(onClick = { CarEffects.downloadEngine(context) }, enabled = !state.busy) {
                    Text(if (failed) "重新下载" else "下载并继续")
                }
            }
        },
        dismissButton = {
            if (!downloading) TextButton(onClick = onDismiss) { Text("暂不下载") }
        }
    )
}

// A full-width, state-aware action; keep the existing audio control and authorization unchanged.
@Composable
private fun CarOriginalSoundButton(selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (selected) colors.primary else colors.onSurface
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .semantics { this.selected = selected },
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (selected) colors.primary.copy(alpha = 0.7f) else colors.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) colors.primary.copy(alpha = 0.09f) else colors.surface.copy(alpha = 0.45f),
            contentColor = foreground
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // A neutral power/bypass icon, not a mute symbol: playback remains audible.
            Canvas(Modifier.size(24.dp)) {
                val stroke = 1.8.dp.toPx()
                drawArc(foreground, -47f, 274f, useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(stroke, stroke),
                    size = androidx.compose.ui.geometry.Size(size.width - 2 * stroke, size.height - 2 * stroke),
                    style = Stroke(width = stroke, cap = StrokeCap.Round))
                drawLine(foreground, androidx.compose.ui.geometry.Offset(size.width / 2f, stroke),
                    androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * .48f),
                    strokeWidth = stroke, cap = StrokeCap.Round)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("原声 / 关闭音效", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(if (selected) "当前为原声" else "关闭当前原版音效", style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant)
            }
            CarEffectSelectionMark(selected, colors.primary)
        }
    }
}

// Catalog artwork is loaded from the already validated HTTPS NetEase image URL.
// This is not a copy of the original application's layout; local art is always available.
@Composable
private fun CarEffectThumbnail(effect: NativeEffectTile, modifier: Modifier = Modifier) {
    val url = effect.image(isSystemInDarkTheme())
    if (url.isBlank()) {
        CarEffectArt(effect.id xor effect.name.hashCode().toLong(), modifier)
    } else {
        SubcomposeAsyncImage(
            model = url,
            contentDescription = null,
            modifier = modifier.clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Crop,
            loading = { CarEffectArt(effect.id xor effect.name.hashCode().toLong(), Modifier.fillMaxSize()) },
            error = { CarEffectArt(effect.id xor effect.name.hashCode().toLong(), Modifier.fillMaxSize()) }
        )
    }
}

/** Original, offline vector artwork: a layered spectral waveform, varied by preset ID. */
@Composable
private fun CarEffectArt(seed: Long, modifier: Modifier = Modifier) {
    val palettes = listOf(
        listOf(Color(0xFF14243B), Color(0xFF2563AB), Color(0xFF72E6DF)),
        listOf(Color(0xFF28152C), Color(0xFF823FA1), Color(0xFFFFACDF)),
        listOf(Color(0xFF152F37), Color(0xFF20766B), Color(0xFF9CF9C4)),
        listOf(Color(0xFF36241A), Color(0xFFAD5A37), Color(0xFFFFCE7C))
    )
    val palette = palettes[(seed and 3L).toInt()]
    Canvas(modifier.clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(palette.take(2)))) {
        for (band in 0..5) {
            val path = Path()
            val center = size.height * (0.30f + band * 0.074f)
            for (step in 0..64) {
                val phase = step / 64f
                val envelope = sin(phase * Math.PI).toFloat()
                val x = phase * size.width
                val y = center + sin((phase * 2.0 + band * 0.12 + (seed % 7) * 0.03) * Math.PI * 2).toFloat() *
                    size.height * (0.07f + band * 0.007f) * envelope
                if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = palette[2].copy(alpha = 0.27f + band * 0.11f), style = Stroke(width = 1.4.dp.toPx()))
        }
    }
}


/** Catalog type 3 = VIP, 4 = SVIP (as verified against CurrentMusicX). Unknown types are not guessed. */
@Composable
private fun CarMembershipBadge(membership: Int) {
    if (membership != 3 && membership != 4) return
    val gold = membership == 4
    val label = if (gold) "SVIP" else "VIP"
    val textColor = if (gold) Color(0xFFF0D8A6) else Color(0xFFEEE1E3)
    Row(
        modifier = Modifier.clip(CircleShape)
            .background(if (gold) Color(0xFF3D322B) else Color(0xFF403335))
            .padding(start = 2.dp, end = 5.dp, top = 1.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // Original small vinyl illustration, with gold disc for SVIP and dark disc for VIP.
        Canvas(Modifier.size(15.dp)) {
            val r = size.minDimension / 2f
            drawCircle(brush = Brush.linearGradient(if (gold)
                listOf(Color(0xFFFFE6A6), Color(0xFFAD7D31), Color(0xFFF2D39A))
                else listOf(Color(0xFF535258), Color(0xFF242429), Color(0xFF424047))), radius = r)
            val groove = if (gold) Color(0xFFA77D42) else Color(0xFF69666B)
            drawCircle(groove, r * 0.79f, style = Stroke(0.6.dp.toPx()))
            drawCircle(groove, r * 0.58f, style = Stroke(0.5.dp.toPx()))
            drawCircle(Color(0xFF1E1B1D), r * 0.40f)
            drawCircle(if (gold) Color(0xFFDAA84B) else Color(0xFFE04E5C), r * 0.29f)
            drawCircle(Color(0xFF202024), r * 0.09f)
        }
        Text(label, color = textColor, fontSize = 10.sp,
            fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun CarEffectSelectionMark(active: Boolean, accent: Color) {
    val outline = MaterialTheme.colorScheme.outline
    Canvas(Modifier.size(25.dp)) {
        val radius = size.minDimension / 2f - 1.dp.toPx()
        if (active) {
            drawCircle(accent, radius)
            val check = Path().apply {
                moveTo(size.width * 0.27f, size.height * 0.50f)
                lineTo(size.width * 0.43f, size.height * 0.66f)
                lineTo(size.width * 0.74f, size.height * 0.34f)
            }
            drawPath(check, Color.White, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        } else {
            drawCircle(outline, radius, style = Stroke(1.dp.toPx()))
        }
    }
}
