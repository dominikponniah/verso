package io.github.dominikponniah.verso.ui.timeline

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.dominikponniah.verso.data.TimelineIndex
import io.github.dominikponniah.verso.data.monthOf
import io.github.dominikponniah.verso.ui.Label
import io.github.dominikponniah.verso.ui.Type
import io.github.dominikponniah.verso.ui.glass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uniffi.verso_bridge.RailMonth
import uniffi.verso_bridge.RailShape
import uniffi.verso_bridge.dateRail
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * The glass pill at the grid's edge that names the month it points at and scrubs the library. Where it sits, the years
 * and the place a point stands for come from the shared core (`dateRail`), as on the iPhone.
 */
@Composable
fun DateScroller(
    index: TimelineIndex,
    grid: LazyGridState,
    rowHeight: Float,
    viewport: Float,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val height = maxHeight
        val rail = remember(index, rowHeight, viewport) {
            // The blank cells before the oldest photo take room in its month.
            val months = index.buckets.mapIndexed { month, bucket ->
                RailMonth(bucket, (index.counts[month] + if (month == 0) index.lead else 0).toUInt())
            }
            dateRail(months, RailShape(index.columns.toUInt(), rowHeight.toDouble(), 0.0, viewport.toDouble(), true))
        } ?: return@BoxWithConstraints
        if (index.cells / index.columns * rowHeight < viewport * 4) return@BoxWithConstraints

        val currentRail by rememberUpdatedState(rail)
        val scope = rememberCoroutineScope()
        val haptics = LocalHapticFeedback.current
        var held by remember { mutableStateOf<Float?>(null) }
        var visible by remember { mutableStateOf(false) }
        LaunchedEffect(grid.isScrollInProgress, held != null) {
            if (grid.isScrollInProgress || held != null) {
                visible = true
            } else {
                delay(1500)
                visible = false
            }
        }
        val resting by remember(rail, rowHeight) {
            derivedStateOf {
                val row = grid.firstVisibleItemIndex / index.columns
                rail.fractionAt((row * rowHeight + grid.firstVisibleItemScrollOffset).toDouble()).toFloat()
            }
        }
        val pill = 36.dp
        val travel = with(density) { (height - pill).toPx() }
        val fraction = (held ?: resting).coerceIn(0f, 1f)
        val format = remember { DateTimeFormatter.ofPattern("MMM yyyy") }
        val month = rail.monthAt(fraction.toDouble())?.toInt()
        val title = month?.let { format.format(monthOf(index.buckets[it])) } ?: ""
        LaunchedEffect(title) {
            if (held != null) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }

        AnimatedVisibility(held != null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                for (year in rail.yearMarks(height.value.toDouble(), 28.0)) {
                    Box(
                        Modifier.align(Alignment.TopEnd)
                            .offset { IntOffset(-8.dp.roundToPx(), (travel * year.fraction).roundToInt()) }
                            .glass(CircleShape).padding(horizontal = 9.dp, vertical = 3.dp),
                    ) {
                        Label(year.year.toString(), Type.caption)
                    }
                }
            }
        }
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopEnd)) {
            Box(
                Modifier
                    .offset { IntOffset((if (held != null) -64.dp else -6.dp).roundToPx(), (travel * fraction).roundToInt()) }
                    .pointerInput(travel, index) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            var at = resting
                            var across = 0f
                            held = at
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val moved = change.positionChange()
                                change.consume()
                                across += moved.x
                                // Away from the edge the finger scrubs finer, as iOS's video scrubbers do.
                                val speed = if (across < -120.dp.toPx()) 0.25f else if (across < -60.dp.toPx()) 0.5f else 1f
                                at = (at + moved.y * speed / travel).coerceIn(0f, 1f)
                                held = at
                                val y = currentRail.yAt(at.toDouble()).toFloat()
                                val row = (y / rowHeight).toInt()
                                scope.launch { grid.scrollToItem(row * index.columns, (y - row * rowHeight).toInt()) }
                            }
                            held = null
                        }
                    }
                    .glass(CircleShape).height(pill).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Label(title, Type.caption)
            }
        }
    }
}
