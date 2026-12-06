package blbl.cat3399.core.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.ViewTreeObserver
import kotlin.math.max
import kotlin.math.min

/**
 * Real-time Apple tvOS frosted-glass (backdrop blur) view that works on API 21+.
 *
 * Captures the region of [blurTarget] directly behind this view at a small downsampled
 * resolution, runs a fast multi-pass box blur (approximating Gaussian blur), and renders
 * the blurred backdrop clipped to a rounded rect/capsule with Apple-style glass tint,
 * subtle top sheen, and specular rim border.
 */
class TvOsGlassBlurView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    var cornerRadiusPx: Float = 24f * resources.displayMetrics.density
        set(value) {
            if (field != value) {
                field = value
                updateClipPath()
                invalidate()
            }
        }

    var pillShape: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                updateClipPath()
                invalidate()
            }
        }

    var glassTintColor: Int = 0x701C1C1E
        set(value) {
            field = value
            invalidate()
        }

    var drawBorder: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    var drawRightHairline: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var blurRadius: Int = 6
    var downsampleFactor: Int = 8

    private var blurTarget: View? = null
    private var blurBitmap: Bitmap? = null
    private var blurCanvas: Canvas? = null
    private var isCapturing: Boolean = false
    private var lastCaptureMs: Long = 0L

    private val clipPath = Path()
    private val rectF = RectF()
    private val srcRect = Rect()
    private val dstRect = Rect()
    private val selfLoc = IntArray(2)
    private val targetLoc = IntArray(2)
    private val backdropLoc = IntArray(2)

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * resources.displayMetrics.density
        }

    private val preDrawListener =
        ViewTreeObserver.OnPreDrawListener {
            if (isShown && width > 0 && height > 0 && blurTarget != null) {
                val now = android.os.SystemClock.uptimeMillis()
                if (now - lastCaptureMs >= 32L) {
                    lastCaptureMs = now
                    invalidate()
                }
            }
            true
        }

    fun attachTo(target: View) {
        if (blurTarget === target) return
        detachTarget()
        blurTarget = target
        target.viewTreeObserver.addOnPreDrawListener(preDrawListener)
        invalidate()
    }

    fun bindFloatingTabBar(
        tabLayout: View,
        target: View,
        childFragmentManager: androidx.fragment.app.FragmentManager? = null,
        topPaddingDp: Int = 82,
    ) {
        pillShape = true
        glassTintColor = 0x42242426
        blurRadius = 6
        attachTo(target)
        tabLayout.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val lp = layoutParams
            if (lp != null && (lp.width != tabLayout.width || lp.height != tabLayout.height)) {
                lp.width = tabLayout.width
                lp.height = tabLayout.height
                layoutParams = lp
            }
        }
        if (childFragmentManager != null) {
            val topPx = (topPaddingDp * resources.displayMetrics.density).toInt()
            childFragmentManager.registerFragmentLifecycleCallbacks(
                object : androidx.fragment.app.FragmentManager.FragmentLifecycleCallbacks() {
                    override fun onFragmentViewCreated(
                        fm: androidx.fragment.app.FragmentManager,
                        f: androidx.fragment.app.Fragment,
                        v: View,
                        savedInstanceState: android.os.Bundle?,
                    ) {
                        val rv = v.findViewById<androidx.recyclerview.widget.RecyclerView>(blbl.cat3399.R.id.recycler) ?: return
                        if (rv.paddingTop < topPx) {
                            rv.clipToPadding = false
                            rv.setPadding(rv.paddingLeft, topPx, rv.paddingRight, rv.paddingBottom)
                        }
                    }
                },
                false,
            )
        }
    }

    fun bindFrostedCard(
        target: View?,
        cornerRadiusDp: Float = 28f,
    ) {
        pillShape = false
        cornerRadiusPx = cornerRadiusDp * resources.displayMetrics.density
        glassTintColor = 0x42242426
        blurRadius = 6
        if (target != null) {
            attachTo(target)
        }
    }

    fun detachTarget() {
        val old = blurTarget
        if (old != null && old.viewTreeObserver.isAlive) {
            old.viewTreeObserver.removeOnPreDrawListener(preDrawListener)
        }
        blurTarget = null
    }

    override fun onDetachedFromWindow() {
        detachTarget()
        blurBitmap?.recycle()
        blurBitmap = null
        blurCanvas = null
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateClipPath()
        if (w > 0 && h > 0) {
            sheenPaint.shader =
                LinearGradient(
                    0f,
                    0f,
                    0f,
                    h.toFloat(),
                    intArrayOf(0x28FFFFFF, 0x0EFFFFFF, 0x04FFFFFF, 0x12FFFFFF),
                    floatArrayOf(0f, 0.38f, 0.78f, 1f),
                    Shader.TileMode.CLAMP,
                )
            borderPaint.shader =
                LinearGradient(
                    0f,
                    0f,
                    0f,
                    h.toFloat(),
                    intArrayOf(0x5CFFFFFF, 0x24FFFFFF, 0x33FFFFFF),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
        }
    }

    private fun updateClipPath() {
        rectF.set(0f, 0f, width.toFloat(), height.toFloat())
        val r = if (pillShape) height / 2f else cornerRadiusPx
        clipPath.reset()
        clipPath.addRoundRect(rectF, r, r, Path.Direction.CW)
    }

    override fun onDraw(canvas: Canvas) {
        if (isCapturing || width <= 0 || height <= 0) return
        val r = if (pillShape) height / 2f else cornerRadiusPx

        captureAndBlur()

        val saveCount = canvas.save()
        canvas.clipPath(clipPath)

        val bmp = blurBitmap
        if (bmp != null && !bmp.isRecycled) {
            srcRect.set(0, 0, bmp.width, bmp.height)
            dstRect.set(0, 0, width, height)
            canvas.drawBitmap(bmp, srcRect, dstRect, bitmapPaint)
        }

        tintPaint.color = glassTintColor
        canvas.drawRect(rectF, tintPaint)
        canvas.drawRect(rectF, sheenPaint)

        canvas.restoreToCount(saveCount)

        if (drawBorder) {
            val halfStroke = borderPaint.strokeWidth / 2f
            val borderRect = RectF(halfStroke, halfStroke, width - halfStroke, height - halfStroke)
            canvas.drawRoundRect(borderRect, max(0f, r - halfStroke), max(0f, r - halfStroke), borderPaint)
        } else if (drawRightHairline) {
            val hairlineX = width - 0.5f * resources.displayMetrics.density
            tintPaint.color = 0x1FFFFFFF
            canvas.drawRect(hairlineX, 0f, width.toFloat(), height.toFloat(), tintPaint)
        }
    }

    private fun captureAndBlur() {
        val target = blurTarget ?: return
        if (!target.isAttachedToWindow || target.width <= 0 || target.height <= 0) return

        val factor = downsampleFactor.coerceAtLeast(2)
        val bw = (width / factor).coerceAtLeast(8)
        val bh = (height / factor).coerceAtLeast(8)

        if (blurBitmap == null || blurBitmap?.width != bw || blurBitmap?.height != bh) {
            blurBitmap?.recycle()
            blurBitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            blurCanvas = Canvas(blurBitmap!!)
        }
        val bmp = blurBitmap ?: return
        val c = blurCanvas ?: return

        getLocationInWindow(selfLoc)
        target.getLocationInWindow(targetLoc)
        val dx = (selfLoc[0] - targetLoc[0]).toFloat()
        val dy = (selfLoc[1] - targetLoc[1]).toFloat()

        isCapturing = true
        try {
            val scaleX = bw.toFloat() / width.toFloat()
            val scaleY = bh.toFloat() / height.toFloat()
            bmp.eraseColor(0xFF141416.toInt())

            val backdropLayer = rootView?.findViewById<View>(blbl.cat3399.R.id.ambient_backdrop_layer)
            val backdropHost = (backdropLayer?.parent as? View) ?: (target.parent as? View)
            val hostBackground = backdropHost?.background
            if (backdropHost != null && hostBackground != null && backdropHost.width > 0 && backdropHost.height > 0) {
                backdropHost.getLocationInWindow(backdropLoc)
                val bdx = (selfLoc[0] - backdropLoc[0]).toFloat()
                val bdy = (selfLoc[1] - backdropLoc[1]).toFloat()
                val scBg = c.save()
                c.scale(scaleX, scaleY)
                c.translate(-bdx, -bdy)
                hostBackground.setBounds(0, 0, backdropHost.width, backdropHost.height)
                hostBackground.draw(c)
                c.restoreToCount(scBg)
            }

            if (
                backdropLayer != null &&
                backdropLayer !== target &&
                backdropLayer.isAttachedToWindow &&
                backdropLayer.width > 0 &&
                backdropLayer.height > 0
            ) {
                backdropLayer.getLocationInWindow(backdropLoc)
                val bdx = (selfLoc[0] - backdropLoc[0]).toFloat()
                val bdy = (selfLoc[1] - backdropLoc[1]).toFloat()
                val scBackdrop = c.save()
                c.scale(scaleX, scaleY)
                c.translate(-bdx, -bdy)
                backdropLayer.draw(c)
                c.restoreToCount(scBackdrop)
            }

            val sc = c.save()
            c.scale(scaleX, scaleY)
            c.translate(-dx, -dy)
            target.draw(c)
            c.restoreToCount(sc)
            FastBlur.blurInPlace(bmp, blurRadius)
        } catch (_: Throwable) {
            // Ignore transient draw states
        } finally {
            isCapturing = false
        }
    }
}

