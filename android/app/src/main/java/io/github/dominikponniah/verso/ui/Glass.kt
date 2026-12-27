package io.github.dominikponniah.verso.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/** What the glass in this part of the window blurs; none draws the glass as a plain tint. */
val LocalHaze = compositionLocalOf<HazeState?> { null }

/** The glass of the floating bars: what lies under it blurred and tinted, with a fine bright edge. */
@Composable
fun Modifier.glass(shape: Shape = CircleShape): Modifier {
    val dark = LocalPalette.current.isDark
    val tint = if (dark) Color(0xFF202023).copy(alpha = 0.62f) else Color.White.copy(alpha = 0.68f)
    val edge = Color.White.copy(alpha = if (dark) 0.16f else 0.7f)
    val state = LocalHaze.current
    val base = shadow(10.dp, shape, ambientColor = Color.Black.copy(alpha = 0.4f), spotColor = Color.Black.copy(alpha = 0.4f))
        .clip(shape)
    val filled = if (state == null) {
        base.background(tint)
    } else {
        base.hazeBlur(
            HazeInput.Sources(state),
            HazeBlurStyle {
                blurRadius(24.dp)
                colorEffects(listOf(HazeColorEffect.tint(tint)))
                noiseFactor(0f)
            },
        )
    }
    return filled.border(0.5.dp, edge, shape)
}

@Composable
fun Icon(id: Int, description: String?, size: Dp = 22.dp, color: Color = LocalPalette.current.label) {
    Image(
        painterResource(id), description, Modifier.size(size), colorFilter = ColorFilter.tint(color),
    )
}

@Composable
fun GlassButton(icon: Int, description: String, onClick: () -> Unit) {
    Box(
        Modifier.glass().clickable(role = Role.Button, onClick = onClick).size(44.dp).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null)
    }
}

/** A segmented control whose thumb slides on a spring. */
@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val palette = LocalPalette.current
    BoxWithConstraints(modifier.height(36.dp)) {
        val width = maxWidth / options.size
        val place by animateDpAsState(width * selected, spring(dampingRatio = 0.8f, stiffness = 500f), label = "thumb")
        Box(
            Modifier.offset(x = place).width(width).fillMaxHeight().padding(2.dp).clip(CircleShape)
                .background(if (palette.isDark) Color(0x4DFFFFFF) else Color.White),
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { index, text ->
                Box(Modifier.width(width).fillMaxHeight().clickable { onSelect(index) }, contentAlignment = Alignment.Center) {
                    Label(text, if (index == selected) Type.caption else Type.footnote)
                }
            }
        }
    }
}

class Tab(val icon: Int, val name: String)

/** A tab of the floating bar. */
@Composable
fun TabItem(tab: Tab, selected: Boolean, width: Dp, labelled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val color = if (selected) palette.accent else palette.label
    Column(
        Modifier.width(width).height(54.dp).clip(CircleShape)
            .background(if (selected) palette.separator.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(tab.icon, tab.name.takeIf { !labelled }, if (labelled) 23.dp else 26.dp, color)
        if (labelled) Label(tab.name, Type.caption.copy(fontSize = Type.caption.fontSize * 0.85f), color)
    }
}
