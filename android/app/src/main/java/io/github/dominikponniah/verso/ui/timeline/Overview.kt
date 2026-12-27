package io.github.dominikponniah.verso.ui.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.dominikponniah.verso.data.Library
import io.github.dominikponniah.verso.data.TimelineIndex
import io.github.dominikponniah.verso.data.monthOf
import io.github.dominikponniah.verso.ui.Label
import io.github.dominikponniah.verso.ui.Type
import uniffi.verso_bridge.OverviewMonth
import uniffi.verso_bridge.OverviewPhoto
import uniffi.verso_bridge.overviewPicks
import uniffi.verso_bridge.overviewYears
import java.time.format.DateTimeFormatter

private val Card = RoundedCornerShape(16.dp)

/** A card for each year, showing a photo of its fullest month; the newest at the bottom, where the page opens. */
@Composable
fun Years(library: Library, index: TimelineIndex, onYear: (String) -> Unit) {
    val years = remember(index) {
        overviewYears(index.buckets.mapIndexed { month, bucket -> OverviewMonth(bucket, index.counts[month].toUInt()) })
    }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (years.size - 1).coerceAtLeast(0))
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    LazyColumn(
        Modifier.fillMaxSize(), state,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top + 96.dp, bottom = 190.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(years, key = { it.id }) { year ->
            val month = index.buckets.indexOfFirst { monthOf(it) == monthOf(year.keyMonth) }
            LaunchedEffect(month, library.timeline.generation) { library.timeline.ensureMonth(month) }
            val photos = library.timeline.month(month)
            Box(Modifier.fillMaxWidth().aspectRatio(1.5f).clip(Card).clickable { onYear(year.id) }) {
                Cover(library, photos?.getOrNull(photos.size / 2))
                Label(year.id, Type.title, Color.White, Modifier.padding(14.dp))
            }
        }
    }
}

@Composable
private fun Cover(library: Library, asset: uniffi.verso_bridge.TimelineAsset?) {
    Picture(library, asset, Modifier.fillMaxSize())
    Box(Modifier.fillMaxWidth().aspectRatio(3f).background(Brush.verticalGradient(listOf(Color(0x80000000), Color.Transparent))))
}

/** Each month by one large photo and up to three more from other days. */
@Composable
fun Months(library: Library, index: TimelineIndex, start: String?, onPhoto: (Int) -> Unit) {
    val first = remember(index, start) {
        start?.let { year -> index.buckets.indexOfFirst { it.startsWith(year) }.takeIf { it >= 0 } } ?: (index.buckets.size - 1)
    }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = first.coerceAtLeast(0))
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val format = remember { DateTimeFormatter.ofPattern("LLLL yyyy") }
    LazyColumn(
        Modifier.fillMaxSize(), state,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top + 96.dp, bottom = 190.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        itemsIndexed(index.buckets, key = { _, bucket -> bucket }) { month, bucket ->
            LaunchedEffect(month, library.timeline.generation) { library.timeline.ensureMonth(month) }
            val photos = library.timeline.month(month)
            val picks = remember(photos) {
                val places = photos.orEmpty().mapIndexed { place, asset -> asset.id to place }.toMap()
                val candidates = photos.orEmpty().map { asset ->
                    val taken = runCatching {
                        io.github.dominikponniah.verso.data.localTime(asset.fileCreatedAt, asset.localOffsetHours)
                            .toLocalDateTime().toInstant(java.time.ZoneOffset.UTC)
                    }.getOrNull()
                    OverviewPhoto(asset.id, taken, !asset.isImage)
                }
                overviewPicks(candidates, 4u).mapNotNull { places[it.id] }
            }
            fun open(place: Int) = onPhoto(index.start(month) + place)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Label(format.format(monthOf(bucket)), Type.title, modifier = Modifier.padding(bottom = 6.dp))
                val large = picks.getOrNull(picks.size / 2)
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1.4f).clip(Card)
                        .clickable(enabled = large != null) { large?.let(::open) },
                ) {
                    Picture(library, large?.let { photos?.getOrNull(it) }, Modifier.fillMaxSize())
                }
                val rest = picks.filter { it != large }
                if (rest.isNotEmpty()) {
                    Row(Modifier.clip(Card), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Top) {
                        for (place in rest) {
                            Picture(library, photos?.getOrNull(place), Modifier.weight(1f).aspectRatio(1f).clickable { open(place) })
                        }
                    }
                }
            }
        }
    }
}
