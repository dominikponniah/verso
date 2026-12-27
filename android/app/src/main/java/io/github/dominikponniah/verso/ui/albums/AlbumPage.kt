package io.github.dominikponniah.verso.ui.albums

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.R as Lucide
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import io.github.dominikponniah.verso.R
import io.github.dominikponniah.verso.data.Library
import io.github.dominikponniah.verso.data.Timeline
import io.github.dominikponniah.verso.data.localTime
import io.github.dominikponniah.verso.ui.GlassButton
import io.github.dominikponniah.verso.ui.Label
import io.github.dominikponniah.verso.ui.LocalPalette
import io.github.dominikponniah.verso.ui.TextButton
import io.github.dominikponniah.verso.ui.Type
import io.github.dominikponniah.verso.ui.describe
import io.github.dominikponniah.verso.ui.timeline.GridAnchor
import io.github.dominikponniah.verso.ui.timeline.PhotoGrid
import uniffi.verso_bridge.GalleryAlbum
import uniffi.verso_bridge.TimelineSource
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.CompositionLocalProvider
import io.github.dominikponniah.verso.ui.LocalHaze

/** An album that is open: its photos in the album's order, newest first where it has none of its own. */
class OpenAlbum(library: Library, val album: GalleryAlbum) {
    val timeline = Timeline(library, TimelineSource.Album(album.id), oldestFirst = album.order == "asc").also { it.refresh() }
    val anchor = GridAnchor(LazyGridState())
}

/** An album, read only: its name, how many and when, the description, and the photos. */
@Composable
fun AlbumPage(library: Library, open: OpenAlbum, onBack: () -> Unit, onOpen: (Int) -> Unit) {
    val palette = LocalPalette.current
    val resources = LocalResources.current
    val album = open.album
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val haze = rememberHazeState()
    Box(Modifier.fillMaxSize().background(palette.background)) {
        Box(Modifier.fillMaxSize().hazeSource(haze)) {
            PhotoGrid(library, open.timeline, open.anchor, PaddingValues(top = top + 56.dp, bottom = bottom + 90.dp), onOpen) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                    Label(album.name, Type.largeTitle)
                    val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                    fun day(text: String?) = text?.let { runCatching { format.format(localTime(it, 0.0)) }.getOrNull() }
                    val days = listOfNotNull(day(album.startDate), day(album.endDate)).distinct().joinToString(" – ")
                    val count = pluralStringResource(R.plurals.items, album.assetCount.toInt(), album.assetCount.toInt())
                    Label(listOf(count, days).filter { it.isNotEmpty() }.joinToString(" · "), Type.footnote, palette.secondary)
                    if (album.description.isNotBlank()) Label(album.description, modifier = Modifier.padding(top = 10.dp))
                    open.timeline.failure?.let { failure ->
                        Label(resources.describe(failure), color = palette.destructive, modifier = Modifier.padding(top = 16.dp))
                        TextButton(stringResource(R.string.retry)) { open.timeline.refresh() }
                    }
                }
            }
        }
        CompositionLocalProvider(LocalHaze provides haze) {
            Box(Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = top + 4.dp)) {
                GlassButton(Lucide.drawable.lucide_ic_chevron_left, stringResource(R.string.back), onBack)
            }
        }
    }
}
