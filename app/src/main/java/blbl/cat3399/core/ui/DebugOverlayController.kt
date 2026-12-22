package blbl.cat3399.core.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.util.TypedValue
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import blbl.cat3399.core.image.ImageLoader
import blbl.cat3399.core.net.BiliClient
import java.util.Locale

/**
 * 全局调试性能浮层控制器：开启「调试模式」后，在屏幕左下角固定显示
 * 实时帧率、单帧耗时、内存占用、图片缓存与当前页面名称。
 */
internal class DebugOverlayController(private val activity: Activity) {
    private var overlayView: TextView? = null
    private var running: Boolean = false

    private var lastFrameNanos: Long = 0L
    private var windowStartElapsedMs: Long = 0L
    private var frameCount: Int = 0
    private var maxFrameMs: Float = 0f
    private var lastFps: Int = 0
    private var lastAvgFrameMs: Float = 0f
    private var lastMaxFrameMs: Float = 0f

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            if (lastFrameNanos > 0L) {
                val frameMs = (frameTimeNanos - lastFrameNanos) / 1_000_000f
                if (frameMs > maxFrameMs) maxFrameMs = frameMs
                frameCount++
            }
            lastFrameNanos = frameTimeNanos

            val nowMs = SystemClock.elapsedRealtime()
            val elapsedMs = nowMs - windowStartElapsedMs
            if (elapsedMs >= UPDATE_INTERVAL_MS) {
                lastFps = if (elapsedMs > 0L) ((frameCount * 1000f) / elapsedMs).toInt() else 0
                lastAvgFrameMs = if (frameCount > 0) elapsedMs.toFloat() / frameCount else 0f
                lastMaxFrameMs = maxFrameMs
                frameCount = 0
                maxFrameMs = 0f
                windowStartElapsedMs = nowMs
                renderText()
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun sync(isResumed: Boolean) {
        val shouldShow = isResumed && runCatching { BiliClient.prefs.appDebugOverlayEnabled }.getOrDefault(false)
        if (shouldShow) {
            ensureView()
            overlayView?.visibility = View.VISIBLE
            start()
        } else {
            stop()
            overlayView?.visibility = View.GONE
        }
    }

    fun release() {
        stop()
        val view = overlayView ?: return
        (view.parent as? ViewGroup)?.removeView(view)
        overlayView = null
    }

    private fun start() {
        if (running) return
        running = true
        lastFrameNanos = 0L
        windowStartElapsedMs = SystemClock.elapsedRealtime()
        frameCount = 0
        maxFrameMs = 0f
        renderText()
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun stop() {
        if (!running) return
        running = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    private fun ensureView() {
        if (overlayView != null) return
        val root = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val density = activity.resources.displayMetrics.density
        val padH = (10f * density).toInt()
        val padV = (6f * density).toInt()
        val margin = (14f * density).toInt()

        val tv = TextView(activity).apply {
            isClickable = false
            isFocusable = false
            isFocusableInTouchMode = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setLineSpacing(2f * density, 1f)
            setPadding(padH, padV, padH, padV)
            setTextColor(Color.parseColor("#E5F5F7"))
            elevation = 100f * density
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8f * density
                setColor(Color.parseColor("#C8141418"))
            }
        }
        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.START,
        ).apply {
            leftMargin = margin
            bottomMargin = margin
        }
        root.addView(tv, lp)
        overlayView = tv
    }

    private fun renderText() {
        val tv = overlayView ?: return
        val rt = Runtime.getRuntime()
        val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024f * 1024f)
        val maxMb = rt.maxMemory() / (1024f * 1024f)
        val pageName = activity.javaClass.simpleName
            .removeSuffix("Activity")
            .ifBlank { "App" }

        val fpsColor = when {
            lastFps == 0 -> "#E5F5F7"
            lastFps >= 50 -> "#69F0AE"
            lastFps >= 30 -> "#FFD54F"
            else -> "#FF6E6E"
        }
        tv.setTextColor(Color.parseColor(fpsColor))
        tv.text = String.format(
            Locale.US,
            "FPS %2d | %.1fms (max %.0f)\nMEM %.0f/%.0fMB | IMG %s\nPAGE %s",
            lastFps,
            lastAvgFrameMs,
            lastMaxFrameMs,
            usedMb,
            maxMb,
            ImageLoader.cacheStatsText(),
            pageName,
        )
        tv.bringToFront()
    }

    companion object {
        private const val UPDATE_INTERVAL_MS = 500L
    }
}
