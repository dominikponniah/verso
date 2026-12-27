package io.github.dominikponniah.verso.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okio.Path.Companion.toOkioPath
import uniffi.verso_bridge.ApiConnection
import uniffi.verso_bridge.TimelineAsset
import uniffi.verso_bridge.TimelineSettings
import uniffi.verso_bridge.TimelineSource

const val COLUMNS = 3

/** One signed-in account's library: its months, the photos of those looked at, and their pictures. */
class Library(context: Context, val account: Account) {
    val api = ApiConnection(account.server, account.credential, null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val requests = Semaphore(3)
    private val loading = HashSet<Int>()

    var index by mutableStateOf<TimelineIndex?>(null)
        private set
    var failure by mutableStateOf<Throwable?>(null)
        private set
    private val months = mutableStateMapOf<Int, List<TimelineAsset>>()

    private val thumbnailDirectory = context.cacheDir.resolve("thumbnails")
    val images: ImageLoader = ImageLoader.Builder(context)
        .components {
            add(ThumbnailKeyer())
            add(ThumbnailFetcher.Factory(api))
        }
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
        .diskCache { DiskCache.Builder().directory(thumbnailDirectory.toOkioPath()).maxSizeBytes(512L * 1024 * 1024).build() }
        .build()

    private val settings = TimelineSettings(
        favoritesOnly = false, oldestFirst = true, byDateAdded = false, stacked = true, coordinates = false,
    )

    init {
        refresh()
    }

    fun refresh() {
        failure = null
        scope.launch {
            attempt {
                val found = api.timelineMonths(TimelineSource.LibraryStacked, settings).filter { it.count > 0u }
                months.clear()
                index = TimelineIndex(found.map { it.bucket }, found.map { it.count.toInt() }, COLUMNS)
            }
        }
    }

    /** The photos of a month, once read. */
    fun month(month: Int): List<TimelineAsset>? = months[month]

    fun asset(photo: Int): TimelineAsset? {
        val (month, place) = index?.locate(photo) ?: return null
        return months[month]?.getOrNull(place)
    }

    /** Read a month, unless it is read or on its way. */
    fun ensure(month: Int) {
        val bucket = index?.buckets?.getOrNull(month) ?: return
        if (month in months || !loading.add(month)) return
        scope.launch {
            try {
                requests.withPermit { attempt { months[month] = api.timelineMonth(TimelineSource.LibraryStacked, settings, bucket) } }
            } finally {
                loading.remove(month)
            }
        }
    }

    private suspend fun attempt(work: suspend () -> Unit) {
        try {
            work()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            failure = error
        }
    }

    /** Signing out takes the pictures with it. */
    fun forget() {
        images.memoryCache?.clear()
        images.diskCache?.clear()
        close()
    }

    fun close() {
        scope.cancel()
        images.shutdown()
    }
}