/**
 * Fast 2-pass separable box blur on small ARGB_8888 bitmaps (API 21+, zero RenderScript dependency).
 */
object FastBlur {
    fun blurInPlace(bitmap: Bitmap, radius: Int, passes: Int = 2) {
        if (radius <= 0) return
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 2 || h <= 2) return
        val pixels = IntArray(w * h)
        val temp = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val r = radius.coerceIn(1, 24)
        repeat(passes.coerceIn(1, 3)) {
            boxBlurHorizontal(pixels, temp, w, h, r)
            boxBlurVertical(temp, pixels, w, h, r)
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = r * 2 + 1
        for (y in 0 until h) {
            val rowOffset = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -r..r) {
                val p = src[rowOffset + i.coerceIn(0, w - 1)]
                rSum += (p shr 16) and 0xFF
                gSum += (p shr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (x in 0 until w) {
                dst[rowOffset + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outIdx = max(0, x - r)
                val inIdx = min(w - 1, x + r + 1)
                val pOut = src[rowOffset + outIdx]
                val pIn = src[rowOffset + inIdx]
                rSum += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
                gSum += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = r * 2 + 1
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -r..r) {
                val p = src[i.coerceIn(0, h - 1) * w + x]
                rSum += (p shr 16) and 0xFF
                gSum += (p shr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outIdx = max(0, y - r)
                val inIdx = min(h - 1, y + r + 1)
                val pOut = src[outIdx * w + x]
                val pIn = src[inIdx * w + x]
                rSum += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
                gSum += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
    }
}
