package blbl.cat3399.core.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * 极简三圆点波浪上下跳动加载指示器（纯白圆点 + 轻柔暗晕，无需底框即可在任意亮暗画面清晰可见）。
 */
class TvLoadingIndicatorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.BLACK
    }
    private var running: Boolean = false

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            invalidate()
            postOnAnimation(this)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimationState()
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateAnimationState()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateAnimationState()
    }

    private fun updateAnimationState() {
        val shouldRun = isAttachedToWindow && windowVisibility == VISIBLE && isShown
        if (shouldRun) startAnimation() else stopAnimation()
    }

    private fun startAnimation() {
        if (running) return
        running = true
        removeCallbacks(tick)
        postOnAnimation(tick)
    }

    private fun stopAnimation() {
        running = false
        removeCallbacks(tick)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val density = resources.displayMetrics.density
        val defaultW = (52f * density).toInt()
        val defaultH = (28f * density).toInt()
        setMeasuredDimension(
            resolveSize(defaultW, widthMeasureSpec),
            resolveSize(defaultH, heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val availW = (width - paddingLeft - paddingRight).toFloat()
        val availH = (height - paddingTop - paddingBottom).toFloat()
        if (availW <= 0f || availH <= 0f) return

        val cx = paddingLeft + availW / 2f
        val cy = paddingTop + availH / 2f
        val dotRadius = min(availW / 9.8f, availH / 4.7f).coerceAtLeast(3f)
        val spacing = dotRadius * 3.4f
        val bounceAmplitude = (availH / 2f - dotRadius * 1.4f).coerceIn(dotRadius * 0.9f, dotRadius * 1.6f)

        drawBouncingDots(
            canvas = canvas,
            cx = cx,
            cy = cy,
            dotRadius = dotRadius,
            spacing = spacing,
            bounceAmplitude = bounceAmplitude,
            nowMs = SystemClock.uptimeMillis(),
            alphaFactor = 1f,
            dotPaint = dotPaint,
            shadowPaint = shadowPaint,
        )
    }

    companion object {
        private const val CYCLE_MS = 960L
        private const val PHASE_SHIFT_MS = 160L
        private const val DOT_COUNT = 3

        internal fun drawBouncingDots(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            dotRadius: Float,
            spacing: Float,
            bounceAmplitude: Float,
            nowMs: Long,
            alphaFactor: Float,
            dotPaint: Paint,
            shadowPaint: Paint,
        ) {
            val startX = cx - spacing
            for (i in 0 until DOT_COUNT) {
                val elapsed = ((nowMs - i * PHASE_SHIFT_MS) % CYCLE_MS + CYCLE_MS) % CYCLE_MS
                val phase = (elapsed.toFloat() / CYCLE_MS.toFloat()) * 2f * PI.toFloat()
                // Smooth wave bounce with gentle alpha breathing
                val wave = sin(phase)
                val offsetY = -wave * bounceAmplitude
                val dotAlpha = (0.58f + 0.42f * ((wave + 1f) * 0.5f)) * alphaFactor
                val x = startX + i * spacing
                val y = cy + offsetY

                // Subtle dark halo behind each white dot so it stays crisp even on bright scenes without a box.
                shadowPaint.alpha = (95 * dotAlpha).toInt().coerceIn(0, 255)
                canvas.drawCircle(x, y + dotRadius * 0.22f, dotRadius * 1.18f, shadowPaint)

                dotPaint.alpha = (255 * dotAlpha).toInt().coerceIn(0, 255)
                canvas.drawCircle(x, y, dotRadius, dotPaint)
            }
        }
    }
}
