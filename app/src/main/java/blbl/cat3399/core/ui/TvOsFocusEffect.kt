package blbl.cat3399.core.ui

import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator

/**
 * Apple tvOS-inspired tactile focus motion:
 * - Subtle 3D perspective micro-tilt on focus gain that smoothly settles to flat.
 * - Diagonal specular sheen light-sweep across the poster cover.
 */
object TvOsFocusEffect {
    private val decelerate = DecelerateInterpolator(2.0f)
    private val modalSpring = OvershootInterpolator(1.1f)

    fun onWholeCardFocusChanged(
        cardContainer: com.google.android.material.card.MaterialCardView,
        sheenView: View?,
        titleView: android.widget.TextView?,
        subtitleViews: List<android.widget.TextView?>,
        hasFocus: Boolean,
        unfocusedBg: Int = 0x00FFFFFF,
    ) {
        val density = cardContainer.resources.displayMetrics.density
        val startBg = cardContainer.cardBackgroundColor.defaultColor
        val endBg = if (hasFocus) 0xF7FFFFFF.toInt() else unfocusedBg

        (cardContainer.getTag(blbl.cat3399.R.id.tag_tvos_bg_anim) as? android.animation.ValueAnimator)?.cancel()
        val bgAnim =
            android.animation.ValueAnimator.ofObject(android.animation.ArgbEvaluator(), startBg, endBg).apply {
                duration = if (hasFocus) 220L else 180L
                interpolator = decelerate
                addUpdateListener { anim ->
                    cardContainer.setCardBackgroundColor(anim.animatedValue as Int)
                }
            }
        cardContainer.setTag(blbl.cat3399.R.id.tag_tvos_bg_anim, bgAnim)
        bgAnim.start()

        val targetTitleColor = if (hasFocus) 0xFF10131A.toInt() else 0xFFF5F5F7.toInt()
        val targetSubColor = if (hasFocus) 0xFF48484A.toInt() else 0xFFA1A1A6.toInt()
        titleView?.setTextColor(targetTitleColor)
        for (sv in subtitleViews) {
            sv?.setTextColor(targetSubColor)
        }

        if (hasFocus) {
            cardContainer.cameraDistance = 8000f * density
            cardContainer.animate().cancel()
            cardContainer.rotationX = -1.2f
            cardContainer.rotationY = 1.2f
            cardContainer.animate()
                .scaleX(1.06f)
                .scaleY(1.06f)
                .translationZ(18f * density)
                .rotationX(0f)
                .rotationY(0f)
                .setDuration(240L)
                .setInterpolator(modalSpring)
                .start()

            if (sheenView != null) {
                playSheenSweep(sheenView, cardContainer.width)
            }
        } else {
            cardContainer.animate().cancel()
            cardContainer.translationZ = 0f
            cardContainer.animate()
                .scaleX(1f)
                .scaleY(1f)
                .rotationX(0f)
                .rotationY(0f)
                .setDuration(180L)
                .setInterpolator(decelerate)
                .start()

            if (sheenView != null) {
                sheenView.animate().cancel()
                sheenView.alpha = 0f
                sheenView.visibility = View.GONE
            }
        }
    }

    fun resetWholeCard(
        cardContainer: com.google.android.material.card.MaterialCardView,
        sheenView: View?,
        titleView: android.widget.TextView?,
        subtitleViews: List<android.widget.TextView?>,
        focused: Boolean,
        unfocusedBg: Int = 0x00FFFFFF,
    ) {
        val density = cardContainer.resources.displayMetrics.density
        (cardContainer.getTag(blbl.cat3399.R.id.tag_tvos_bg_anim) as? android.animation.ValueAnimator)?.cancel()
        cardContainer.setTag(blbl.cat3399.R.id.tag_tvos_bg_anim, null)
        cardContainer.animate().cancel()
        cardContainer.rotationX = 0f
        cardContainer.rotationY = 0f
        cardContainer.scaleX = if (focused) 1.06f else 1f
        cardContainer.scaleY = if (focused) 1.06f else 1f
        cardContainer.translationZ = if (focused) 18f * density else 0f
        cardContainer.setCardBackgroundColor(if (focused) 0xF7FFFFFF.toInt() else unfocusedBg)

        val targetTitleColor = if (focused) 0xFF10131A.toInt() else 0xFFF5F5F7.toInt()
        val targetSubColor = if (focused) 0xFF48484A.toInt() else 0xFFA1A1A6.toInt()
        titleView?.setTextColor(targetTitleColor)
        for (sv in subtitleViews) {
            sv?.setTextColor(targetSubColor)
        }

        if (sheenView != null) {
            sheenView.animate().cancel()
            sheenView.alpha = 0f
            sheenView.translationX = 0f
            sheenView.visibility = View.GONE
        }
    }

