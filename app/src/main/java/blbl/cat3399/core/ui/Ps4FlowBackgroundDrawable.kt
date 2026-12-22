package blbl.cat3399.core.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Neutral dark-charcoal / obsidian animated gradient backdrop inspired by PS4 system UI.
 * Pure neutral grays (no blue cast) with gentle drifting light bands.
 */
class Ps4FlowBackgroundDrawable : Drawable() {
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val orbPaint1 = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val orbPaint2 = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val orbPaint3 = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

    private var phase: Float = 0f
    private var lastWidth: Int = -1
    private var lastHeight: Int = -1

    fun setPhase(nextPhase: Float) {
        phase = nextPhase
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return

        val angle = phase * (2.0 * PI)

        // Subtle shifting neutral dark-gray base gradient.
        val dx = (cos(angle) * 0.22).toFloat()
        val dy = (sin(angle) * 0.16).toFloat()
        basePaint.shader =
            LinearGradient(
                b.left + w * (0.0f + dx),
                b.top + h * (0.0f + dy),
                b.left + w * (1.0f - dx),
                b.top + h * (1.0f - dy),
                intArrayOf(
                    Color.rgb(14, 14, 16),
                    Color.rgb(26, 26, 29),
                    Color.rgb(16, 16, 18),
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        canvas.drawRect(b, basePaint)

        val maxDim = max(w, h)

        // Orb 1: broad neutral silver-gray silk sweep.
        val cx1 = b.left + w * (0.26f + 0.30f * cos(angle).toFloat())
        val cy1 = b.top + h * (0.34f + 0.22f * sin(angle).toFloat())
        val r1 = maxDim * (0.56f + 0.06f * sin(angle * 2.0).toFloat())
        orbPaint1.shader =
            RadialGradient(
                cx1,
                cy1,
                r1,
                intArrayOf(Color.argb(95, 92, 92, 98), Color.argb(0, 92, 92, 98)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        canvas.drawRect(b, orbPaint1)

        // Orb 2: softer warm-neutral charcoal glow drifting counter-phase.
        val cx2 = b.left + w * (0.78f + 0.26f * sin(angle + 1.4).toFloat())
        val cy2 = b.top + h * (0.68f + 0.22f * cos(angle + 0.8).toFloat())
        val r2 = maxDim * (0.52f + 0.07f * cos(angle * 1.5).toFloat())
        orbPaint2.shader =
            RadialGradient(
                cx2,
                cy2,
                r2,
                intArrayOf(Color.argb(85, 76, 76, 82), Color.argb(0, 76, 76, 82)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        canvas.drawRect(b, orbPaint2)

        // Orb 3: subtle brighter mist highlight for unmistakable slow motion.
        val cx3 = b.left + w * (0.50f + 0.34f * sin(angle * 1.0 + 2.7).toFloat())
        val cy3 = b.top + h * (0.22f + 0.18f * cos(angle * 2.0 + 1.5).toFloat())
        val r3 = maxDim * (0.40f + 0.05f * sin(angle * 2.0).toFloat())
        orbPaint3.shader =
            RadialGradient(
                cx3,
                cy3,
                r3,
                intArrayOf(Color.argb(54, 128, 128, 136), Color.argb(0, 128, 128, 136)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        canvas.drawRect(b, orbPaint3)

        if (lastWidth != b.width() || lastHeight != b.height()) {
            lastWidth = b.width()
            lastHeight = b.height()
            vignettePaint.shader =
                RadialGradient(
                    b.exactCenterX(),
                    b.exactCenterY(),
                    maxDim * 0.74f,
                    intArrayOf(Color.argb(0, 0, 0, 0), Color.argb(95, 6, 6, 8)),
                    floatArrayOf(0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
        }
        canvas.drawRect(b, vignettePaint)
    }

    override fun setAlpha(alpha: Int) {
        basePaint.alpha = alpha
        orbPaint1.alpha = alpha
        orbPaint2.alpha = alpha
        orbPaint3.alpha = alpha
        vignettePaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        basePaint.colorFilter = colorFilter
        orbPaint1.colorFilter = colorFilter
        orbPaint2.colorFilter = colorFilter
        orbPaint3.colorFilter = colorFilter
        vignettePaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}

class Ps4FlowBackgroundView(context: Context) : View(context) {
    private val drawable = Ps4FlowBackgroundDrawable()
    private var animator: ValueAnimator? = null
    private var isStarted: Boolean = false

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        drawable.setBounds(0, 0, w, h)
    }

    override fun onDraw(canvas: Canvas) {
        drawable.draw(canvas)
    }

    fun start() {
        if (isStarted) return
        isStarted = true
        val existing = animator
        if (existing != null) {
            if (existing.isPaused) {
                existing.resume()
            } else if (!existing.isRunning) {
                existing.start()
            }
            return
        }
        animator =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 14_000L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.RESTART
                interpolator = LinearInterpolator()
                addUpdateListener { anim ->
                    drawable.setPhase(anim.animatedValue as Float)
                    invalidate()
                }
                start()
            }
    }

    fun stop() {
        isStarted = false
        animator?.pause()
    }

    fun release() {
        isStarted = false
        animator?.cancel()
        animator = null
    }
}
