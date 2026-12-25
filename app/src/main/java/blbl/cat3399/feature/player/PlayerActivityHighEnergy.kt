package blbl.cat3399.feature.player

import android.view.View
import androidx.lifecycle.lifecycleScope
import blbl.cat3399.core.api.BiliApi
import blbl.cat3399.core.log.AppLog
import blbl.cat3399.core.model.Danmaku
import blbl.cat3399.core.net.BiliClient
import kotlin.math.ceil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HIGH_ENERGY_DEFAULT_SEGMENT_MS = 360_000L
private const val HIGH_ENERGY_MAX_FETCH_SEGMENTS = 10

internal fun PlayerActivity.loadHighEnergyProgressAfterFirstFrame(
    bvid: String,
    cid: Long,
    playbackToken: Int,
) {
    if (!BiliClient.prefs.playerHighEnergyProgressEnabled) {
        updateHighEnergyProgressVisibility()
        return
    }
    if (bvid.isBlank() || cid <= 0L) return
    val key = "$bvid:$cid"
    if (currentHighEnergyLoadedKey == key && currentHighEnergyValues != null) {
        updateHighEnergyProgressVisibility()
        return
    }
    val durationMs = player?.duration?.takeIf { it > 0L } ?: currentViewDurationMs ?: 0L
    if (durationMs <= 0L) return

    highEnergyLoadJob?.cancel()
    highEnergyLoadJob =
        lifecycleScope.launch {
            try {
                // Immediately build a quick preview if some danmaku segments are already cached.
                val cachedSnapshot = danmakuSegmentItems.values.toList()
                if (cachedSnapshot.isNotEmpty()) {
                    val quickCurve =
                        withContext(Dispatchers.Default) {
                            buildHighEnergyCurve(
                                danmakus = cachedSnapshot.asSequence().flatMap { it.asSequence() },
                                durationMs = durationMs,
                            )
                        }
                    if (playbackToken == autoResumeToken && currentCid == cid && quickCurve != null) {
                        currentHighEnergyValues = quickCurve
                        updateHighEnergyProgressVisibility()
                    }
                }

                val totalSegs =
                    ceil(durationMs.toDouble() / HIGH_ENERGY_DEFAULT_SEGMENT_MS.toDouble())
                        .toInt()
                        .coerceAtLeast(1)
                val targetSegments =
                    if (totalSegs <= HIGH_ENERGY_MAX_FETCH_SEGMENTS) {
                        (1..totalSegs).toList()
                    } else {
                        (0 until HIGH_ENERGY_MAX_FETCH_SEGMENTS).map { i ->
                            val frac = i.toDouble() / (HIGH_ENERGY_MAX_FETCH_SEGMENTS - 1).toDouble()
                            (1 + (frac * (totalSegs - 1)).toInt()).coerceIn(1, totalSegs)
                        }.distinct()
                    }

                val existingMap = HashMap<Int, List<Danmaku>>(danmakuSegmentItems)
                val allItems =
                    withContext(Dispatchers.IO) {
                        val collected = ArrayList<List<Danmaku>>(targetSegments.size)
                        for (seg in targetSegments) {
                            val cached = existingMap[seg]
                            if (cached != null) {
                                collected.add(cached)
                                continue
                            }
                            val fetched =
                                runCatching { BiliApi.dmSeg(cid, seg) }
                                    .onFailure { t ->
                                        if (t is CancellationException) throw t
                                    }.getOrNull()
                            if (fetched != null) {
                                collected.add(fetched)
                            }
                        }
                        collected
                    }

                if (playbackToken != autoResumeToken || currentBvid != bvid || currentCid != cid) return@launch

                val effectiveDurationMs = player?.duration?.takeIf { it > 0L } ?: durationMs
                val curve =
                    withContext(Dispatchers.Default) {
                        buildHighEnergyCurve(
                            danmakus = allItems.asSequence().flatMap { it.asSequence() },
                            durationMs = effectiveDurationMs,
                        )
                    }
                if (playbackToken != autoResumeToken || currentBvid != bvid || currentCid != cid) return@launch

                currentHighEnergyValues = curve
                currentHighEnergyLoadedKey = key
                updateHighEnergyProgressVisibility()
                trace?.log("highEnergy:done", "points=${curve?.size ?: 0} segs=${targetSegments.size}")
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                AppLog.w("Player", "load highEnergy failed bvid=$bvid cid=$cid", t)
            }
        }
}

internal fun PlayerActivity.updateHighEnergyProgressVisibility() {
    val enabled = BiliClient.prefs.playerHighEnergyProgressEnabled
    val values = currentHighEnergyValues
    val curveView = binding.highEnergyCurve
    if (!enabled) {
        curveView.visibility = View.GONE
        return
    }
    if (values != null && values.size >= 2) {
        curveView.setValues(values)
        curveView.visibility = View.VISIBLE
        val max = binding.seekProgress.max
        if (max > 0) {
            curveView.setProgressFraction(binding.seekProgress.progress.toFloat() / max.toFloat())
        }
    } else {
        curveView.visibility = View.GONE
        if (currentBvid.isNotBlank() && currentCid > 0L && currentHighEnergyLoadedKey != "$currentBvid:$currentCid") {
            loadHighEnergyProgressAfterFirstFrame(
                bvid = currentBvid,
                cid = currentCid,
                playbackToken = autoResumeToken,
            )
        }
    }
}

internal fun PlayerActivity.updateHighEnergyProgressFraction(fraction: Float) {
    if (binding.highEnergyCurve.visibility == View.VISIBLE) {
        binding.highEnergyCurve.setProgressFraction(fraction)
    }
}

internal fun PlayerActivity.clearHighEnergyProgress() {
    highEnergyLoadJob?.cancel()
    highEnergyLoadJob = null
    currentHighEnergyValues = null
    currentHighEnergyLoadedKey = null
    binding.highEnergyCurve.clear()
    binding.highEnergyCurve.visibility = View.GONE
}
