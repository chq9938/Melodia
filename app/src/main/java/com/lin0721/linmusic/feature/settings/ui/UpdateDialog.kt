package com.lin0721.linmusic.feature.settings.ui

import com.lin0721.linmusic.core.ui.theme.carCenteredDialogModifier

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lin0721.linmusic.BuildConfig
import com.lin0721.linmusic.core.ui.components.MelodiaTextButton
import com.lin0721.linmusic.core.ui.components.ToastManager
import com.lin0721.linmusic.core.ui.theme.MelodiaColors
import com.lin0721.linmusic.core.update.domain.UpdateInfo
import java.util.Locale

// Android 车机版专属升级窗口，不打开第三方或原版发布页。
@Composable
fun UpdateDialog(
    info: UpdateInfo,
    onDismiss: () -> Unit,
    onHide: () -> Unit,
    onIgnore: () -> Unit
) {
    val context = LocalContext.current
    val state by CarUpdateDownloader.state.collectAsStateWithLifecycle()
    val progress = if (state.versionCode == info.versionCode) state else CarUpdateDownloader.State()
    val busy = progress.phase == CarUpdateDownloader.Phase.DOWNLOADING || progress.phase == CarUpdateDownloader.Phase.VERIFYING
    val ready = progress.phase == CarUpdateDownloader.Phase.READY
    val ratio = if (progress.total > 0) (progress.received.toFloat() / progress.total).coerceIn(0f, 1f) else 0f
    val total = info.carApkSize
    val primary = MaterialTheme.colorScheme.primary
    AlertDialog(
        modifier = carCenteredDialogModifier(),
        onDismissRequest = onHide,
        title = {
            Text("发现车机版更新 V${info.versionName}", color = MelodiaColors.TextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("当前 V${BuildConfig.VERSION_NAME}  ·  ${formatBytes(total)}", color = MelodiaColors.TextSecondary, fontSize = 13.sp)
                Text("更新内容", color = MelodiaColors.TextPrimary, fontWeight = FontWeight.Bold)
                Text(
                    text = info.changelog.ifBlank { "此版本暂无更新说明" },
                    color = MelodiaColors.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.heightIn(max = 230.dp).verticalScroll(rememberScrollState())
                )
                if (progress.phase != CarUpdateDownloader.Phase.IDLE) {
                    LinearProgressIndicator(progress = ratio, modifier = Modifier.fillMaxWidth(), color = primary)
                    val message = when (progress.phase) {
                        CarUpdateDownloader.Phase.DOWNLOADING -> {
                            val remaining = if (progress.bytesPerSecond > 0) {
                                val seconds = ((progress.total - progress.received).coerceAtLeast(0) / progress.bytesPerSecond)
                                " · 剩余约 ${seconds / 60}分${seconds % 60}秒"
                            } else ""
                            "${(ratio * 100).toInt()}% · ${formatBytes(progress.received)} / ${formatBytes(progress.total)} · ${formatBytes(progress.bytesPerSecond)}/s$remaining"
                        }
                        CarUpdateDownloader.Phase.VERIFYING -> "正在验证安装包完整性和永久签名…"
                        CarUpdateDownloader.Phase.PAUSED -> "下载已暂停，继续时优先断点续传"
                        CarUpdateDownloader.Phase.ERROR -> progress.error ?: "更新失败，请重试"
                        CarUpdateDownloader.Phase.READY -> "下载完成 · 永久签名校验通过"
                        else -> ""
                    }
                    Text(message, color = if (progress.phase == CarUpdateDownloader.Phase.ERROR) MaterialTheme.colorScheme.error else MelodiaColors.TextSecondary, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            MelodiaTextButton(onClick = {
                if (info.carApkUrl == null) {
                    ToastManager.showToast("未找到车机版安装包")
                } else if (ready) {
                    runCatching { CarUpdateDownloader.install(context, info) }
                        .onSuccess { opened ->
                            if (opened) onHide() else ToastManager.showToast("请允许安装未知来源应用，返回后再次点击安装")
                        }
                        .onFailure { ToastManager.showToast("无法打开系统安装器：${it.message.orEmpty()}") }
                } else if (progress.phase == CarUpdateDownloader.Phase.DOWNLOADING) {
                    CarUpdateDownloader.pause()
                } else if (!busy) {
                    CarUpdateDownloader.start(context, info)
                }
            }) {
                Text(when {
                    ready -> "立即安装"
                    progress.phase == CarUpdateDownloader.Phase.DOWNLOADING -> "暂停下载"
                    progress.phase == CarUpdateDownloader.Phase.VERIFYING -> "校验中"
                    progress.phase == CarUpdateDownloader.Phase.PAUSED -> "继续下载"
                    progress.phase == CarUpdateDownloader.Phase.ERROR -> "重新下载"
                    else -> "下载更新"
                }, color = primary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            MelodiaTextButton(onClick = onHide) {
                Text(if (busy) "后台下载" else "稍后更新", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium
    )
}

private fun formatBytes(bytes: Long): String =
    if (bytes >= 1024 * 1024) String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0)
    else String.format(Locale.ROOT, "%.0f KB", bytes.coerceAtLeast(0) / 1024.0)
