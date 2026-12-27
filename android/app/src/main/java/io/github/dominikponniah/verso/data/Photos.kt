package io.github.dominikponniah.verso.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import uniffi.verso_bridge.TimelineAsset
import uniffi.verso_bridge.TimelineSettings
import uniffi.verso_bridge.TimelineSource

/** The photos a grid and the viewer go through, by their place. */
interface Photos {
    val count: Int

    fun asset(photo: Int): TimelineAsset?

    /** The photo is in view or next to it: read what is needed to show it. */
    fun ensure(photo: Int)
}

/** A timeline of the server's, the library's or an album's: its months, and the photos of those looked at. */
class Timeline(private val library: Library, private val source: TimelineSource, oldestFirst: Boolean) : Photos {
    private val settings = TimelineSettings(
        favoritesOnly = false, oldestFirst = oldestFirst, byDateAdded = false, stacked = true, coordinates = false,
    )
    private val loading = HashSet<Int>()
    private val months = mutableStateMapOf<Int, List<TimelineAsset>>()

    var index by mutableStateOf<TimelineIndex?>(null)
        private set
    var failure by mutableStateOf<Throwable?>(null)
        private set

    fun refresh() {
        failure = null
        library.scope.launch {
            attempt {
                val found = library.api.timelineMonths(source, settings).filter { it.count > 0u }
                months.clear()
                index = TimelineIndex(found.map { it.bucket }, found.map { it.count.toInt() }, COLUMNS)
            }
        }
    }

    override val count: Int get() = index?.total ?: 0

    /** The photos of a month, once read. */
    fun month(month: Int): List<TimelineAsset>? = months[month]

    override fun asset(photo: Int): TimelineAsset? {
        val index = index ?: return null
        if (photo !in 0 until index.total) return null
        val (month, place) = index.locate(photo)
        return months[month]?.getOrNull(place)
    }

    override fun ensure(photo: Int) {
        val index = index ?: return
        if (photo in 0 until index.total) ensureMonth(index.locate(photo).first)
    }

    /** Read a month, unless it is read or on its way. */
    fun ensureMonth(month: Int) {
        val bucket = index?.buckets?.getOrNull(month) ?: return
        if (month in months || !loading.add(month)) return
        library.scope.launch {
            try {
                library.requests.withPermit { attempt { months[month] = library.api.timelineMonth(source, settings, bucket) } }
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
}
