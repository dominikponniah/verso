package io.github.dominikponniah.verso.ui.viewer

import io.github.dominikponniah.verso.ui.LocalPalette
import io.github.dominikponniah.verso.ui.Icon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.clickable
import androidx.compose.animation.animateColorAsState
import android.text.format.DateFormat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.composables.icons.lucide.R as Lucide
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import io.github.dominikponniah.verso.R
import io.github.dominikponniah.verso.data.Library
import io.github.dominikponniah.verso.data.Thumbnail
import io.github.dominikponniah.verso.data.Photos
import io.github.dominikponniah.verso.data.localTime
import io.github.dominikponniah.verso.ui.GlassButton
import io.github.dominikponniah.verso.ui.Label
import io.github.dominikponniah.verso.ui.LocalHaze
import io.github.dominikponniah.verso.ui.Sheet
import io.github.dominikponniah.verso.ui.Type
import io.github.dominikponniah.verso.ui.describe
import io.github.dominikponniah.verso.ui.glass
import io.github.dominikponniah.verso.ui.timeline.Picture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uniffi.verso_bridge.TimelineAsset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A photo's rectangle fitted into the screen. */
private fun fitted(ratio: Float, width: Float, height: Float): Rect {
    val size = if (ratio > width / height) width to width / ratio else height * ratio to height
    return Rect(Offset((width - size.first) / 2, (height - size.second) / 2), androidx.compose.ui.geometry.Size(size.first, size.second))
}

private fun ratioOf(asset: TimelineAsset?): Float = asset?.ratio?.toFloat()?.takeIf { it > 0f } ?: 1f

/**
 * The viewer over the library. It grows out of the tile the photo was opened from and goes back into the tile of the
 * photo shown when closed; [tile] finds that rectangle, scrolling the grid to it if need be.
 */
@Composable
fun Viewer(
    library: Library,
    photos: Photos,
    start: Int,
    startRect: Rect?,
    tile: suspend (Int) -> Rect?,
    onDark: (Boolean) -> Unit,
    onClosed: () -> Unit,
) {
    val pager = rememberPagerState(initialPage = start) { photos.count }
    val scope = rememberCoroutineScope()
    // 0 in the tile, 1 open.
    val open = remember { Animatable(0f) }
    val drag = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var tileRect by remember { mutableStateOf(startRect) }
    var moving by remember { mutableStateOf(true) }
    var closing by remember { mutableStateOf(false) }
    var chrome by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }
    val motion = spring<Float>(dampingRatio = 0.86f, stiffness = 380f)

    LaunchedEffect(Unit) {
        open.animateTo(1f, motion)
        moving = false
    }
    val current = photos.asset(pager.currentPage)
    var message by remember { mutableStateOf<String?>(null) }
    val resources = LocalResources.current
    LaunchedEffect(message) {
        if (message != null) {
            delay(4000)
            message = null
        }
    }
    // A month read after the page was turned to changes what it needs.
    LaunchedEffect(pager.currentPage, current == null) {
        zoomed = false
        (pager.currentPage - 1..pager.currentPage + 1).forEach(photos::ensure)
    }

    // As on the iPhone: the page's ground around the photo while the buttons show, black once they are tapped away.
    val dark = LocalPalette.current.isDark || !chrome
    SideEffect { onDark(dark) }
    val ground by animateColorAsState(if (dark) Color.Black else Color.White, label = "ground")
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        fun close() {
            if (closing) return
            closing = true
            info = false
            scope.launch {
                tileRect = tile(pager.currentPage)
                // From where the drag left the picture, back into its tile.
                moving = true
                open.animateTo(0f, motion)
                onClosed()
            }
        }
        PredictiveBackHandler(enabled = !sheet) { events ->
            try {
                events.collect { open.snapTo(1f) ; drag.snapTo(Offset(0f, it.progress * height * 0.18f)) }
                close()
            } catch (cancelled: CancellationException) {
                scope.launch { drag.animateTo(Offset.Zero) }
                throw cancelled
            }
        }

        // How far a drag down has gone, 0 to 1: the photo shrinks and the grid shows through.
        fun pulled() = (drag.value.y / height * 2.5f).coerceIn(0f, 1f)
        val haze = rememberHazeState()
        Box(Modifier.fillMaxSize().hazeSource(haze)) {
            Box(
                Modifier.fillMaxSize().drawBehind {
                    drawRect(ground.copy(alpha = open.value.coerceIn(0f, 1f) * (1f - pulled())))
                },
            )
            val ratio = ratioOf(current)
            // The photo as it would be shown where the drag has it.
            fun dragged(): Rect {
                val full = fitted(ratio, width, height)
                val scale = 1f - pulled() * 0.35f
                return Rect(
                    full.center + drag.value - Offset(full.width, full.height) * (scale / 2),
                    androidx.compose.ui.geometry.Size(full.width * scale, full.height * scale),
                )
            }
            if (moving) {
                val from = tileRect ?: fitted(ratio, width, height).let { it.translate(0f, height * 0.1f) }
                val rect = lerp(from, dragged(), open.value.coerceIn(0f, 1.05f))
                val density = LocalDensity.current
                Box(
                    Modifier.offset { IntOffset(rect.left.toInt(), rect.top.toInt()) }
                        .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
                        .graphicsLayer { alpha = if (tileRect == null) open.value.coerceIn(0f, 1f) else 1f },
                ) {
                    Picture(library, current, Modifier.fillMaxSize())
                }
            }
            HorizontalPager(
                state = pager,
                userScrollEnabled = !moving,
                beyondViewportPageCount = 1,
                pageSpacing = 20.dp,
                key = { it },
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    alpha = if (moving) 0f else 1f
                    val scale = 1f - pulled() * 0.35f
                    scaleX = scale
                    scaleY = scale
                    translationX = drag.value.x
                    translationY = drag.value.y
                },
            ) { page ->
                val asset = photos.asset(page)
                val shown = page == pager.settledPage
                val events = ZoomEvents(
                    onTap = { chrome = !chrome },
                    onDrag = { scope.launch { drag.snapTo(it) } },
                    onDragEnd = { velocity ->
                        if (drag.value.y > height * 0.12f || velocity > 1500f) {
                            close()
                        } else {
                            scope.launch { drag.animateTo(Offset.Zero, spring(dampingRatio = 0.8f, stiffness = 400f)) }
                        }
                    },
                    onSwipeUp = {
                        sheet = true
                        info = true
                    },
                    onZoomed = { zoomed = it },
                )
                Zoomable(ratioOf(asset), current = page == pager.currentPage, events) {
                    if (asset == null) return@Zoomable
                    // The small picture at once, the preview over it when it comes.
                    AsyncImage(Thumbnail(asset.id), null, library.images, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    AsyncImage(
                        ImageRequest.Builder(LocalContext.current).data(Thumbnail(asset.id, preview = true)).build(),
                        null, library.images, Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
                    )
                    if (!asset.isImage && shown && !moving) {
                        Video(library, asset.id, ratioOf(asset), controls = chrome, onTap = { chrome = !chrome })
                    }
                }
            }
        }

        CompositionLocalProvider(LocalHaze provides haze) {
            AnimatedVisibility(chrome && !moving && drag.value == Offset.Zero, enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.statusBarsPadding().padding(12.dp)) {
                        GlassButton(Lucide.drawable.lucide_ic_chevron_left, stringResource(R.string.back), ::close)
                    }
                    current?.let { Heading(it, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp)) }
                    Column(
                        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // A video's controls take the filmstrip's place.
                        if (current?.isImage != false) {
                            Filmstrip(library, photos, pager.currentPage) { scope.launch { pager.scrollToPage(it) } }
                        }
                        Row(Modifier.glass().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            current?.takeIf(library::canFavorite)?.let { asset ->
                                val favorite = library.isFavorite(asset)
                                BarButton(
                                    if (favorite) R.drawable.heart_filled else Lucide.drawable.lucide_ic_heart,
                                    stringResource(if (favorite) R.string.unfavorite else R.string.favorite),
                                ) {
                                    message = null
                                    library.setFavorite(asset, !favorite) { message = resources.describe(it) }
                                }
                            }
                            BarButton(Lucide.drawable.lucide_ic_info, stringResource(R.string.info)) {
                                sheet = true
                                info = true
                            }
                        }
                    }
                }
            }
        }
        message?.let { text ->
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 128.dp)) {
                Label(text, Type.footnote, Color.White, Modifier.background(Color(0xE6333333), CircleShape).padding(horizontal = 16.dp, vertical = 10.dp))
            }
        }
        if (sheet && current != null) {
            Sheet(open = info, onDismiss = { info = false }, onClosed = { sheet = false }) {
                Info(library, current.id)
            }
        }
    }
}

