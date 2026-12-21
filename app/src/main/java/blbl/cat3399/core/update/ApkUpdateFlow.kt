package blbl.cat3399.core.update

import android.graphics.Color
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import blbl.cat3399.BuildConfig
import blbl.cat3399.R
import blbl.cat3399.core.log.AppLog
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.core.ui.AppToast
import blbl.cat3399.core.ui.popup.AppPopup
import blbl.cat3399.core.ui.popup.PopupAction
import blbl.cat3399.core.ui.popup.PopupActionRole
import blbl.cat3399.core.ui.popup.PopupHandle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

object ApkUpdateFlow {
    private var activeJob: Job? = null

    fun showUpdatePrompt(
        activity: ComponentActivity,
        update: ApkUpdater.RemoteUpdate,
        onSkipVersion: (() -> Unit)? = null,
        onDismiss: (() -> Unit)? = null,
        onUpdate: (ApkUpdater.RemoteUpdate) -> Unit,
    ): PopupHandle? {
        val versions = update.versions.ifEmpty { listOf(update) }
        var selectedIndex = 0
        var selectedUpdate = versions[selectedIndex]
        var titleView: TextView? = null
        var changelogView: TextView? = null

        fun renderSelectedVersion() {
            selectedUpdate = versions[selectedIndex]
            val titlePrefix = if (selectedIndex == 0) "发现新版本" else "版本"
            titleView?.text = "$titlePrefix ${selectedUpdate.versionName}"
            changelogView?.text = formatChangelogMarkdown(selectedUpdate.displayChangelog)
        }

        return AppPopup.custom(
            context = activity,
            title = "发现新版本 ${update.versionName}",
            cancelable = true,
            actions =
                listOf(
                    PopupAction(role = PopupActionRole.NEGATIVE, text = "稍后"),
                    PopupAction(role = PopupActionRole.NEUTRAL, text = "忽略 v${update.versionName.removePrefix("v").removePrefix("V")}") {
                        BiliClient.prefs.autoUpdateIgnoredVersionName = update.versionName
                        onSkipVersion?.invoke()
                    },
                    PopupAction(role = PopupActionRole.NEUTRAL, text = "上一版", dismissOnClick = false) {
                        if (selectedIndex >= versions.lastIndex) {
                            AppToast.show(activity, "已经是最早版本")
                        } else {
                            selectedIndex++
                            renderSelectedVersion()
                        }
                    },
                    PopupAction(role = PopupActionRole.NEUTRAL, text = "下一版", dismissOnClick = false) {
                        if (selectedIndex <= 0) {
                            AppToast.show(activity, "已经是最新版本")
                        } else {
                            selectedIndex--
                            renderSelectedVersion()
                        }
                    },
                    PopupAction(role = PopupActionRole.POSITIVE, text = "安装所选版本") {
                        onUpdate(selectedUpdate)
                    },
                ),
            preferredActionRole = PopupActionRole.POSITIVE,
            onModalAttached = { modalRoot ->
                titleView = modalRoot.findViewById(R.id.tv_title)
                renderSelectedVersion()
            },
            onDismiss = onDismiss,
        ) { dialogContext ->
            val scroll =
                ScrollView(dialogContext).apply {
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
                }
            val tv =
                LayoutInflater.from(dialogContext)
                    .inflate(R.layout.view_popup_message, scroll, false) as TextView
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            tv.setLineSpacing(2f, 1.05f)
            changelogView = tv
            tv.text = formatChangelogMarkdown(selectedUpdate.displayChangelog)
            scroll.addView(tv)
            scroll
        }
    }