    fun onPosterCardFocusChanged(
        posterCard: com.google.android.material.card.MaterialCardView,
        sheenView: View?,
        titleView: View?,
        subtitleView: View?,
        hasFocus: Boolean,
    ) {
        val density = posterCard.resources.displayMetrics.density
        if (hasFocus) {
            posterCard.cameraDistance = 8000f * density
            posterCard.strokeColor = 0xCCFFFFFF.toInt()
            posterCard.strokeWidth = (1.5f * density).toInt().coerceAtLeast(1)
            posterCard.animate().cancel()
            posterCard.rotationX = -1.8f
            posterCard.rotationY = 1.8f
            posterCard.animate()
                .scaleX(1.07f)
                .scaleY(1.07f)
                .translationZ(16f * density)
                .rotationX(0f)
                .rotationY(0f)
                .setDuration(240L)
                .setInterpolator(modalSpring)
                .start()

            titleView?.animate()?.cancel()
            titleView?.animate()
                ?.translationY(5f * density)
                ?.alpha(1f)
                ?.setDuration(220L)
                ?.setInterpolator(decelerate)
                ?.start()
            subtitleView?.animate()?.cancel()
            subtitleView?.animate()
                ?.translationY(5f * density)
                ?.alpha(0.95f)
                ?.setDuration(220L)
                ?.setInterpolator(decelerate)
                ?.start()

            if (sheenView != null) {
                playSheenSweep(sheenView, posterCard.width)
            }
        } else {
            posterCard.strokeWidth = 0
            posterCard.animate().cancel()
            posterCard.animate()
                .scaleX(1f)
                .scaleY(1f)
                .translationZ(0f)
                .rotationX(0f)
                .rotationY(0f)
                .setDuration(180L)
                .setInterpolator(decelerate)
                .start()

            titleView?.animate()?.cancel()
            titleView?.animate()
                ?.translationY(0f)
                ?.alpha(0.84f)
                ?.setDuration(180L)
                ?.setInterpolator(decelerate)
                ?.start()
            subtitleView?.animate()?.cancel()
            subtitleView?.animate()
                ?.translationY(0f)
                ?.alpha(0.72f)
                ?.setDuration(180L)
                ?.setInterpolator(decelerate)
                ?.start()

            if (sheenView != null) {
                sheenView.animate().cancel()
                sheenView.alpha = 0f
                sheenView.visibility = View.GONE
            }
        }
    }

    fun resetPosterCard(
        posterCard: com.google.android.material.card.MaterialCardView,
        sheenView: View?,
        titleView: View?,
        subtitleView: View?,
        focused: Boolean,
    ) {
        val density = posterCard.resources.displayMetrics.density
        posterCard.animate().cancel()
        posterCard.rotationX = 0f
        posterCard.rotationY = 0f
        posterCard.scaleX = if (focused) 1.07f else 1f
        posterCard.scaleY = if (focused) 1.07f else 1f
        posterCard.translationZ = if (focused) 16f * density else 0f
        posterCard.strokeColor = 0xCCFFFFFF.toInt()
        posterCard.strokeWidth = if (focused) (1.5f * density).toInt().coerceAtLeast(1) else 0

        titleView?.animate()?.cancel()
        titleView?.translationY = if (focused) 5f * density else 0f
        titleView?.alpha = if (focused) 1f else 0.84f
        subtitleView?.animate()?.cancel()
        subtitleView?.translationY = if (focused) 5f * density else 0f
        subtitleView?.alpha = if (focused) 0.95f else 0.72f

        if (sheenView != null) {
            sheenView.animate().cancel()
            sheenView.alpha = 0f
            sheenView.translationX = 0f
            sheenView.visibility = View.GONE
        }
    }

    fun onCardFocusChanged(
        cardView: View,
        sheenView: View?,
        hasFocus: Boolean,
    ) {
        if (hasFocus) {
            cardView.cameraDistance = 8000f * cardView.resources.displayMetrics.density
            cardView.animate().cancel()
            cardView.rotationX = -1.6f
            cardView.rotationY = 1.6f
            cardView.animate()
                .rotationX(0f)
                .rotationY(0f)
                .setDuration(260L)
                .setInterpolator(decelerate)
                .start()

            if (sheenView != null) {
                playSheenSweep(sheenView, cardView.width)
            }
        } else {
            cardView.animate().cancel()
            cardView.animate()
                .rotationX(0f)
                .rotationY(0f)
                .setDuration(150L)
                .setInterpolator(decelerate)
                .start()
            if (sheenView != null) {
                sheenView.animate().cancel()
                sheenView.alpha = 0f
                sheenView.visibility = View.GONE
            }
        }
    }

    fun reset(
        cardView: View,
        sheenView: View?,
    ) {
        cardView.animate().cancel()
        cardView.rotationX = 0f
        cardView.rotationY = 0f
        if (sheenView != null) {
            sheenView.animate().cancel()
            sheenView.alpha = 0f
            sheenView.translationX = 0f
            sheenView.visibility = View.GONE
        }
    }

    fun playModalEntrance(
        scrimView: View,
        cardView: View,
    ) {
        scrimView.animate().cancel()
        cardView.animate().cancel()
        scrimView.alpha = 0f
        cardView.alpha = 0f
        cardView.scaleX = 0.93f
        cardView.scaleY = 0.93f

        scrimView.animate()
            .alpha(1f)
            .setDuration(180L)
            .setInterpolator(decelerate)
            .start()
        cardView.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(240L)
            .setInterpolator(modalSpring)
            .start()
    }

    private fun playSheenSweep(
        sheenView: View,
        containerWidth: Int,
    ) {
        val width = containerWidth.takeIf { it > 0 } ?: sheenView.width
        if (width <= 0) return
        val startX = -width * 0.9f
        val endX = width * 0.95f
        sheenView.animate().cancel()
        sheenView.visibility = View.VISIBLE
        sheenView.translationX = startX
        sheenView.alpha = 0.55f
        sheenView.animate()
            .translationX(endX)
            .alpha(0f)
            .setDuration(460L)
            .setInterpolator(decelerate)
            .withEndAction {
                sheenView.visibility = View.GONE
                sheenView.translationX = 0f
            }
            .start()
    }
}
