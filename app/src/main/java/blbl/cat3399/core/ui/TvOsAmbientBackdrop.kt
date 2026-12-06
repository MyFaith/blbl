package blbl.cat3399.core.ui

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.TransitionDrawable
import android.widget.ImageView
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

/**
 * Global ambient blurred-cover backdrop controller (Apple tvOS cinema lighting).
 * Whenever a video card receives focus, its already-loaded cover bitmap is downsampled,
 * heavily blurred, and smoothly cross-faded onto MainActivity's full-screen ambient backdrop.
 */
object TvOsAmbientBackdrop {
    private var hostRef: WeakReference<ImageView>? = null
    private var lastSourceId: Int = 0

    fun registerHost(imageView: ImageView) {
        hostRef = WeakReference(imageView)
    }

    fun unregisterHost(imageView: ImageView) {
        if (hostRef?.get() === imageView) {
            hostRef = null
        }
    }

    fun updateFromCoverView(coverView: ImageView?) {
        val host = hostRef?.get() ?: return
        if (!host.isAttachedToWindow) return
        val srcBitmap = (coverView?.drawable as? BitmapDrawable)?.bitmap ?: return
        if (srcBitmap.isRecycled || srcBitmap.width <= 0 || srcBitmap.height <= 0) return

        val sourceId = System.identityHashCode(srcBitmap)
        if (sourceId == lastSourceId) return
        lastSourceId = sourceId

        val blurred = createAmbientBitmap(srcBitmap) ?: return
        val nextDrawable = BitmapDrawable(host.resources, blurred)
        val prevDrawable = host.drawable ?: ColorDrawable(0xFF0A0D14.toInt())
        val transition = TransitionDrawable(arrayOf(prevDrawable, nextDrawable)).apply {
            isCrossFadeEnabled = true
        }
        host.setImageDrawable(transition)
        transition.startTransition(450)
    }

    fun loadUrlInto(
        imageView: ImageView,
        url: String?,
        scope: kotlinx.coroutines.CoroutineScope,
    ) {
        val raw = url?.trim()?.takeIf { it.isNotBlank() } ?: return
        val loadUrl = blbl.cat3399.core.image.ImageUrl.cover(raw) ?: raw
        if (imageView.getTag(blbl.cat3399.R.id.tag_image_loader_url) == loadUrl) return
        imageView.setTag(blbl.cat3399.R.id.tag_image_loader_url, loadUrl)
        scope.launch {
            val blurred =
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        val bytes = blbl.cat3399.core.net.BiliClient.getBytes(loadUrl)
                        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                        val decoded = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@runCatching null
                        val result = createAmbientBitmap(decoded)
                        decoded.recycle()
                        result
                    }.getOrNull()
                } ?: return@launch
            if (!imageView.isAttachedToWindow) return@launch
            if (imageView.getTag(blbl.cat3399.R.id.tag_image_loader_url) != loadUrl) return@launch
            val nextDrawable = BitmapDrawable(imageView.resources, blurred)
            val prevDrawable = imageView.drawable ?: ColorDrawable(0xFF0A0D14.toInt())
            val transition = TransitionDrawable(arrayOf(prevDrawable, nextDrawable)).apply {
                isCrossFadeEnabled = true
            }
            imageView.setImageDrawable(transition)
            transition.startTransition(450)
        }
    }

    private fun createAmbientBitmap(src: Bitmap): Bitmap? {
        return runCatching {
            val scaled = Bitmap.createScaledBitmap(src, 48, 27, true)
            val argb = Bitmap.createBitmap(48, 27, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(argb)
            val cm = android.graphics.ColorMatrix().apply { setSaturation(1.35f) }
            val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = android.graphics.ColorMatrixColorFilter(cm)
            }
            canvas.drawBitmap(scaled, 0f, 0f, paint)
            scaled.recycle()
            FastBlur.blurInPlace(argb, radius = 7, passes = 3)
            argb
        }.getOrNull()
    }
}
