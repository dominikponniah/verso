package io.github.dominikponniah.verso.ui.timeline

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.dominikponniah.verso.data.COLUMNS
import io.github.dominikponniah.verso.data.Library
import io.github.dominikponniah.verso.data.Photos

/** A page's grid under a header that scrolls with it: an album's photos, or what a search found. */
@Composable
fun PhotoGrid(
    library: Library,
    photos: Photos,
    anchor: GridAnchor,
    contentPadding: PaddingValues,
    onOpen: (Int) -> Unit,
    header: @Composable () -> Unit,
) {
    anchor.lead = 1
    LazyVerticalGrid(
        columns = GridCells.Fixed(COLUMNS),
        state = anchor.grid,
        modifier = anchor.position.fillMaxSize(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { header() }
        items(photos.count, key = { it }) { photo ->
            LaunchedEffect(photos, photo) { photos.ensure(photo) }
            Tile(library, photos.asset(photo), Modifier.aspectRatio(1f).clickable { onOpen(photo) })
        }
    }
}
