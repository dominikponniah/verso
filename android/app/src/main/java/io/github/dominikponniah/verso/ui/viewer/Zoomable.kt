package io.github.dominikponniah.verso.ui.viewer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/** What the viewer is told about the photo's gestures. */
class ZoomEvents(
    val onTap: () -> Unit,
    val onDrag: (Offset) -> Unit,
    val onDragEnd: (velocity: Float) -> Unit,
    val onSwipeUp: () -> Unit,
    val onZoomed: (Boolean) -> Unit,
)

private const val MAX_ZOOM = 6f
private const val DOUBLE_TAP_ZOOM = 2.5f

/**
 * A photo to pinch and double-tap into. Unzoomed, a drag down is the viewer's (closing), a swipe up its details, and a
 * sideways drag the pager's. Zoomed, the drag pans, and past a side edge it goes on to the pager.
 */
@Composable
fun Zoomable(ratio: Float, current: Boolean, events: ZoomEvents, content: @Composable BoxScope.() -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(events)

    /** The offset kept within the picture's edges, [size] being the page's. */
    fun bounded(value: Offset, zoom: Float, width: Float, height: Float): Offset {
        val pictureWidth = if (ratio > width / height) width else height * ratio
        val pictureHeight = if (ratio > width / height) width / ratio else height
        val x = ((pictureWidth * zoom - width) / 2).coerceAtLeast(0f)
        val y = ((pictureHeight * zoom - height) / 2).coerceAtLeast(0f)
        return Offset(value.x.coerceIn(-x, x), value.y.coerceIn(-y, y))
    }

    // One animation at a time: a newer one takes over.
    var animation by remember { mutableStateOf<Job?>(null) }
    fun animate(zoom: Float, to: Offset) {
        val fromScale = scale
        val fromOffset = offset
        animation?.cancel()
        animation = scope.launch {
            val progress = Animatable(0f)
            progress.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 320f)) {
                scale = fromScale + (zoom - fromScale) * value
                offset = fromOffset + (to - fromOffset) * value
            }
            latest.onZoomed(zoom > 1.01f)
        }
    }

    LaunchedEffect(current) {
        if (!current) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    Box(
        Modifier.fillMaxSize()
            .pointerInput(ratio) {
                detectTapGestures(
                    onTap = { latest.onTap() },
                    onDoubleTap = { tap ->
                        if (scale > 1.01f) {
                            animate(1f, Offset.Zero)
                        } else {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val to = (center - tap) * (DOUBLE_TAP_ZOOM - 1)
                            animate(DOUBLE_TAP_ZOOM, bounded(to, DOUBLE_TAP_ZOOM, size.width.toFloat(), size.height.toFloat()))
                        }
                    },
                )
            }
            .pointerInput(ratio) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var total = Offset.Zero
                    // Decided once the finger has moved enough: the viewer's drag down, a swipe up, or not ours.
                    var vertical: Boolean? = null
                    var up = false
                    var pinched = false
                    var dragged = Offset.Zero
                    val velocity = VelocityTracker()
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size > 1) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid() - Offset(size.width / 2f, size.height / 2f)
                            val next = (scale * zoom).coerceIn(0.8f, MAX_ZOOM)
                            val applied = next / scale
                            offset = (offset - centroid) * applied + centroid + pan
                            scale = next
                            pinched = true
                            latest.onZoomed(true)
                            event.changes.forEach { it.consume() }
                            continue
                        }
                        val change = pressed.first()
                        val moved = change.positionChange()
                        total += moved
                        if (pinched || scale > 1.01f) {
                            val wanted = offset + moved
                            val kept = bounded(wanted, scale, size.width.toFloat(), size.height.toFloat())
                            val atSide = wanted.x != kept.x && abs(moved.x) > abs(moved.y) && !pinched
                            offset = kept
                            if (!atSide) change.consume()
                            continue
                        }
                        if (vertical == null && total.getDistance() > viewConfiguration.touchSlop) {
                            vertical = abs(total.y) > abs(total.x) * 1.2f
                            up = total.y < 0
                        }
                        if (vertical == true) {
                            change.consume()
                            if (!up) {
                                dragged += moved
                                velocity.addPosition(change.uptimeMillis, dragged)
                                latest.onDrag(dragged)
                            }
                        }
                    }
                    if (vertical == true) {
                        if (up) {
                            if (total.y < -80f) latest.onSwipeUp()
                        } else {
                            latest.onDragEnd(velocity.calculateVelocity().y)
                        }
                    }
                    if (pinched || (scale != 1f && total.getDistance() > viewConfiguration.touchSlop)) {
                        val zoom = scale.coerceIn(1f, MAX_ZOOM)
                        animate(zoom, bounded(offset, zoom, size.width.toFloat(), size.height.toFloat()))
                    }
                }
            },
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
            content = content,
        )
    }
}
