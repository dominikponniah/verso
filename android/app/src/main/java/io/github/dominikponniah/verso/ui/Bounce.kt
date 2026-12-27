package io.github.dominikponniah.verso.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/** The rubber band of an iPhone's scroll views: pulled past an end the content follows less and less, then springs back. */
class BounceFactory : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = Bounce()
    override fun equals(other: Any?) = other is BounceFactory
    override fun hashCode() = 1
}

private class Bounce : OverscrollEffect {
    private val offset = Animatable(Offset.Zero, Offset.VectorConverter)
    private var scope: CoroutineScope? = null

    private fun set(value: Offset) {
        scope?.launch { offset.snapTo(value) }
        target = value
    }

    private var target = Offset.Zero

    override fun applyToScroll(delta: Offset, source: NestedScrollSource, performScroll: (Offset) -> Offset): Offset {
        if (source != NestedScrollSource.UserInput) return performScroll(delta)
        // A drag back towards the content first gives back what was pulled.
        var left = delta
        var pulled = target
        if (pulled.y != 0f && sign(pulled.y) != sign(left.y) && left.y != 0f) {
            val back = if (abs(left.y) > abs(pulled.y)) -pulled.y else left.y
            pulled = pulled.copy(y = pulled.y + back)
            left = left.copy(y = left.y - back)
            set(pulled)
        }
        val consumed = performScroll(left)
        val beyond = left.y - consumed.y
        if (abs(beyond) > 0.5f) set(pulled.copy(y = pulled.y + beyond * 0.35f / (1f + abs(pulled.y) / 300f)))
        return delta
    }

    override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
        val left = if (target.y == 0f) velocity - performFling(velocity) else velocity
        target = Offset.Zero
        offset.animateTo(Offset.Zero, spring(dampingRatio = 0.85f, stiffness = 180f), Offset(0f, left.y * 0.35f))
    }

    override val isInProgress get() = offset.value != Offset.Zero

    override val node: DelegatableNode = object : Modifier.Node(), LayoutModifierNode {
        override fun onAttach() {
            scope = coroutineScope
        }

        override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
            val placeable = measurable.measure(constraints)
            return layout(placeable.width, placeable.height) {
                placeable.placeWithLayer(0, 0) { translationY = offset.value.y }
            }
        }
    }
}
