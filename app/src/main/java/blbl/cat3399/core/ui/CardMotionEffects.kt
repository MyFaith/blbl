package blbl.cat3399.core.ui

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import androidx.core.view.animation.PathInterpolatorCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.R

/**
 * 全应用统一的卡片动效组件：
 * 1. 对角线涟漪弹出（按二维坐标 row + col 从左上斜扫向右下，原地轻弹不改 Y 坐标，绝不破坏顶部间距）
 * 2. 焦点封面微推镜 + 慢速玻璃掠光（基于 ViewOverlay，兼容 Android 5+，零额外 View 层级）
 */
object CardMotionEffects {
    private val rippleInterpolator = PathInterpolatorCompat.create(0.33f, 0.82f, 0.38f, 1f)
    private val coverZoomInterpolator = PathInterpolatorCompat.create(0.33f, 0.82f, 0.38f, 1f)
    private val sheenInterpolator = PathInterpolatorCompat.create(0.35f, 0.15f, 0.35f, 0.95f)

    private const val RIPPLE_START_SCALE = 0.90f
    private const val RIPPLE_DURATION_MS = 680L
    private const val RIPPLE_STEP_DELAY_MS = 85L
    private const val RIPPLE_MAX_DIAG_STEPS = 7

    private const val COVER_FOCUS_SCALE = 1.07f
    private const val COVER_ZOOM_IN_MS = 640L
    private const val COVER_ZOOM_OUT_MS = 320L
    private const val SHEEN_DURATION_MS = 2200L

    class DiagonalRippleController {
        private var attachedRecyclerView: RecyclerView? = null
        private var batchStartPosition: Int = -1
        private var animatedUpToPosition: Int = -1

        fun attach(recyclerView: RecyclerView) {
            attachedRecyclerView = recyclerView
        }

        fun detach(recyclerView: RecyclerView) {
            if (attachedRecyclerView === recyclerView) attachedRecyclerView = null
        }

        fun onSubmit() {
            batchStartPosition = 0
            animatedUpToPosition = -1
        }

        fun onAppend(startPosition: Int) {
            batchStartPosition = startPosition
        }

        fun onRemove(index: Int) {
            if (animatedUpToPosition >= index) {
                animatedUpToPosition = (animatedUpToPosition - 1).coerceAtLeast(-1)
            }
            if (batchStartPosition > index) {
                batchStartPosition--
            }
        }

        fun onViewAttached(holder: RecyclerView.ViewHolder) {
            val pos = holder.bindingAdapterPosition
            if (pos == RecyclerView.NO_POSITION) return
            val view = holder.itemView
            if (batchStartPosition < 0 || pos < batchStartPosition || pos <= animatedUpToPosition) {
                reset(view)
                return
            }
            animatedUpToPosition = pos
            if (view.isFocused) {
                reset(view)
                return
            }
            val spanCount =
                (attachedRecyclerView?.layoutManager as? GridLayoutManager)
                    ?.spanCount
                    ?.coerceAtLeast(1)
                    ?: 4
            val rel = (pos - batchStartPosition).coerceAtLeast(0)
            val row = rel / spanCount
            val col = rel % spanCount
            val diagStep = (row + col).coerceAtMost(RIPPLE_MAX_DIAG_STEPS)
            val delayMs = diagStep * RIPPLE_STEP_DELAY_MS

            view.animate().cancel()
            view.scaleX = RIPPLE_START_SCALE
            view.scaleY = RIPPLE_START_SCALE
            view.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(delayMs)
                .setDuration(RIPPLE_DURATION_MS)
                .setInterpolator(rippleInterpolator)
                .start()
        }

        fun reset(view: View) {
            view.animate().cancel()
            if (!view.isFocused) {
                if (view.scaleX != 1f) view.scaleX = 1f
                if (view.scaleY != 1f) view.scaleY = 1f
            }
        }
    }

