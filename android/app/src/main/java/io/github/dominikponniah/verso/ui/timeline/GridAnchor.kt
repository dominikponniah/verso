package io.github.dominikponniah.verso.ui.timeline

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import io.github.dominikponniah.verso.data.COLUMNS

/** A grid the viewer grows out of: where each photo's tile is, the grid scrolled to it if need be. */
class GridAnchor(val grid: LazyGridState) {
    private var origin by mutableStateOf(Offset.Zero)

    /** The grid's cell of its first photo: what comes before it, blanks or a header. */
    var lead = 0

    val position: Modifier = Modifier.onGloballyPositioned { origin = it.positionInRoot() }

    suspend fun tile(photo: Int): Rect? {
        val cell = photo + lead
        fun find() = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.index == cell }
        if (find() == null) {
            grid.scrollToItem((cell - COLUMNS * 2).coerceAtLeast(0))
            withFrameNanos { }
        }
        val item = find() ?: return null
        val top = item.offset.y - grid.layoutInfo.viewportStartOffset
        return Rect(origin + Offset(item.offset.x.toFloat(), top.toFloat()), Size(item.size.width.toFloat(), item.size.height.toFloat()))
    }
}