    fun startDownloadAndInstall(
        activity: ComponentActivity,
        latestVersionHint: String? = null,
        apkUrl: String? = null,
        onResolved: ((latestVersion: String, isNewer: Boolean) -> Unit)? = null,
    ): Job? {
        if (activeJob?.isActive == true) {
            AppToast.show(activity, "正在下载更新…")
            return null
        }

        val now = System.currentTimeMillis()
        val cooldownLeftMs = ApkUpdater.cooldownLeftMs(now)
        if (cooldownLeftMs > 0) {
            AppToast.show(activity, "操作太频繁，请稍后再试（${(cooldownLeftMs / 1000).coerceAtLeast(1)}s）")
            return null
        }

        val popup =
            AppPopup.progress(
                context = activity,
                title = "下载更新",
                status = "检查更新…",
                negativeText = "取消",
                cancelable = false,
                onNegative = { activeJob?.cancel() },
            )

        val job =
            activity.lifecycleScope.launch {
                try {
                    val currentVersion = BuildConfig.VERSION_NAME
                    val latestVersion = latestVersionHint ?: ApkUpdater.fetchLatestUpdate().versionName
                    val isNewer = ApkUpdater.isRemoteNewer(latestVersion, currentVersion)
                    onResolved?.invoke(latestVersion, isNewer)
                    if (!isNewer && apkUrl == null) {
                        popup?.dismiss()
                        AppToast.show(activity, "已是最新版（当前：$currentVersion）")
                        return@launch
                    }

                    popup?.updateStatus("准备下载…（版本：$latestVersion）")
                    popup?.updateProgress(null)

                    ApkUpdater.markStarted(now)
                    val apkFile =
                        ApkUpdater.downloadApkToCache(
                            context = activity,
                            url = apkUrl ?: latestVersionHint?.let(ApkUpdater::apkUrlFor) ?: ApkUpdater.TEST_APK_URL,
                        ) { dlState ->
                            when (dlState) {
                                ApkUpdater.Progress.Connecting -> {
                                    popup?.updateProgress(null)
                                    popup?.updateStatus("连接中…")
                                }

                                is ApkUpdater.Progress.Downloading -> {
                                    val pct = dlState.percent
                                    if (pct != null) {
                                        popup?.updateProgress(pct.coerceIn(0, 100))
                                        popup?.updateStatus("下载中… ${pct.coerceIn(0, 100)}% ${dlState.hint}")
                                    } else {
                                        popup?.updateProgress(null)
                                        popup?.updateStatus("下载中… ${dlState.hint}")
                                    }
                                }
                            }
                        }

                    popup?.updateStatus("准备安装…")
                    popup?.updateProgress(null)
                    popup?.dismiss()
                    ApkUpdater.installApk(activity, apkFile)
                } catch (_: CancellationException) {
                    popup?.dismiss()
                    AppToast.show(activity, "已取消更新")
                } catch (t: Throwable) {
                    AppLog.w("Update", "update failed: ${t.message}", t)
                    popup?.dismiss()
                    AppToast.showLong(activity, "更新失败：${t.message ?: "未知错误"}")
                } finally {
                    if (activeJob === this.coroutineContext[Job]) {
                        activeJob = null
                    }
                }
            }
        activeJob = job
        return job
    }

    private fun formatChangelogMarkdown(raw: String): CharSequence {
        val sb = SpannableStringBuilder()
        val lines = raw.replace("\r\n", "\n").replace('\r', '\n').lines()
        val headingColor = Color.parseColor("#F5F5F7")
        val codeColor = Color.parseColor("#E5E5EA")

        lines.forEachIndexed { index, rawLine ->
            if (index > 0) sb.append('\n')
            val line = rawLine.trimEnd()
            val headingMatch = Regex("""^#{1,6}\s+(.+)$""").matchEntire(line.trim())
            if (headingMatch != null) {
                val start = sb.length
                appendInlineMarkdown(sb, headingMatch.groupValues[1].trim(), codeColor)
                val end = sb.length
                sb.setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(ForegroundColorSpan(headingColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(RelativeSizeSpan(1.06f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else {
                val bulletMatch = Regex("""^[-*]\s+(.+)$""").matchEntire(line.trimStart())
                if (bulletMatch != null) {
                    sb.append("• ")
                    appendInlineMarkdown(sb, bulletMatch.groupValues[1], codeColor)
                } else {
                    appendInlineMarkdown(sb, line, codeColor)
                }
            }
        }
        return sb
    }

    private fun appendInlineMarkdown(
        sb: SpannableStringBuilder,
        text: String,
        highlightColor: Int,
    ) {
        val pattern = Regex("""(\*\*(.+?)\*\*|`([^`]+)`)""")
        var cursor = 0
        for (match in pattern.findAll(text)) {
            if (match.range.first > cursor) {
                sb.append(text.substring(cursor, match.range.first))
            }
            val start = sb.length
            val boldText = match.groups[2]?.value
            val codeText = match.groups[3]?.value
            if (boldText != null) {
                sb.append(boldText)
                sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(ForegroundColorSpan(highlightColor), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else if (codeText != null) {
                sb.append(codeText)
                sb.setSpan(TypefaceSpan("monospace"), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(ForegroundColorSpan(highlightColor), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            sb.append(text.substring(cursor))
        }
    }
}
