// SPDX-License-Identifier: GPL-3.0-only
package com.lin0721.linmusic.feature.settings.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lin0721.linmusic.core.player.careffects.CarEffects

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
            Text("原版音效 · 车机增强", style = MaterialTheme.typography.titleLarge)
            Text(state.selected ?: "原声", style = MaterialTheme.typography.titleMedium)
            Text(state.status, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (state.ready) "兼容 ARM64 原版引擎已加载" else "首次使用需要下载兼容引擎，无需安装其他 APK")
            state.downloadProgress?.let { progress ->
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text("${(progress * 100).toInt()}%")
            }
            if (!state.ready) {
                Button(onClick = { consent = true }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                    Text("在线下载音效引擎 · 约 2.4 MB")
                }
                OutlinedButton(onClick = { alternatives = true }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                    Text("其他导入方式")
                }
            }
            Button(onClick = { opened = true; CarEffects.refresh() }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                Text("官方精选音效")
            }
            OutlinedButton(onClick = { CarEffects.disable() }, enabled = !state.busy) { Text("原声 / 关闭音效") }
            Text("音效直接处理解码 PCM；会员音效需验证网易云账号权益。", style = MaterialTheme.typography.bodySmall)
        }
    }
    if (consent) AlertDialog(
        onDismissRequest = { consent = false },
        title = { Text("下载兼容原版引擎") },
        text = { Text("从流声音乐 CurrentMusicX 的公开 GitHub 仓库下载两个固定版本 ARM64 库（约 2.4 MB），校验 SHA-256 后直接加载，不安装 APK。请仅在有权使用这些资源时继续。网易云会员音效仍需账号实际权益。") },
        confirmButton = { TextButton(onClick = { consent = false; CarEffects.downloadEngine(context) }) { Text("同意并下载") } },
        dismissButton = { TextButton(onClick = { consent = false }) { Text("取消") } }
    )
    if (alternatives) AlertDialog(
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
    if (opened) AlertDialog(
        onDismissRequest = { opened = false },
        title = { Text("官方精选音效") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(state.status)
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.items, key = { it.id }) { effect ->
                        OutlinedButton(onClick = { CarEffects.select(effect.id) },
                            enabled = state.ready && !state.busy && !effect.smart,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(effect.name, style = MaterialTheme.typography.titleMedium)
                                Text(effect.description, style = MaterialTheme.typography.bodySmall)
                                if (effect.membership in 3..4) Text("需会员权益", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { opened = false }) { Text("完成") } },
        dismissButton = { TextButton(onClick = { CarEffects.refresh() }, enabled = !state.busy) { Text("刷新") } }
    )
}
