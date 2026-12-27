package io.github.dominikponniah.verso.data

import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneOffset

/**
 * Where each month lies in the one grid of all photos, oldest first, months running on. [lead] blank cells come first,
 * so that the newest photo ends the last row.
 */
class TimelineIndex(val buckets: List<String>, val counts: List<Int>, val columns: Int) {
    val total: Int = counts.sum()
    val lead: Int = (columns - total % columns) % columns
    val cells: Int = total + lead

    /** Each month's first photo, counted without the lead. */
    private val starts = IntArray(counts.size).also { starts ->
        var next = 0
        counts.forEachIndexed { month, count ->
            starts[month] = next
            next += count
        }
    }

    fun start(month: Int): Int = starts[month]

    /** The month of a photo and its place in it. */
    fun locate(photo: Int): Pair<Int, Int> {
        var low = 0
        var high = starts.size - 1
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (starts[middle] <= photo) low = middle else high = middle - 1
        }
        return low to photo - starts[low]
    }
}

fun monthOf(bucket: String): YearMonth = YearMonth.parse(bucket.take(7))

/** The wall clock where the photo was taken, from Immich's UTC time and the hours it was ahead of UTC. */
fun localTime(fileCreatedAt: String, offsetHours: Double): OffsetDateTime =
    OffsetDateTime.parse(fileCreatedAt).withOffsetSameInstant(ZoneOffset.ofTotalSeconds((offsetHours * 3600).toInt()))
