package io.github.dominikponniah.verso.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch

/** The system colours of an iPhone app: the iPhone edition takes its platform's colours too (DESIGN.md, "Colours"). */
class Palette(
    val background: Color,
    val group: Color,
    val label: Color,
    val secondary: Color,
    val separator: Color,
    val accent: Color,
    val destructive: Color,
)

private val Light = Palette(
    Color(0xFFF2F2F7), Color(0xFFFFFFFF), Color(0xFF000000), Color(0x993C3C43), Color(0x4A3C3C43),
    Color(0xFF007AFF), Color(0xFFFF3B30),
)
private val Dark = Palette(
    Color(0xFF000000), Color(0xFF1C1C1E), Color(0xFFFFFFFF), Color(0x99EBEBF5), Color(0x99545458),
    Color(0xFF0A84FF), Color(0xFFFF453A),
)

val LocalPalette = staticCompositionLocalOf { Light }

object Type {
    val largeTitle = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
    val body = TextStyle(fontSize = 17.sp)
    val headline = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    val footnote = TextStyle(fontSize = 13.sp)
}

/** Pressing dims the content, as on an iPhone: no ripple. */
private object Dim : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = DimNode(interactionSource)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 0
}

private class DimNode(private val interactions: InteractionSource) : Modifier.Node(), DrawModifierNode {
    private var pressed = false

    override fun onAttach() {
        coroutineScope.launch {
            interactions.interactions.collect {
                pressed = it is PressInteraction.Press
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (pressed) drawRect(Color.Black.copy(alpha = 0.12f))
    }
}

@Composable
fun VersoTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalPalette provides if (isSystemInDarkTheme()) Dark else Light,
        LocalIndication provides Dim,
        content = content,
    )
}
