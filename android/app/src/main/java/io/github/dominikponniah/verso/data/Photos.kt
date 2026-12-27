package io.github.dominikponniah.verso.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
    /** By bucket, so that a month keeps its photos when others come before it. */
    private val months = mutableStateMapOf<String, List<TimelineAsset>>()
    private val loading = HashSet<String>()

    /** The months read since the list of months was last asked for; the others are shown until read again. */
    private val current = HashSet<String>()

    /** Counts the refreshes, for those in view to ask for their months again. */
    var generation by mutableIntStateOf(0)
        private set

    var index by mutableStateOf<TimelineIndex?>(null)
        private set
    var failure by mutableStateOf<Throwable?>(null)
        private set

    fun refresh() {
        failure = null
        library.scope.launch {
            attempt {
                val found = library.api.timelineMonths(source, settings).filter { it.count > 0u }
                val buckets = found.map { it.bucket }
                val counts = found.map { it.count.toInt() }
                // The same months leave the index as it is, and with it the grid where it was.
                if (index?.buckets != buckets || index?.counts != counts) {
                    months.keys.retainAll(buckets.toSet())
                    index = TimelineIndex(buckets, counts, COLUMNS)
                }
                current.clear()
                generation++
            }
        }
    }

    override val count: Int get() = index?.total ?: 0

    /** The photos of a month, once read. */
    fun month(month: Int): List<TimelineAsset>? = index?.buckets?.getOrNull(month)?.let { months[it] }

    override fun asset(photo: Int): TimelineAsset? {
        val index = index ?: return null
        if (photo !in 0 until index.total) return null
        val (month, place) = index.locate(photo)
        return month(month)?.getOrNull(place)
    }

    override fun ensure(photo: Int) {
        val index = index ?: return
        if (photo in 0 until index.total) ensureMonth(index.locate(photo).first)
    }

    /** Read a month, unless it is read or on its way. */
    fun ensureMonth(month: Int) {
        val bucket = index?.buckets?.getOrNull(month) ?: return
        if (bucket in current || !loading.add(bucket)) return
        val asked = generation
        library.scope.launch {
            try {
                library.requests.withPermit {
                    attempt {
                        months[bucket] = library.api.timelineMonth(source, settings, bucket)
                        if (asked == generation) current.add(bucket)
                    }
                }
            } finally {
                loading.remove(bucket)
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
