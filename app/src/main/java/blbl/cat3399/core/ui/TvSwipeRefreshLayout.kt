package blbl.cat3399.core.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import android.widget.ImageView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout

/**
 * 替换系统默认的白色圆形转盘，在刷新时以无底框的三圆点波浪跳动动画呈现。
 * 保持与 SwipeRefreshLayout 100% API 兼容。
 */
class TvSwipeRefreshLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : SwipeRefreshLayout(context, attrs) {

    private val density = resources.displayMetrics.density
    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#E626262A")
    }
    private val pillRect = android.graphics.RectF()
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.BLACK
    }

    private var systemCircleView: View? = null
    private var spinnerProgress: Float = 0f
    private var lastFrameMs: Long = 0L

    init {
        setProgressBackgroundColorSchemeColor(Color.TRANSPARENT)
        setColorSchemeColors(Color.TRANSPARENT)
        setSlingshotDistance(0)
        setProgressViewOffset(false, -200, -200)
    }

    override fun onViewAdded(child: View?) {
        super.onViewAdded(child)
        if (child is ImageView && child.javaClass.name.contains("CircleImageView")) {
            systemCircleView = child
            child.alpha = 0f
            child.visibility = View.INVISIBLE
            child.elevation = 0f
        }
    }

    private fun hideSystemCircleView() {
        val cached = systemCircleView
        if (cached != null) {
            if (cached.visibility != View.INVISIBLE) {
                cached.alpha = 0f
                cached.visibility = View.INVISIBLE
                cached.elevation = 0f
            }
            return
        }
        for (i in 0 until childCount) {
            val child: View = getChildAt(i)
            if (child is ImageView && child.javaClass.name.contains("CircleImageView")) {
                systemCircleView = child
                child.alpha = 0f
                child.visibility = View.INVISIBLE
                child.elevation = 0f
                return
            }
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        hideSystemCircleView()
    }

    override fun setRefreshing(refreshing: Boolean) {
        super.setRefreshing(refreshing)
        hideSystemCircleView()
        if (refreshing || spinnerProgress > 0f) {
            invalidate()
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)

        val target = if (isRefreshing) 1f else 0f
        if (target == 0f && spinnerProgress <= 0.01f) {
            lastFrameMs = 0L
            return
        }

        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrameMs > 0L) (now - lastFrameMs).coerceIn(0L, 64L) else 16L
        lastFrameMs = now

        if (spinnerProgress != target) {
            val delta = dt.toFloat() / FADE_DURATION_MS
            spinnerProgress = if (target > spinnerProgress) {
                (spinnerProgress + delta).coerceAtMost(1f)
            } else {
                (spinnerProgress - delta).coerceAtLeast(0f)
            }
        }

        if (spinnerProgress <= 0.01f) {
            lastFrameMs = 0L
            return
        }

        val ease = 1f - (1f - spinnerProgress) * (1f - spinnerProgress)
        val boxW = 68f * density
        val boxH = 34f * density
        val cornerR = 12f * density
        val topOffset = (16f - (1f - ease) * 10f) * density
        val cx = width / 2f
        val cy = topOffset + boxH / 2f

        pillRect.set(cx - boxW / 2f, cy - boxH / 2f, cx + boxW / 2f, cy + boxH / 2f)

        canvas.save()
        val scale = 0.9f + 0.1f * ease
        canvas.scale(scale, scale, cx, cy)

        pillBgPaint.alpha = (230 * ease).toInt().coerceIn(0, 255)
        canvas.drawRoundRect(pillRect, cornerR, cornerR, pillBgPaint)

        TvLoadingIndicatorView.drawBouncingDots(
            canvas = canvas,
            cx = cx,
            cy = cy,
            dotRadius = 3.6f * density,
            spacing = 13f * density,
            bounceAmplitude = 4.8f * density,
            nowMs = now,
            alphaFactor = ease,
            dotPaint = dotPaint,
            shadowPaint = shadowPaint,
        )
        canvas.restore()

        postInvalidateOnAnimation()
    }

    companion object {
        private const val FADE_DURATION_MS = 160f
    }
}