    /**
     * 焦点封面微推镜 + 慢速玻璃掠光（聚焦时平滑推镜并掠过一道慢速玻璃高光，失焦时平滑复原）。
     */
    fun applyFocusCoverMotion(coverView: View, hasFocus: Boolean, enableZoom: Boolean = true) {
        coverView.animate().cancel()
        if (hasFocus) {
            if (enableZoom) {
                coverView.animate()
                    .scaleX(COVER_FOCUS_SCALE)
                    .scaleY(COVER_FOCUS_SCALE)
                    .setStartDelay(0L)
                    .setDuration(COVER_ZOOM_IN_MS)
                    .setInterpolator(coverZoomInterpolator)
                    .start()
            }
            startSheen(coverView)
        } else {
            stopSheen(coverView)
            if (enableZoom) {
                coverView.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setStartDelay(0L)
                    .setDuration(COVER_ZOOM_OUT_MS)
                    .setInterpolator(coverZoomInterpolator)
                    .start()
            }
        }
    }

    /**
     * 立即复原封面缩放与扫光（用于 ViewHolder 复用/离屏）。
     */
    fun resetFocusCoverMotion(coverView: View) {
        coverView.animate().cancel()
        stopSheen(coverView)
        if (coverView.scaleX != 1f) coverView.scaleX = 1f
        if (coverView.scaleY != 1f) coverView.scaleY = 1f
    }

    /**
     * 便捷绑定：给没有自定义 onFocusChangeListener 的卡片绑定封面聚焦推镜与扫光。
     */
    fun bindFocusCoverMotion(cardRoot: View, coverView: View, enableZoom: Boolean = true) {
        cardRoot.setOnFocusChangeListener { _, hasFocus ->
            applyFocusCoverMotion(coverView, hasFocus, enableZoom = enableZoom)
        }
    }

    private fun startSheen(coverView: View) {
        val state = getOrCreateSheenState(coverView)
        state.animator?.cancel()
        state.drawable.progress = -1f
        if (!state.attached) {
            coverView.overlay.add(state.drawable)
            state.attached = true
        }
        val anim =
            ValueAnimator.ofFloat(-0.6f, 1.6f).apply {
                duration = SHEEN_DURATION_MS
                interpolator = sheenInterpolator
                addUpdateListener { va ->
                    val w = coverView.width
                    val h = coverView.height
                    if (w > 0 && h > 0) {
                        state.drawable.setBounds(0, 0, w, h)
                    }
                    state.drawable.progress = va.animatedValue as Float
                    state.drawable.invalidateSelf()
                    coverView.invalidate()
                }
            }
        state.animator = anim
        anim.start()
    }

    private fun stopSheen(coverView: View) {
        val state = coverView.getTag(R.id.tag_card_sheen_state) as? SheenState ?: return
        state.animator?.cancel()
        state.animator = null
        state.drawable.progress = -1f
        if (state.attached) {
            coverView.overlay.remove(state.drawable)
            state.attached = false
        }
    }

    private fun getOrCreateSheenState(coverView: View): SheenState {
        val existing = coverView.getTag(R.id.tag_card_sheen_state) as? SheenState
        if (existing != null) return existing
        val created = SheenState(SheenOverlayDrawable())
        coverView.setTag(R.id.tag_card_sheen_state, created)
        return created
    }

    private class SheenState(
        val drawable: SheenOverlayDrawable,
        var animator: ValueAnimator? = null,
        var attached: Boolean = false,
    )

    private class SheenOverlayDrawable : Drawable() {
        var progress: Float = -1f

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val shaderMatrix = Matrix()
        private var cachedW: Int = 0
        private var cachedH: Int = 0
        private var shader: LinearGradient? = null

        override fun draw(canvas: Canvas) {
            if (progress < -0.55f || progress > 1.55f) return
            val b = bounds
            val w = b.width()
            val h = b.height()
            if (w <= 0 || h <= 0) return

            if (shader == null || cachedW != w || cachedH != h) {
                cachedW = w
                cachedH = h
                val bandW = w * 0.48f
                val slantY = h * 0.36f
                shader =
                    LinearGradient(
                        0f,
                        0f,
                        bandW,
                        slantY,
                        intArrayOf(0x00FFFFFF, 0x38FFFFFF, 0x00FFFFFF),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                paint.shader = shader
            }

            val tx = (progress * (w + w * 0.48f)) - w * 0.48f
            shaderMatrix.setTranslate(tx, 0f)
            shader?.setLocalMatrix(shaderMatrix)
            canvas.drawRect(b, paint)
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            paint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
