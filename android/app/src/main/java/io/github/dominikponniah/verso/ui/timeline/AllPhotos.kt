package io.github.dominikponniah.verso.ui.timeline

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.dominikponniah.verso.data.COLUMNS
import io.github.dominikponniah.verso.data.Library
import io.github.dominikponniah.verso.data.TimelineIndex
import kotlinx.coroutines.flow.distinctUntilChanged

private val Gap = 2.dp

/** Every photo, oldest at the top, the months running on; the page opens at the newest. */
@Composable
fun AllPhotos(library: Library, index: TimelineIndex, anchor: GridAnchor, onOpen: (Int) -> Unit) {
    val grid = anchor.grid
    anchor.lead = index.lead
    LaunchedEffect(index, grid) {
        // Read the months in view and their neighbours.
        snapshotFlow {
            val items = grid.layoutInfo.visibleItemsInfo
            val first = ((items.firstOrNull()?.index ?: grid.firstVisibleItemIndex) - index.lead).coerceIn(0, index.total - 1)
            val last = ((items.lastOrNull()?.index ?: grid.firstVisibleItemIndex) - index.lead).coerceIn(0, index.total - 1)
            library.timeline.generation to (index.locate(first).first - 1..index.locate(last).first + 1)
        }.distinctUntilChanged().collect { (_, months) -> months.forEach(library.timeline::ensureMonth) }
    }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val rowHeight = with(LocalDensity.current) {
            val gap = Gap.roundToPx()
            ((constraints.maxWidth - gap * (COLUMNS - 1)) / COLUMNS + gap).toFloat()
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(COLUMNS),
            state = grid,
            modifier = anchor.position.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottom + 78.dp),
            horizontalArrangement = Arrangement.spacedBy(Gap),
            verticalArrangement = Arrangement.spacedBy(Gap),
        ) {
            items(index.cells, key = { it }, contentType = { it < index.lead }) { cell ->
                val photo = cell - index.lead
                if (photo < 0) {
                    Box(Modifier.aspectRatio(1f))
                } else {
                    Tile(library, library.timeline.asset(photo), Modifier.aspectRatio(1f).clickable { onOpen(photo) })
                }
            }
        }
        DateScroller(index, grid, rowHeight, constraints.maxHeight.toFloat(), Modifier.fillMaxSize().padding(top = top + 90.dp, bottom = bottom + 90.dp))
    }
}
