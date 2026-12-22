package blbl.cat3399.core.ui

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.os.BadParcelableException
import android.os.Bundle
import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import blbl.cat3399.R
import blbl.cat3399.core.log.AppLog
import blbl.cat3399.core.theme.ThemePresets

open class BaseActivity : AppCompatActivity() {
    private var createdUiScaleFactor: Float? = null
    private var pendingUiScaleRecreate: Boolean = false
    private var ps4BackgroundView: Ps4FlowBackgroundView? = null
    protected var restoredState: Bundle? = null
        private set

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(UiDensity.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (shouldApplyThemePreset()) {
            ThemePresets.applyTo(this)
        }
        restoredState = sanitizeSavedInstanceState(savedInstanceState)
        super.onCreate(restoredState)
        createdUiScaleFactor = UiScale.factor(this)
        if (shouldApplyThemePreset() && ThemePresets.resolve(this).baseThemeRes == R.style.Theme_Blbl_Base_Dark) {
            attachPs4FlowBackground()
        }
    }

    override fun onResume() {
        super.onResume()
        ps4BackgroundView?.start()
        maybeApplyTranslucentSidebarForDarkTheme()
        maybeRecreateOnUiScaleChanged()
    }

    override fun onPause() {
        ps4BackgroundView?.stop()
        super.onPause()
    }

    override fun onDestroy() {
        ps4BackgroundView?.release()
        ps4BackgroundView = null
        super.onDestroy()
    }

    private fun attachPs4FlowBackground() {
        val decor = window?.decorView as? ViewGroup ?: return
        if (ps4BackgroundView != null) return
        val bgView = Ps4FlowBackgroundView(this)
        bgView.layoutParams =
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        decor.addView(bgView, 0)
        window?.setBackgroundDrawable(ColorDrawable(Color.rgb(14, 14, 16)))
        ps4BackgroundView = bgView
    }

    private fun maybeApplyTranslucentSidebarForDarkTheme() {
        if (ps4BackgroundView == null) return
        val sidebar = findViewById<View>(R.id.sidebar) ?: return
        if (sidebar.tag == "ps4_translucent_applied") return
        val divider = ColorDrawable(Color.argb(20, 255, 255, 255))
        val clear = ColorDrawable(Color.TRANSPARENT)
        val dividerWidthPx = (resources.displayMetrics.density * 1f).toInt().coerceAtLeast(1)
        val layer = LayerDrawable(arrayOf(clear, divider))
        layer.setLayerInset(1, sidebar.width.takeIf { it > 0 }?.minus(dividerWidthPx) ?: 0, 0, 0, 0)
        // Use a simple right-edge hairline so the sidebar shares the exact same animated backdrop.
        sidebar.background = ColorDrawable(Color.TRANSPARENT)
        sidebar.post {
            val w = sidebar.width
            if (w > dividerWidthPx) {
                layer.setLayerInset(1, w - dividerWidthPx, 0, 0, 0)
                sidebar.background = layer
            }
        }
        sidebar.tag = "ps4_translucent_applied"
    }

    fun reapplyWindowDisplayPolicy() {
        WindowDisplayPolicy.reapply(this)
    }

    protected open fun shouldRecreateOnUiScaleChange(): Boolean = true

    protected open fun shouldApplyThemePreset(): Boolean = true

    private fun sanitizeSavedInstanceState(savedInstanceState: Bundle?): Bundle? {
        val state = savedInstanceState ?: return null
        state.classLoader = javaClass.classLoader
        return try {
            // Force unparcel up front so a bad saved state degrades to cold start instead of
            // crashing inside Activity/Fragment restoration.
            state.keySet()
            state
        } catch (t: Throwable) {
            if (!isBadSavedStateThrowable(t)) throw t
            AppLog.w("SavedState", "drop corrupted savedInstanceState for ${javaClass.simpleName}", t)
            null
        }
    }

    private fun isBadSavedStateThrowable(t: Throwable): Boolean {
        var current: Throwable? = t
        while (current != null) {
            when (current) {
                is BadParcelableException,
                is ClassNotFoundException,
                -> return true
            }
            if (current.message?.contains("ClassNotFoundException when unmarshalling") == true) {
                return true
            }
            current = current.cause
        }
        return false
    }

    private fun maybeRecreateOnUiScaleChanged() {
        if (!shouldRecreateOnUiScaleChange()) return
        if (isFinishing || isDestroyed) return

        val created = createdUiScaleFactor ?: UiScale.factor(this).also { createdUiScaleFactor = it }
        val now = UiScale.factor(this)
        if (created == now) return

        if (pendingUiScaleRecreate) return
        pendingUiScaleRecreate = true
        createdUiScaleFactor = now

        // Post to avoid triggering recreate while subclasses are still running their own onResume logic.
        window?.decorView?.post {
            pendingUiScaleRecreate = false
            if (!shouldRecreateOnUiScaleChange()) return@post
            if (isFinishing || isDestroyed) return@post
            recreate()
        }
    }

    protected fun applyCloseTransitionNoAnim() {
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