/** The place and the day, in one glass capsule at the top. */
@Composable
private fun Heading(asset: TimelineAsset, modifier: Modifier) {
    val time = runCatching { localTime(asset.fileCreatedAt, asset.localOffsetHours) }.getOrNull() ?: return
    val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).format(time)
    val pattern = DateFormat.getBestDateTimePattern(LocalLocale.current.platformLocale, if (DateFormat.is24HourFormat(LocalContext.current)) "Hm" else "hm")
    val clock = DateTimeFormatter.ofPattern(pattern).format(time)
    val place = asset.city ?: asset.country
    Column(modifier.glass().padding(horizontal = 18.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Label(place ?: date, Type.caption)
        Label(if (place != null) "$date, $clock" else clock, Type.footnote)
    }
}

@Composable
private fun BarButton(icon: Int, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(60.dp, 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description)
    }
}

/** The row of small pictures under the photo, the one shown in the middle and a little apart. */
@Composable
private fun Filmstrip(library: Library, photos: Photos, current: Int, onPick: (Int) -> Unit) {
    val state = rememberLazyListState(current)
    BoxWithConstraints(Modifier.fillMaxWidth().height(40.dp)) {
        val side = (maxWidth - 46.dp) / 2
        LaunchedEffect(current) {
            if (kotlin.math.abs(state.firstVisibleItemIndex - current) > 12) state.scrollToItem(current) else state.animateScrollToItem(current)
        }
        LazyRow(state = state, contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            items(photos.count, key = { it }) { photo ->
                LaunchedEffect(photo) { photos.ensure(photo) }
                val here = photo == current
                Picture(
                    library, photos.asset(photo),
                    Modifier.padding(horizontal = if (here) 6.dp else 0.dp).size(if (here) 34.dp else 24.dp, 40.dp)
                        .clip(RoundedCornerShape(3.dp)).clickable { onPick(photo) },
                )
            }
        }
    }
}
