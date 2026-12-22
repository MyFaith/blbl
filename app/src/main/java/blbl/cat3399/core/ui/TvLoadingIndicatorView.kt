package blbl.cat3399.core.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 简约白色渐变弧线转圈加载指示器（头部纯白实色，向尾部平滑透明渐变）。
 */
class TvLoadingIndicatorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#24FFFFFF")
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }
    private val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val arcRect = RectF()
    private val shaderMatrix = Matrix()
    private var cachedShader: SweepGradient? = null
    private var cachedCx: Float = Float.NaN
    private var cachedCy: Float = Float.NaN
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
        val defaultSize = (36f * resources.displayMetrics.density).toInt()
        setMeasuredDimension(
            resolveSize(defaultSize, widthMeasureSpec),
            resolveSize(defaultSize, heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val availW = (width - paddingLeft - paddingRight).toFloat()
        val availH = (height - paddingTop - paddingBottom).toFloat()
        val size = min(availW, availH)
        if (size <= 0f) return

        val cx = paddingLeft + availW / 2f
        val cy = paddingTop + availH / 2f
        val shader = ensureShader(cx, cy)
        val rotationDeg = ((SystemClock.uptimeMillis() % ROTATION_DURATION_MS).toFloat() / ROTATION_DURATION_MS) * 360f
        drawGradientArcSpinner(
            canvas = canvas,
            cx = cx,
            cy = cy,
            radius = size / 2f,
            rotationDeg = rotationDeg,
            alphaFactor = 1f,
            trackPaint = trackPaint,
            arcPaint = arcPaint,
            capPaint = capPaint,
            arcRect = arcRect,
            sweepShader = shader,
        )
    }

    private fun ensureShader(cx: Float, cy: Float): SweepGradient {
        val current = cachedShader
        if (current != null && cachedCx == cx && cachedCy == cy) return current
        return createGradientShader(cx, cy).also {
            cachedShader = it
            cachedCx = cx
            cachedCy = cy
        }
    }

    companion object {
        internal const val ROTATION_DURATION_MS = 900L
        private const val SWEEP_DEGREES = 260f

        // 尾部透明 -> 中段柔白 -> 头部纯白实色
        private val GRADIENT_COLORS = intArrayOf(
            Color.parseColor("#00FFFFFF"),
            Color.parseColor("#55FFFFFF"),
            Color.parseColor("#B8FFFFFF"),
            Color.parseColor("#FFFFFFFF"),
            Color.parseColor("#00FFFFFF"),
        )
        private val GRADIENT_POSITIONS = floatArrayOf(
            0f,
            0.35f,
            0.62f,
            SWEEP_DEGREES / 360f,
            1f,
        )

        internal fun createGradientShader(cx: Float, cy: Float): SweepGradient =
            SweepGradient(cx, cy, GRADIENT_COLORS, GRADIENT_POSITIONS)

        internal fun drawGradientArcSpinner(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            radius: Float,
            rotationDeg: Float,
            alphaFactor: Float,
            trackPaint: Paint,
            arcPaint: Paint,
            capPaint: Paint,
            arcRect: RectF,
            sweepShader: SweepGradient,
        ) {
            val strokeW = (radius * 0.19f).coerceAtLeast(2.4f)
            val drawR = radius - strokeW / 2f
            if (drawR <= 0f) return

            arcRect.set(cx - drawR, cy - drawR, cx + drawR, cy + drawR)

            // 1. 极淡底轨圆环
            trackPaint.strokeWidth = strokeW
            trackPaint.color = Color.argb((32 * alphaFactor).toInt().coerceIn(0, 255), 255, 255, 255)
            canvas.drawCircle(cx, cy, drawR, trackPaint)

            // 2. 白色渐变弧线（随时间旋转，复用缓存的 SweepGradient）
            canvas.save()
            canvas.rotate(rotationDeg, cx, cy)

            arcPaint.shader = sweepShader
            arcPaint.strokeWidth = strokeW
            arcPaint.alpha = (255 * alphaFactor).toInt().coerceIn(0, 255)
            canvas.drawArc(arcRect, 0f, SWEEP_DEGREES, false, arcPaint)

            // 3. 在弧线头部画一颗纯白圆头端点，保证圆润且无接缝
            val endRad = SWEEP_DEGREES.toDouble() * PI / 180.0
            val capX = cx + drawR * cos(endRad).toFloat()
            val capY = cy + drawR * sin(endRad).toFloat()
            capPaint.color = Color.argb((255 * alphaFactor).toInt().coerceIn(0, 255), 255, 255, 255)
            canvas.drawCircle(capX, capY, strokeW / 2f, capPaint)

            canvas.restore()
        }
    }
}
