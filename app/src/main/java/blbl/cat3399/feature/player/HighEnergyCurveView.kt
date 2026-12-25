package blbl.cat3399.feature.player

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import blbl.cat3399.core.model.Danmaku
import blbl.cat3399.core.model.isHighLiked

/**
 * Lightweight smooth heatmap curve rendered directly above the player seekbar.
 * Pre-computes Paths and LinearGradients only when values or size change,
 * ensuring zero per-frame allocations during playback and scrubbing.
 */
class HighEnergyCurveView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private var values: FloatArray? = null
    private var progressFraction: Float = 0f

    private val density = context.resources.displayMetrics.density
    private val horizontalInsetPx = density * 6f
    private val topPaddingPx = density * 2f

    private val fillPath = Path()
    private val strokePath = Path()
    private var pathValid = false

    private val playedFillPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

    private val unplayedFillPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

    private val playedStrokePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0xFFFFFFFF.toInt()
            strokeWidth = (density * 1.8f).coerceAtLeast(1.8f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

    private val unplayedStrokePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0x88FFFFFF.toInt()
            strokeWidth = (density * 1.2f).coerceAtLeast(1.2f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

    init {
        isFocusable = false
        isClickable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setValues(newValues: FloatArray?) {
        values = newValues
        rebuildPaths()
        invalidate()
    }

    fun clear() {
        if (values == null) return
        values = null
        pathValid = false
        fillPath.reset()
        strokePath.reset()
        invalidate()
    }

    fun setProgressFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        if (kotlin.math.abs(progressFraction - clamped) < 0.0005f) return
        progressFraction = clamped
        if (visibility == VISIBLE && pathValid) {
            invalidate()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateGradients(h.toFloat())
        rebuildPaths()
    }

    private fun updateGradients(heightF: Float) {
        if (heightF <= 1f) return
        playedFillPaint.shader =
            LinearGradient(
                0f,
                topPaddingPx,
                0f,
                heightF,
                0x99FFFFFF.toInt(),
                0x22FFFFFF.toInt(),
                Shader.TileMode.CLAMP,
            )
        unplayedFillPaint.shader =
            LinearGradient(
                0f,
                topPaddingPx,
                0f,
                heightF,
                0x4DFFFFFF.toInt(),
                0x12FFFFFF.toInt(),
                Shader.TileMode.CLAMP,
            )
    }

    private fun rebuildPaths() {
        fillPath.reset()
        strokePath.reset()
        pathValid = false

        val data = values ?: return
        if (data.size < 2) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= horizontalInsetPx * 2f + 2f || h <= topPaddingPx + 2f) return

        val left = horizontalInsetPx
        val right = w - horizontalInsetPx
        val drawWidth = right - left
        val baseY = h
        val maxPeakHeight = (h - topPaddingPx).coerceAtLeast(2f)
        val count = data.size

        fun xAt(index: Int): Float = left + drawWidth * (index.toFloat() / (count - 1).toFloat())
        fun yAt(index: Int): Float = baseY - (data[index].coerceIn(0f, 1f) * maxPeakHeight)

        val x0 = xAt(0)
        val y0 = yAt(0)

        strokePath.moveTo(x0, y0)
        fillPath.moveTo(x0, baseY)
        fillPath.lineTo(x0, y0)

        for (i in 0 until count - 1) {
            val x1 = xAt(i)
            val y1 = yAt(i)
            val x2 = xAt(i + 1)
            val y2 = yAt(i + 1)
            val midX = (x1 + x2) * 0.5f
            strokePath.cubicTo(midX, y1, midX, y2, x2, y2)
            fillPath.cubicTo(midX, y1, midX, y2, x2, y2)
        }

        fillPath.lineTo(xAt(count - 1), baseY)
        fillPath.close()
        pathValid = true
    }

    override fun onDraw(canvas: Canvas) {
        if (!pathValid && values != null && width > 0 && height > 0) {
            if (playedFillPaint.shader == null) {
                updateGradients(height.toFloat())
            }
            rebuildPaths()
        }
        if (!pathValid) return
        val w = width.toFloat()
        val h = height.toFloat()
        val left = horizontalInsetPx
        val right = (w - horizontalInsetPx).coerceAtLeast(left)
        val splitX = left + (right - left) * progressFraction

        // Draw unplayed portion (right of progress)
        if (splitX < w) {
            canvas.save()
            canvas.clipRect(splitX, 0f, w, h)
            canvas.drawPath(fillPath, unplayedFillPaint)
            canvas.drawPath(strokePath, unplayedStrokePaint)
            canvas.restore()
        }

        // Draw played portion (left of progress)
        if (splitX > 0f) {
            canvas.save()
            canvas.clipRect(0f, 0f, splitX, h)
            canvas.drawPath(fillPath, playedFillPaint)
            canvas.drawPath(strokePath, playedStrokePaint)
            canvas.restore()
        }
    }
}

internal fun buildHighEnergyCurve(
    danmakus: Sequence<Danmaku>,
    durationMs: Long,
    bucketCount: Int = 64,
): FloatArray? {
    if (durationMs <= 0L || bucketCount < 8) return null
    val buckets = FloatArray(bucketCount)
    var totalCount = 0
    val durationF = durationMs.toFloat()

    for (dm in danmakus) {
        val t = dm.timeMs
        if (t < 0 || t > durationMs) continue
        val idx = ((t.toFloat() / durationF) * bucketCount).toInt().coerceIn(0, bucketCount - 1)
        buckets[idx] += if (dm.isHighLiked) 2.0f else 1.0f
        totalCount++
    }
    if (totalCount < 5) return null

    // Two-pass light Gaussian-like smoothing [0.2, 0.6, 0.2] for organic peaks.
    var smoothed = buckets
    repeat(2) {
        val next = FloatArray(bucketCount)
        for (i in 0 until bucketCount) {
            val prev = smoothed[(i - 1).coerceAtLeast(0)]
            val curr = smoothed[i]
            val succ = smoothed[(i + 1).coerceAtMost(bucketCount - 1)]
            next[i] = prev * 0.2f + curr * 0.6f + succ * 0.2f
        }
        smoothed = next
    }

    val sorted = smoothed.copyOf().apply { sort() }
    val p95Index = ((bucketCount - 1) * 0.95f).toInt().coerceIn(0, bucketCount - 1)
    val refMax = sorted[p95Index].takeIf { it > 0f } ?: sorted.last()
    if (refMax <= 0f) return null

    val result = FloatArray(bucketCount)
    for (i in 0 until bucketCount) {
        val linear = (smoothed[i] / refMax).coerceIn(0f, 1f)
        // Mild square-root compression keeps secondary peaks clearly readable even beside huge spikes.
        val shaped = kotlin.math.sqrt(linear.toDouble()).toFloat()
        result[i] = 0.08f + shaped * 0.92f
    }
    return result
}
