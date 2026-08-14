package dev.xrob0t.base.core.data.link

import dev.xrob0t.base.core.model.LinkPreview
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Previews, remembered for as long as the app runs and no longer.
 *
 * The database holds what the user typed; this holds what the web said about
 * it. Keeping them apart is what stops a stale copy of somebody else's page
 * title outliving the page, and it means a preview can never be the reason a
 * backup, a migration or a restore has to change.
 *
 * Keyed by URL rather than by link id, so the same video linked from two
 * exercises is fetched once. Downloaded thumbnails go to the app's cache
 * directory — evictable by the system, absent from backups, and enough to keep
 * a second look at the same list free.
 */
@Singleton
class LinkPreviewCache @Inject constructor(private val fetcher: LinkPreviewFetcher) {
    private val entries = mutableMapOf<String, Entry>()
    private val mutex = Mutex()

    /**
     * The preview for [url], fetching it the first time and remembering the
     * answer — including the answer "there isn't one", so a dead link is not
     * retried every time a note is opened.
     *
     * The lock guards the map and nothing else. Holding it across the fetch
     * would have been simpler to write and wrong to use: one unreachable host
     * would stall every other preview behind it for the whole timeout. Two
     * callers racing the same new URL is the cost, and it is one duplicate
     * request that neither of them notices.
     */
    suspend fun preview(url: String): LinkPreview? {
        mutex.withLock { entries[url] }?.let { return it.preview }

        val entry = Entry(fetcher.fetch(url, url.hashCode().toLong()))
        mutex.withLock { entries.getOrPut(url) { entry } }
        return entry.preview
    }

    /** Where a downloaded thumbnail actually is, for the one composable that draws it. */
    fun imageFile(name: String): File = fetcher.imageFile(name)

    /** A miss is cached too — hence a wrapper rather than a nullable value. */
    private class Entry(val preview: LinkPreview?)
}
