package com.zfsn.visiodroidstudio.performance

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.lineSeries
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

class PerformanceOverlayWindowManager(
    private val context: Context,
    private val onClosed: () -> Unit = {}
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var composeView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var samples by mutableStateOf<List<PerformanceSample>>(emptyList())
    private var chartTransitionState by mutableStateOf(PerformanceOverlayTransitionState.Expanded)
    private var expandedBounds: WindowBounds? = null
    private var measuredWindowWidth = 0
    private var measuredWindowHeight = 0

    fun hasPermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

    fun showCapsule(): Result<Unit> = show(
        width = WindowManager.LayoutParams.WRAP_CONTENT,
        height = dp(48)
    ) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .onSizeChanged {
                        measuredWindowWidth = it.width
                        measuredWindowHeight = it.height
                        updateLayout { constrainToScreen() }
                    }
                    .pointerInput(Unit) { detectDragGestures { change, drag -> change.consume(); moveBy(drag.x, drag.y) } }
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text("FPS", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = (samples.lastOrNull()?.fps?.roundToInt() ?: 0).toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = FontFamily.Monospace
                )
                IconButton(modifier = Modifier.size(48.dp), onClick = ::close) {
                    Icon(Icons.Default.Close, contentDescription = "关闭 FPS 胶囊", modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    fun showChart(): Result<Unit> {
        chartTransitionState = PerformanceOverlayTransitionState.Expanded
        expandedBounds = null
        return show(width = dp(340), height = dp(380)) {
            val contentProgress = remember { Animatable(1f) }
            LaunchedEffect(chartTransitionState) {
                when (chartTransitionState) {
                    PerformanceOverlayTransitionState.Collapsing -> {
                        contentProgress.animateTo(0f, tween(CONTENT_TRANSITION_DURATION_MS))
                        if (chartTransitionState == PerformanceOverlayTransitionState.Collapsing) {
                            completeChartCollapse()
                        }
                    }
                    PerformanceOverlayTransitionState.Expanding -> {
                        contentProgress.animateTo(1f, tween(CONTENT_TRANSITION_DURATION_MS))
                        if (chartTransitionState == PerformanceOverlayTransitionState.Expanding) {
                            chartTransitionState = chartTransitionState.completeAnimation()
                        }
                    }
                    PerformanceOverlayTransitionState.Expanded -> contentProgress.snapTo(1f)
                    PerformanceOverlayTransitionState.Minimized -> contentProgress.snapTo(0f)
                }
            }
            if (chartTransitionState == PerformanceOverlayTransitionState.Minimized) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures(onTap = { restoreChart() }) }
                        .pointerInput(Unit) { detectDragGestures { change, drag -> change.consume(); moveBy(drag.x, drag.y) } },
                    shape = CircleShape,
                    tonalElevation = 8.dp
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.MonitorHeart, contentDescription = "展开性能面板")
                    }
                }
            } else Surface(
                modifier = Modifier.graphicsLayer {
                    alpha = contentProgress.value
                    val scale = 0.92f + contentProgress.value * 0.08f
                    scaleX = scale
                    scaleY = scale
                },
                shape = MaterialTheme.shapes.large,
                tonalElevation = 8.dp
            ) {
                Column(Modifier.fillMaxSize().padding(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) { detectDragGestures { change, drag -> change.consume(); moveBy(drag.x, drag.y) } },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("性能监控", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.weight(1f))
                        Row {
                            IconButton(modifier = Modifier.size(48.dp), onClick = ::toggleChartSize) {
                                Icon(Icons.Default.CloseFullscreen, contentDescription = "收起性能面板", modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = ::close) { Icon(Icons.Default.Close, contentDescription = "关闭性能面板", modifier = Modifier.size(20.dp)) }
                        }
                    }
                    PerformanceMetrics(samples.lastOrNull())
                    Spacer(Modifier.height(6.dp))
                    NativePerformanceChart(samples, Modifier.fillMaxWidth().weight(1f))
                    Box(
                        Modifier
                            .align(Alignment.End)
                            .size(48.dp)
                            .pointerInput(Unit) { detectDragGestures { change, drag -> change.consume(); resizeBy(drag.x, drag.y) } },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.OpenInFull,
                            contentDescription = "调整性能面板大小",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    fun update(nextSamples: List<PerformanceSample>) {
        handler.post { samples = nextSamples.takeLast(60) }
    }

    fun close(): Result<Unit> = runOnMain { token ->
        if (!token.commit { closeNow(notify = true) }) token.ensureActive()
    }

    private fun show(width: Int, height: Int, content: @Composable () -> Unit): Result<Unit> = runOnMain { token ->
            token.ensureActive()
            closeNow(notify = true)
            token.ensureActive()
            val owner = OverlayLifecycleOwner()
            val view = ComposeView(context).apply {
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setViewTreeViewModelStoreOwner(owner)
                setContent { MaterialTheme(content = content) }
            }
            val params = WindowManager.LayoutParams(
                width, height,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.START; x = dp(18); y = dp(96) }
            var cleaned = false
            try {
                owner.start()
                windowManager.addView(view, params)
                if (token.isCancelled) {
                    cleanupCancelledView(view, owner)
                    cleaned = true
                    onClosed()
                    token.ensureActive()
                }
                if (!token.commit {
                        composeView = view
                        layoutParams = params
                        lifecycleOwner = owner
                    }) {
                    cleanupCancelledView(view, owner)
                    cleaned = true
                    onClosed()
                    token.ensureActive()
                }
            } catch (failure: Throwable) {
                if (!cleaned) {
                    runCatching { windowManager.removeView(view) }
                    owner.destroy()
                }
                composeView = null
                layoutParams = null
                lifecycleOwner = null
                throw failure
            }
    }

    private fun cleanupCancelledView(view: ComposeView, owner: OverlayLifecycleOwner) {
        runCatching { windowManager.removeView(view) }
        owner.destroy()
        composeView = null
        layoutParams = null
        lifecycleOwner = null
    }

    private fun moveBy(dx: Float, dy: Float) = updateLayout {
        x += dx.roundToInt()
        y += dy.roundToInt()
        constrainToScreen()
    }

    private fun resizeBy(dx: Float, dy: Float) = updateLayout {
        width = (width + dx.roundToInt()).coerceAtLeast(dp(280))
        height = (height + dy.roundToInt()).coerceAtLeast(dp(180))
        constrainToScreen()
    }

    private fun toggleChartSize() {
        chartTransitionState = when (chartTransitionState) {
            PerformanceOverlayTransitionState.Expanded,
            PerformanceOverlayTransitionState.Expanding -> chartTransitionState.requestCollapse()
            PerformanceOverlayTransitionState.Collapsing -> chartTransitionState.requestExpand()
            PerformanceOverlayTransitionState.Minimized -> chartTransitionState
        }
    }

    private fun completeChartCollapse() = updateLayout {
        if (chartTransitionState != PerformanceOverlayTransitionState.Collapsing) return@updateLayout
        expandedBounds = WindowBounds(width, height, x, y)
        width = dp(MINIMIZED_SIZE_DP)
        height = dp(MINIMIZED_SIZE_DP)
        constrainToScreen()
        chartTransitionState = chartTransitionState.completeAnimation()
    }

    private fun restoreChart() {
        val bounds = expandedBounds ?: return
        updateLayout {
            width = bounds.width
            height = bounds.height
            x = bounds.x
            y = bounds.y
            constrainToScreen()
            chartTransitionState = chartTransitionState.requestExpand()
        }
    }

    private fun WindowManager.LayoutParams.constrainToScreen() {
        val bounds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.bounds
        } else {
            @Suppress("DEPRECATION")
            android.graphics.Rect(0, 0, context.resources.displayMetrics.widthPixels, context.resources.displayMetrics.heightPixels)
        }
        if (width > 0) width = width.coerceAtMost(bounds.width())
        if (height > 0) height = height.coerceAtMost(bounds.height())
        val actualWidth = width.takeIf { it > 0 } ?: measuredWindowWidth
        val actualHeight = height.takeIf { it > 0 } ?: measuredWindowHeight
        x = constrainOverlayPosition(x, bounds.width(), actualWidth)
        y = constrainOverlayPosition(y, bounds.height(), actualHeight)
    }

    private fun updateLayout(block: WindowManager.LayoutParams.() -> Unit) {
        val view = composeView ?: return
        val params = layoutParams ?: return
        params.block()
        windowManager.updateViewLayout(view, params)
    }

    private fun closeNow(notify: Boolean) {
        val hadView = composeView != null
        composeView?.let { runCatching { windowManager.removeView(it) } }
        lifecycleOwner?.destroy()
        composeView = null
        layoutParams = null
        lifecycleOwner = null
        expandedBounds = null
        chartTransitionState = PerformanceOverlayTransitionState.Expanded
        measuredWindowWidth = 0
        measuredWindowHeight = 0
        if (notify && hadView) onClosed()
    }

    private fun runOnMain(block: (MainDispatchCancellationToken) -> Unit): Result<Unit> {
        val token = MainDispatchCancellationToken()
        if (Looper.myLooper() == Looper.getMainLooper()) return token.runIfActive { block(token) }
        val completed = CountDownLatch(1)
        val result = AtomicReference<Result<Unit>>()
        val task = Runnable {
            result.set(token.runIfActive { block(token) })
            completed.countDown()
        }
        return awaitMainUnitDispatch(
            post = { task -> if (!handler.post(task)) false else true },
            await = completed::await,
            cancel = { handler.removeCallbacks(task) },
            token = token,
            task = task,
            result = result
        )
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).roundToInt()

    private data class WindowBounds(val width: Int, val height: Int, val x: Int, val y: Int)

    private companion object {
        const val MINIMIZED_SIZE_DP = 56
        const val CONTENT_TRANSITION_DURATION_MS = 220
        const val MAIN_DISPATCH_TIMEOUT_MS = 5_000L
    }
}

internal enum class PerformanceOverlayTransitionState {
    Expanded,
    Collapsing,
    Minimized,
    Expanding;

    fun requestCollapse(): PerformanceOverlayTransitionState = when (this) {
        Expanded, Expanding -> Collapsing
        Collapsing, Minimized -> this
    }

    fun requestExpand(): PerformanceOverlayTransitionState = when (this) {
        Minimized, Collapsing -> Expanding
        Expanding, Expanded -> this
    }

    fun completeAnimation(): PerformanceOverlayTransitionState = when (this) {
        Collapsing -> Minimized
        Expanding -> Expanded
        Expanded, Minimized -> this
    }
}

internal fun <T> awaitMainDispatch(
    post: (Runnable) -> Boolean,
    await: (Long, TimeUnit) -> Boolean,
    token: MainDispatchCancellationToken = MainDispatchCancellationToken(),
    cancel: () -> Unit = {},
    block: () -> T
): Result<T> {
    val result = AtomicReference<Result<T>>()
    val task = Runnable { result.set(token.runIfActive(block)) }
    return awaitMainDispatch(post, await, cancel, token, task, result)
}

private fun <T> awaitMainDispatch(
    post: (Runnable) -> Boolean,
    await: (Long, TimeUnit) -> Boolean,
    cancel: () -> Unit,
    token: MainDispatchCancellationToken,
    task: Runnable,
    result: AtomicReference<Result<T>>
): Result<T> {
    if (!post(task)) return Result.failure(IllegalStateException("主线程任务提交失败"))
    return try {
        if (!await(MAIN_DISPATCH_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
            token.cancel()
            cancel()
            result.get() ?: Result.failure(IllegalStateException("主线程窗口操作等待超时"))
        } else {
            result.get() ?: Result.failure(IllegalStateException("主线程窗口操作未返回结果"))
        }
    } catch (interrupted: InterruptedException) {
        token.cancel()
        cancel()
        Thread.currentThread().interrupt()
        result.get() ?: Result.failure(interrupted)
    }
}

private fun awaitMainUnitDispatch(
    post: (Runnable) -> Boolean,
    await: (Long, TimeUnit) -> Boolean,
    cancel: () -> Unit,
    token: MainDispatchCancellationToken,
    task: Runnable,
    result: AtomicReference<Result<Unit>>
): Result<Unit> {
    if (!post(task)) return Result.failure(IllegalStateException("主线程任务提交失败"))
    return try {
        if (!await(MAIN_DISPATCH_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
            if (token.cancel()) {
                cancel()
                Result.failure(IllegalStateException("主线程窗口操作等待超时"))
            } else {
                result.get() ?: Result.success(Unit)
            }
        } else {
            result.get() ?: Result.failure(IllegalStateException("主线程窗口操作未返回结果"))
        }
    } catch (interrupted: InterruptedException) {
        val cancelled = token.cancel()
        if (cancelled) cancel()
        Thread.currentThread().interrupt()
        result.get() ?: if (token.isCommitted) Result.success(Unit) else Result.failure(interrupted)
    }
}

internal class MainDispatchCancellationToken {
    private var state = State.ACTIVE

    val isCancelled: Boolean
        @Synchronized get() = state == State.CANCELLED

    val isCommitted: Boolean
        @Synchronized get() = state == State.COMMITTED

    @Synchronized
    fun cancel(): Boolean {
        if (state != State.ACTIVE) return false
        state = State.CANCELLED
        return true
    }

    @Synchronized
    fun ensureActive() {
        check(state == State.ACTIVE) { "主线程窗口操作已取消" }
    }

    @Synchronized
    fun commit(block: () -> Unit): Boolean {
        if (state != State.ACTIVE) return false
        block()
        state = State.COMMITTED
        return true
    }

    fun <T> runIfActive(block: () -> T): Result<T> = runCatching {
        ensureActive()
        block()
    }

    private enum class State { ACTIVE, CANCELLED, COMMITTED }
}

private const val MAIN_DISPATCH_TIMEOUT_MS = 5_000L

internal fun constrainOverlayPosition(position: Int, screenSize: Int, measuredWindowSize: Int): Int =
    position.coerceIn(0, (screenSize - measuredWindowSize.coerceAtLeast(0)).coerceAtLeast(0))

internal data class PerformanceChartSeries(
    val fpsX: List<Double>,
    val fpsY: List<Float>,
    val frameTimeX: List<Double>,
    val frameTimeY: List<Float>
)

internal fun buildPerformanceChartSeries(samples: List<PerformanceSample>): PerformanceChartSeries {
    val origin = samples.firstOrNull()?.timestampMs ?: 0L
    val fpsX = samples.map { (it.timestampMs - origin) / 1_000.0 }
    val frameSamples = samples.filter { it.frameTimeMs != null }
    return PerformanceChartSeries(
        fpsX = fpsX,
        fpsY = samples.map(PerformanceSample::fps),
        frameTimeX = frameSamples.map { (it.timestampMs - origin) / 1_000.0 },
        frameTimeY = frameSamples.map { requireNotNull(it.frameTimeMs) }
    )
}

private class OverlayLifecycleOwner : SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    override val savedStateRegistry = savedStateController.savedStateRegistry
    override val viewModelStore = ViewModelStore()
    override val lifecycle: Lifecycle = registry
    fun start() {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }
    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}

@Composable
private fun PerformanceMetrics(sample: PerformanceSample?) {
    val recentSample = sample?.timestampMs?.let {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it))
    } ?: "不可用"
    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
        ) {
            MetricTile("FPS", (sample?.fps?.roundToInt() ?: 0).toString(), Modifier.weight(1f))
            MetricTile(
                "帧间隔",
                sample?.frameTimeMs?.let { String.format(Locale.getDefault(), "%.1f ms", it) } ?: "--",
                Modifier.weight(1f)
            )
            MetricTile(
                "JS 堆",
                sample?.memoryMb?.let { String.format(Locale.getDefault(), "%.1f MB", it) } ?: "--",
                Modifier.weight(1f)
            )
        }
        Text(
            "${if (sample == null) "等待采样" else "采样中"}  ·  $recentSample",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(value, style = MaterialTheme.typography.titleSmall, fontFamily = FontFamily.Monospace, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun NativePerformanceChart(samples: List<PerformanceSample>, modifier: Modifier = Modifier) {
    if (samples.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) { Text("等待性能样本") }
        return
    }
    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(samples) {
        val series = buildPerformanceChartSeries(samples)
        producer.runTransaction {
            lineSeries {
                series(x = series.fpsX, y = series.fpsY)
                if (series.frameTimeY.isNotEmpty()) series(x = series.frameTimeX, y = series.frameTimeY)
            }
        }
    }
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("性能趋势", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text("FPS · 帧间隔 ms", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberLineCartesianLayer(),
                startAxis = VerticalAxis.rememberStart(),
                bottomAxis = HorizontalAxis.rememberBottom()
            ),
            modelProducer = producer,
            modifier = Modifier.fillMaxSize()
        )
    }
}
