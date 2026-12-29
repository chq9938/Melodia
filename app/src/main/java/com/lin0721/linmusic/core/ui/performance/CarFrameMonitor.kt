package com.lin0721.linmusic.core.ui.performance

import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

// 只向系统请求当前分辨率支持的 60Hz 档位，不强制改分辨率或降低高刷。
internal fun requestSmoothDisplayRefresh(window: Window) {
    val display = window.decorView.display ?: return
    val active = display.mode
    if (active.refreshRate > 60.5f) return
    val target = display.supportedModes
        .filter { it.physicalWidth == active.physicalWidth && it.physicalHeight == active.physicalHeight }
        .filter { abs(it.refreshRate - 60f) <= 0.5f }
        .minByOrNull { abs(it.refreshRate - 60f) } ?: return
    val attrs = window.attributes
    if (abs(attrs.preferredRefreshRate - target.refreshRate) > 0.01f) {
        attrs.preferredRefreshRate = target.refreshRate
        window.attributes = attrs
    }
}

@Stable
internal class CarFrameMonitor {
    var enabled by mutableStateOf(false)
}

internal val LocalCarFrameMonitor = staticCompositionLocalOf<CarFrameMonitor?> { null }

// FrameMetrics 回调在专用线程上，主线程只每秒取一次快照。
// 超时帧不等于真实丢帧；FPS 是统计窗口内提交给系统的渲染帧速率，不是录屏或屏幕扫描帧率。
private class FrameSample {
    private var count = 0
    private var slow = 0
    private var duration = 0L
    private var layoutDraw = 0L
    private var max = 0L
    private var missing = 0
    private var sampleStart = SystemClock.elapsedRealtimeNanos()

    @Synchronized
    fun record(total: Long, budget: Long, layoutDrawNs: Long, missingReports: Int) {
        missing += missingReports.coerceAtLeast(0)
        if (total <= 0L) return
        count++
        if (total > budget) slow++
        duration += total
        layoutDraw += layoutDrawNs.coerceAtLeast(0L)
        if (total > max) max = total
    }

    @Synchronized
    fun read(refreshHz: Float): String {
        val now = SystemClock.elapsedRealtimeNanos()
        val elapsed = (now - sampleStart).coerceAtLeast(1L) / 1_000_000_000.0
        val hz = refreshHz.roundToInt()
        val result = if (count > 0) {
            val fps = (count / elapsed).roundToInt()
            val percent = (slow * 100f / count).roundToInt()
            val meanMs = (duration.toDouble() / count / 1_000_000).roundToInt()
            val maxMs = (max / 1_000_000.0).roundToInt()
            val uiMs = (layoutDraw.toDouble() / count / 1_000_000).roundToInt()
            "${hz}Hz  |  ${fps} FPS  |  慢帧 ${percent}%  |  均值 ${meanMs}ms / 峰值 ${maxMs}ms | 布局绘制 ${uiMs}ms" +
                if (missing > 0) "  | 漏报 $missing" else ""
        } else "${hz}Hz  |  空闲 / 等待滚动"
        count = 0
        slow = 0
        duration = 0
        max = 0L
        missing = 0
        sampleStart = now
        return result
    }
}

@Composable
internal fun CarFrameBadge(window: Window, modifier: Modifier = Modifier) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val samples = remember(window) { FrameSample() }
    var label by remember { mutableStateOf("帧率监测：采样中") }
    var samplingAvailable by remember { mutableStateOf(true) }
    val refresh = remember(window) { java.util.concurrent.atomic.AtomicReference(window.decorView.display?.refreshRate ?: 60f) }
    DisposableEffect(window, lifecycle) {
        val thread = HandlerThread("MelodiaFrameMetrics").apply { start() }
        val handler = Handler(thread.looper)
        // Refresh rate is read on the main thread for the UI sample. It is volatile for legacy frame budgets.
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, droppedReports ->
            val total = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            val fallbackBudget = (1_000_000_000.0 / refresh.get().coerceAtLeast(1f)).toLong()
            val deadline = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                metrics.getMetric(FrameMetrics.DEADLINE) else fallbackBudget
            // First draws are startup/layout events, not steady-state scroll measurements.
            if (metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) != 1L) {
                val layoutDraw = metrics.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION).coerceAtLeast(0L) +
                    metrics.getMetric(FrameMetrics.DRAW_DURATION).coerceAtLeast(0L)
                samples.record(total, deadline.takeIf { it > 0L } ?: fallbackBudget, layoutDraw, droppedReports)
            }
        }
        var registered = false
        val observer = LifecycleEventObserver { _, _ ->
            val isActive = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (isActive && !registered) {
                refresh.set(window.decorView.display?.refreshRate ?: 60f)
                samples.read(refresh.get())
                registered = runCatching {
                    window.addOnFrameMetricsAvailableListener(listener, handler)
                    true
                }.getOrDefault(false)
                samplingAvailable = registered
                if (!registered) label = "当前窗口不支持帧率采样"
            } else if (!isActive && registered) {
                window.removeOnFrameMetricsAvailableListener(listener)
                registered = false
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (registered) window.removeOnFrameMetricsAvailableListener(listener)
            thread.quitSafely()
        }
    }
    LaunchedEffect(window, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(1_000)
                val hz = window.decorView.display?.refreshRate ?: refresh.get()
                refresh.set(hz)
                if (samplingAvailable) label = samples.read(hz)
            }
        }
    }
    Text(
        text = label,
        modifier = modifier.background(Color.Black.copy(alpha = 0.82f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        fontSize = 11.sp,
        color = Color.White
    )
}
