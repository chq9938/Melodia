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
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { CarEffects.importEngine(context, it) }
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("原版音效 · 车机增强", style = MaterialTheme.typography.titleLarge)
            Text(state.selected ?: "原声", style = MaterialTheme.typography.titleMedium)
            Text(state.status, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (state.ready) "兼容 ARM64 原版引擎已加载" else "需要获授权的兼容 9.5.30 ARM64 引擎")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { consent = true }, enabled = !state.busy) { Text("导入引擎") }
                Button(onClick = { opened = true; CarEffects.refresh() }, enabled = !state.busy) { Text("官方精选音效") }
            }
            OutlinedButton(onClick = { CarEffects.disable() }, enabled = !state.busy) { Text("原声 / 关闭音效") }
            Text("音效直接处理解码 PCM；会员音效需验证网易云账号权益。", style = MaterialTheme.typography.bodySmall)
        }
    }
    if (consent) AlertDialog(
        onDismissRequest = { consent = false },
        title = { Text("导入授权引擎") },
        text = { Text("仅选择你有权使用的兼容网易云 9.5.30 ARM64 APK。原版库不随本应用分发，将验证文件 SHA-256。") },
        confirmButton = { TextButton(onClick = { consent = false; importer.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "application/zip", "*/*")) }) { Text("选择 APK") } },
        dismissButton = { TextButton(onClick = { consent = false }) { Text("取消") } }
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
