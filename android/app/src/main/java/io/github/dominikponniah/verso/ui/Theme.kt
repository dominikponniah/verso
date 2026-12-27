package io.github.dominikponniah.verso.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.LocalOverscrollFactory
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
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import io.github.dominikponniah.verso.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch

/** The system colours of an iPhone app: the iPhone edition takes its platform's colours too (DESIGN.md, "Colours"). */
data class Palette(
    val background: Color,
    val group: Color,
    val label: Color,
    val secondary: Color,
    val separator: Color,
    val accent: Color,
    val destructive: Color,
    val isDark: Boolean = false,
)

private val Light = Palette(
    Color(0xFFF2F2F7), Color(0xFFFFFFFF), Color(0xFF000000), Color(0x993C3C43), Color(0x4A3C3C43),
    Color(0xFF007AFF), Color(0xFFFF3B30),
)
private val Dark = Palette(
    Color(0xFF000000), Color(0xFF1C1C1E), Color(0xFFFFFFFF), Color(0x99EBEBF5), Color(0x99545458),
    Color(0xFF0A84FF), Color(0xFFFF453A), isDark = true,
)

val LocalPalette = staticCompositionLocalOf { Light }

/** Inter (SIL Open Font License, licenses/Inter-OFL.txt), its variable file at the weights used. */
@OptIn(ExperimentalTextApi::class)
private val Inter = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(R.font.inter, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    },
)

object Type {
    val largeTitle = TextStyle(fontFamily = Inter, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
    val title = TextStyle(fontFamily = Inter, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
    val body = TextStyle(fontFamily = Inter, fontSize = 17.sp, letterSpacing = (-0.2).sp)
    val headline = TextStyle(fontFamily = Inter, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
    val footnote = TextStyle(fontFamily = Inter, fontSize = 13.sp)
    val caption = TextStyle(fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
        LocalOverscrollFactory provides BounceFactory(),
        content = content,
    )
}
