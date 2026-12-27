package io.github.dominikponniah.verso.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.runtime.CompositionLocalProvider

/** A page with a large title that scrolls away under a compact glass bar holding the same words. */
@Composable
fun LargeTitlePage(
    title: String,
    state: LazyListState = rememberLazyListState(),
    trailing: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val palette = LocalPalette.current
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val threshold = with(LocalDensity.current) { 36.dp.toPx() }
    val compact by remember { derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > threshold } }
    val bar by animateFloatAsState(if (compact) 1f else 0f, label = "bar")
    val haze = rememberHazeState()
    Box(Modifier.fillMaxSize().background(palette.background)) {
        LazyColumn(
            Modifier.fillMaxSize().hazeSource(haze),
            state = state,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = status + 44.dp, bottom = 120.dp),
        ) {
            item { Label(title, Type.largeTitle, modifier = Modifier.padding(bottom = 12.dp)) }
            content()
        }
        CompositionLocalProvider(LocalHaze provides haze) {
            Box(Modifier.fillMaxWidth().height(status + 44.dp)) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = bar }.glass(androidx.compose.ui.graphics.RectangleShape))
                Row(Modifier.fillMaxSize().padding(top = status), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    trailing()
                    Spacer(Modifier.padding(end = 8.dp))
                }
                Box(Modifier.fillMaxSize().padding(top = status).graphicsLayer { alpha = bar }, contentAlignment = Alignment.Center) {
                    Label(title, Type.headline)
                }
            }
        }
    }
}
