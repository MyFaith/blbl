package blbl.cat3399.feature.home

import android.content.Context
import android.content.Intent
import androidx.lifecycle.LifecycleCoroutineScope
import blbl.cat3399.R
import blbl.cat3399.core.api.BiliApi
import blbl.cat3399.core.log.AppLog
import blbl.cat3399.core.model.VideoCard
import blbl.cat3399.core.ui.AppToast
import blbl.cat3399.feature.player.PlayerActivity
import blbl.cat3399.feature.player.PlayerPlaylistItem
import blbl.cat3399.feature.player.PlayerPlaylistStore
import blbl.cat3399.feature.player.VideoCardPlaylistPage
import blbl.cat3399.feature.player.buildFreshVideoCardPlaylistContinuation
import blbl.cat3399.feature.video.VideoCardVisibilityFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object FeedScrollLauncher {
    private const val PAGE_SIZE = 24
    private const val MAX_INITIAL_FETCH_ATTEMPTS = 3

    private data class RecommendCursor(
        val page: Int = 1,
        val fetchRow: Int = 1,
    )

    private var activeJob: Job? = null

    fun launch(
        context: Context,
        scope: LifecycleCoroutineScope,
    ) {
        if (activeJob?.isActive == true) return
        val appContext = context.applicationContext
        AppToast.show(context, context.getString(R.string.feed_scroll_loading))
        activeJob =
            scope.launch {
                try {
                    val (cards, nextCursor, hasMore) = withContext(Dispatchers.IO) { loadInitialRecommendBatch() }
                    if (cards.isEmpty()) {
                        AppToast.show(appContext, appContext.getString(R.string.feed_scroll_empty))
                        return@launch
                    }

                    val playlistItems = cards.map(::toPlaylistItem)
                    val continuation =
                        buildFreshVideoCardPlaylistContinuation(
                            seedCards = cards,
                            nextCursor = nextCursor,
                            hasMore = hasMore,
                            playlistItemFactory = ::toPlaylistItem,
                        ) { cursor ->
                            val raw = BiliApi.recommend(freshIdx = cursor.page, ps = PAGE_SIZE, fetchRow = cursor.fetchRow)
                            val updated =
                                cursor.copy(
                                    page = cursor.page + 1,
                                    fetchRow = cursor.fetchRow + raw.size,
                                )
                            VideoCardPlaylistPage(
                                cards = raw,
                                nextCursor = updated,
                                hasMore = raw.isNotEmpty(),
                                canAdvance = raw.isNotEmpty() && updated != cursor,
                            )
                        }

                    val token =
                        PlayerPlaylistStore.put(
                            items = playlistItems,
                            index = 0,
                            source = "FeedScroll:recommend",
                            uiCards = cards,
                            continuation = continuation,
                        )
                    val first = playlistItems.first()
                    val intent =
                        Intent(context, PlayerActivity::class.java)
                            .putExtra(PlayerActivity.EXTRA_BVID, first.bvid)
                            .putExtra(PlayerActivity.EXTRA_CID, first.cid ?: -1L)
                            .putExtra(PlayerActivity.EXTRA_PLAYLIST_TOKEN, token)
                            .putExtra(PlayerActivity.EXTRA_PLAYLIST_INDEX, 0)
                            .putExtra(PlayerActivity.EXTRA_FEED_SCROLL_MODE, true)
                            .apply { first.aid?.takeIf { it > 0L }?.let { putExtra(PlayerActivity.EXTRA_AID, it) } }
                    context.startActivity(intent)
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    AppLog.e("FeedScroll", "launch failed", t)
                    val msg = t.message?.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.feed_scroll_load_failed)
                    AppToast.show(appContext, msg)
                } finally {
                    activeJob = null
                }
            }
    }

    private suspend fun loadInitialRecommendBatch(): Triple<List<VideoCard>, RecommendCursor, Boolean> {
        var cursor = RecommendCursor(page = 1, fetchRow = 1)
        val seen = HashSet<String>()
        val collected = ArrayList<VideoCard>()
        var hasMore = true

        repeat(MAX_INITIAL_FETCH_ATTEMPTS) {
            val raw = BiliApi.recommend(freshIdx = cursor.page, ps = PAGE_SIZE, fetchRow = cursor.fetchRow)
            cursor =
                cursor.copy(
                    page = cursor.page + 1,
                    fetchRow = cursor.fetchRow + raw.size,
                )
            if (raw.isEmpty()) {
                hasMore = false
                return Triple(collected, cursor, false)
            }
            val visible = VideoCardVisibilityFilter.filterVisibleFresh(raw, seen)
            for (card in visible) {
                if (card.bvid.isBlank() && (card.aid ?: 0L) <= 0L) continue
                seen.add(card.stableKey())
                collected.add(card)
            }
            if (collected.isNotEmpty()) {
                return Triple(collected, cursor, true)
            }
        }
        return Triple(collected, cursor, hasMore)
    }

    private fun toPlaylistItem(card: VideoCard): PlayerPlaylistItem {
        return PlayerPlaylistItem(
            bvid = card.bvid,
            cid = card.cid,
            aid = card.aid,
            title = card.title,
        )
    }
}
