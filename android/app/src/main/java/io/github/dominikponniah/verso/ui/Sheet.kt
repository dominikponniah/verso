package io.github.dominikponniah.verso.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * A sheet with a grabber that rests at half or nearly the whole height, dragged between the two and down to close.
 * [open] false lets it slide away, then [onClosed] is told.
 */
@Composable
fun Sheet(
    open: Boolean,
    onDismiss: () -> Unit,
    onClosed: () -> Unit,
    tall: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    // In the dark a sheet stands on a lighter ground than the page under it.
    val palette = LocalPalette.current.let {
        if (it.isDark) it.copy(background = Color(0xFF1C1C1E), group = Color(0xFF2C2C2E)) else it
    }
    BackHandler(enabled = open, onBack = onDismiss)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = with(LocalDensity.current) { maxHeight.toPx() }
        val large = height * 0.08f
        val medium = height * 0.45f
        val top = remember { Animatable(height) }
        val scope = rememberCoroutineScope()
        val motion = spring<Float>(dampingRatio = 0.86f, stiffness = 350f)
        LaunchedEffect(open) {
            if (open) {
                top.animateTo(if (tall) large else medium, motion)
            } else {
                top.animateTo(height, motion)
                onClosed()
            }
        }
        fun drag(delta: Float): Float {
            val next = (top.value + delta).coerceIn(large, height)
            val used = next - top.value
            scope.launch { top.snapTo(next) }
            return used
        }
        fun settle(velocity: Float) {
            val aim = top.value + velocity * 0.15f
            val stop = listOf(large, medium, height).minBy { kotlin.math.abs(it - aim) }
            if (stop == height) onDismiss() else scope.launch { top.animateTo(stop, motion, velocity) }
        }
        // A scroll in the content first grows the sheet, and a pull past its top lowers it.
        val nested = remember(height) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource) =
                    if (available.y < 0 && source == NestedScrollSource.UserInput && top.value > large) {
                        Offset(0f, drag(available.y))
                    } else {
                        Offset.Zero
                    }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
                    if (available.y > 0 && source == NestedScrollSource.UserInput) Offset(0f, drag(available.y)) else Offset.Zero

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (top.value <= large + 1f) return Velocity.Zero
                    settle(available.y)
                    return available
                }
            }
        }
        Box(
            Modifier.fillMaxSize()
                .drawBehind { drawRect(Color.Black.copy(alpha = 0.3f * ((height - top.value) / (height - medium)).coerceIn(0f, 1f))) }
                .pointerInput(Unit) { detectTapGestures { onDismiss() } },
        )
        Column(
            Modifier.offset { IntOffset(0, top.value.toInt()) }
                .fillMaxWidth()
                .height(maxHeight - with(LocalDensity.current) { large.toDp() })
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(palette.background)
                .pointerInput(Unit) { detectTapGestures { } }
                .draggable(rememberDraggableState { drag(it) }, Orientation.Vertical, onDragStopped = { settle(it) }),
        ) {
            Box(Modifier.fillMaxWidth().height(20.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp, 5.dp).clip(CircleShape).background(palette.separator))
            }
            CompositionLocalProvider(LocalPalette provides palette) {
                Column(
                    Modifier.fillMaxWidth().nestedScroll(nested).verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 24.dp),
                    content = content,
                )
            }
        }
    }
}
