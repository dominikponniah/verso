package io.github.dominikponniah.verso.ui

import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.clickable
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import com.composables.icons.lucide.R as Lucide
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import io.github.dominikponniah.verso.R
import io.github.dominikponniah.verso.data.Library
import io.github.dominikponniah.verso.data.Photos
import io.github.dominikponniah.verso.data.Search
import io.github.dominikponniah.verso.ui.albums.AlbumPage
import io.github.dominikponniah.verso.upload.AutoUpload
import io.github.dominikponniah.verso.upload.BackupPage
import io.github.dominikponniah.verso.ui.albums.AlbumsPage
import io.github.dominikponniah.verso.ui.albums.AlbumsState
import io.github.dominikponniah.verso.ui.albums.OpenAlbum
import io.github.dominikponniah.verso.ui.search.SearchPage
import io.github.dominikponniah.verso.ui.timeline.GridAnchor
import io.github.dominikponniah.verso.data.TimelineIndex
import io.github.dominikponniah.verso.data.localTime
import io.github.dominikponniah.verso.ui.timeline.AllPhotos
import io.github.dominikponniah.verso.ui.timeline.Months
import io.github.dominikponniah.verso.ui.timeline.Years
import io.github.dominikponniah.verso.ui.viewer.Viewer
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private enum class Page { Library, Albums, Search }
private enum class Mode { Years, Months, All }
private class Opened(val photos: Photos, val photo: Int, val rect: Rect?, val anchor: GridAnchor?)

/** The signed-in app: the tabs, the library's pages, and the viewer over them. */
@Composable
fun Root(library: Library, onSignOut: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(Page.Library) }
    var mode by rememberSaveable { mutableStateOf(Mode.All) }
    var monthsStart by rememberSaveable { mutableStateOf<String?>(null) }
    var opened by remember { mutableStateOf<Opened?>(null) }
    var account by remember { mutableStateOf(false) }
    var uploading by rememberSaveable { mutableStateOf(false) }
    var backup by remember { mutableStateOf(false) }
    if (uploading) backup = true
    var accountOpen by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val albums = remember { AlbumsState(library) }
    var album by remember { mutableStateOf<OpenAlbum?>(null) }
    val search = remember { Search(library) }
    val searchAnchor = remember { GridAnchor(LazyGridState()) }
    val scope = rememberCoroutineScope()
    val index = library.timeline.index
    // The grid opens at its newest photos: the last cell, which the grid keeps at its bottom.
    val grid = remember(index) { LazyGridState((index?.cells ?: 1) - 1) }
    val anchor = remember(grid) { GridAnchor(grid) }
    val atNewest by remember(grid) { derivedStateOf { !grid.canScrollForward } }
    val haze = rememberHazeState()
    val resources = LocalResources.current
    val window = LocalActivity.current?.window
    val context = LocalContext.current

    // Back in the app, the library is read again: photos may have come and gone meanwhile. An open viewer goes by
    // place, so it waits.
    LifecycleStartEffect(library) {
        AutoUpload.apply(context)
        if (library.timeline.index != null && opened == null) library.timeline.refresh()
        onStopOrDispose { }
    }
    BackHandler(enabled = page != Page.Library) { page = Page.Library }
    BackHandler(enabled = page == Page.Library && mode != Mode.All) {
        mode = if (mode == Mode.Months) Mode.Years else Mode.All
    }

    fun open(photos: Photos, photo: Int, from: GridAnchor) {
        scope.launch { opened = Opened(photos, photo, from.tile(photo), from) }
    }
    BackHandler(enabled = page == Page.Albums && album != null) { album = null }
    LaunchedEffect(page) { if (page == Page.Albums && albums.albums == null) albums.refresh() }

    /** Scrolls up through 10,000 photos at a steady fast pace, and reports the frame times. */
    fun scrollTest() {
        if (index == null || window == null) return
        accountOpen = false
        page = Page.Library
        mode = Mode.All
        scope.launch {
            grid.scrollToItem(index.cells - 1)
            withFrameNanos { }
            val goal = (grid.firstVisibleItemIndex - 10_000).coerceAtLeast(0)
            val screen = grid.layoutInfo.viewportSize.height.toFloat()
            FrameStats.start(window)
            val started = System.nanoTime()
            while (grid.firstVisibleItemIndex > goal && grid.canScrollBackward) {
                grid.animateScrollBy(-screen * 8, androidx.compose.animation.core.tween(1000, easing = androidx.compose.animation.core.LinearEasing))
            }
            val seconds = (System.nanoTime() - started) / 1e9
            result = FrameStats.stop(window)?.let {
                resources.getString(
                    R.string.scroll_result, index.cells - 1 - grid.firstVisibleItemIndex, seconds, it.frames, it.median, it.p90,
                    it.p99, it.worst, it.late, it.late * 100.0 / it.frames,
                )
            }
        }
    }

    val palette = LocalPalette.current
    // Over the photos and in the viewer the system's bars need light icons, whatever the theme.
    var viewerDark by remember { mutableStateOf(false) }
    val viewing = opened != null
    val view = LocalView.current
    SideEffect {
        window?.let {
            val bars = WindowCompat.getInsetsController(it, view)
            bars.isAppearanceLightStatusBars = !palette.isDark && !(viewing && viewerDark)
            bars.isAppearanceLightNavigationBars = !palette.isDark && !(viewing && viewerDark)
        }
    }
    Box(Modifier.fillMaxSize().background(palette.background)) {
        Box(Modifier.fillMaxSize().hazeSource(haze)) {
            when (page) {
                Page.Library -> when {
                    index == null -> Status(library)
                    index.total == 0 -> Box(Modifier.fillMaxSize(), Alignment.Center) { Label(stringResource(R.string.empty_library)) }
                    else -> AnimatedContent(
                        mode,
                        transitionSpec = {
                            (fadeIn() + scaleIn(spring(stiffness = 400f), initialScale = if (targetState > initialState) 0.9f else 1.1f))
                                .togetherWith(fadeOut())
                        },
                        label = "mode",
                    ) { shown ->
                        when (shown) {
                            Mode.All -> AllPhotos(library, index, anchor) { open(library.timeline, it, anchor) }
                            Mode.Months -> Months(library, index, monthsStart) { photo ->
                                mode = Mode.All
                                scope.launch { grid.scrollToItem((photo + index.lead - index.columns * 2).coerceAtLeast(0)) }
                            }
                            Mode.Years -> Years(library, index) { year ->
                                monthsStart = year
                                mode = Mode.Months
                            }
                        }
                    }
                }
                Page.Albums -> AnimatedContent(
                    album,
                    transitionSpec = {
                        // A page pushed from the side, and back.
                        if (targetState != null) {
                            slideInHorizontally(spring(stiffness = 400f)) { it }.togetherWith(slideOutHorizontally { -it / 3 })
                        } else {
                            slideInHorizontally(spring(stiffness = 400f)) { -it / 3 }.togetherWith(slideOutHorizontally { it })
                        }
                    },
                    label = "album",
                ) { shown ->
                    if (shown == null) {
                        AlbumsPage(
                            library, albums,
                            onAccount = {
                                account = true
                                accountOpen = true
                            },
                            onAlbum = { album = OpenAlbum(library, it) },
                        )
                    } else {
                        AlbumPage(library, shown, onBack = { album = null }) { open(shown.timeline, it, shown.anchor) }
                    }
                }
                Page.Search -> SearchPage(library, search, searchAnchor) { open(search, it, searchAnchor) }
            }
        }

        CompositionLocalProvider(LocalHaze provides haze) {
            if (page == Page.Library && index != null && index.total > 0) Title(library, index, grid, mode)
            val shrunk = page == Page.Library && mode == Mode.All && !atNewest
            BottomBar(
                page, mode, shrunk,
                onPage = { next ->
                    if (next == Page.Albums && page == Page.Albums) album = null
                    if (next == Page.Library && page == Page.Library && index != null) {
                        // A tap on the tab shown goes to the newest photos.
                        if (mode != Mode.All) mode = Mode.All else scope.launch { grid.animateScrollToItem(index.cells - 1) }
                    }
                    page = next
                },
                onMode = {
                    monthsStart = null
                    mode = it
                },
                Modifier.align(Alignment.BottomCenter),
            )
        }

        opened?.let { shown ->
            Viewer(library, shown.photos, shown.photo, shown.rect, { shown.anchor?.tile(it) }, onDark = { viewerDark = it }) { opened = null }
        }
        if (account) {
            Sheet(open = accountOpen, onDismiss = { accountOpen = false }, onClosed = { account = false }, tall = true) {
                SheetHeader(stringResource(R.string.account)) { accountOpen = false }
                Group { Label(library.account.server, modifier = Modifier.padding(16.dp)) }
                Spacer(Modifier.height(20.dp))
                Group {
                    DisclosureRow(Lucide.drawable.lucide_ic_cloud_upload, stringResource(R.string.backup)) { uploading = true }
                    Separator()
                    DisclosureRow(Lucide.drawable.lucide_ic_gauge, stringResource(R.string.scroll_test)) { scrollTest() }
                }
                Spacer(Modifier.height(20.dp))
                Group { TextButton(stringResource(R.string.sign_out), palette.destructive, onSignOut) }
                Label(stringResource(R.string.unofficial), Type.footnote, palette.secondary, Modifier.padding(16.dp, 10.dp))
            }
        }
        // Over the account's sheet, as the iPhone pushes it.
        if (backup) {
            Sheet(open = uploading, onDismiss = { uploading = false }, onClosed = { backup = false }, tall = true) {
                SheetHeader(stringResource(R.string.backup)) { uploading = false }
                BackupPage()
            }
        }
        result?.let { text ->
            BackHandler { result = null }
            Box(Modifier.fillMaxSize().background(Color(0x66000000)), Alignment.Center) {
                Column(Modifier.padding(32.dp).clip(RoundedCornerShape(16.dp)).background(palette.group).padding(20.dp)) {
                    Label(text)
                    TextButton(stringResource(R.string.done)) { result = null }
                }
            }
        }
    }
}

@Composable
private fun Status(library: Library) {
    val failure = library.timeline.failure
    Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
        if (failure == null) {
            Label(stringResource(R.string.loading), color = LocalPalette.current.secondary)
        } else {
            Label(LocalResources.current.describe(failure), color = LocalPalette.current.destructive, modifier = Modifier.padding(24.dp))
            TextButton(stringResource(R.string.retry)) { library.timeline.refresh() }
        }
    }
}

/** The Library's large title in the bar's row, over the photos, with one line under it. */
@Composable
private fun Title(library: Library, index: TimelineIndex, grid: LazyGridState, mode: Mode) {
    val format = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    // The days of the photos in view while scrolled back; the count at the newest end.
    val range by remember(index, grid) {
        derivedStateOf {
            if (!grid.canScrollForward) return@derivedStateOf null
            val items = grid.layoutInfo.visibleItemsInfo
            fun day(cell: Int?) = cell?.let { library.timeline.asset((it - index.lead).coerceAtLeast(0)) }
                ?.let { runCatching { format.format(localTime(it.fileCreatedAt, it.localOffsetHours)) }.getOrNull() }
            val first = day(items.firstOrNull()?.index)
            val last = day(items.lastOrNull()?.index)
            if (first == null || last == null) null else if (first == last) first else "$first – $last"
        }
    }
    val over = mode == Mode.All
    val ground = LocalPalette.current.background
    val color = LocalPalette.current.label
    // What runs on under the title fades into the page's ground, with no edge.
    val shade = Brush.verticalGradient(
        0f to ground.copy(alpha = 0.92f), 0.6f to ground.copy(alpha = 0.7f), 1f to ground.copy(alpha = 0f),
    )
    Column(Modifier.fillMaxWidth().background(shade).statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp)) {
        Label(stringResource(R.string.library), Type.largeTitle, color)
        Label(
            (if (over) range else null) ?: pluralStringResource(R.plurals.items, index.total, index.total),
            Type.caption, color,
        )
    }
}

/**
 * The floating tab bar. Scrolled back in All, it shrinks to the Library's tab, and Years, Months and All stand between
 * it and Search; in Years and Months the whole bar stays with them in a capsule above it.
 */
@Composable
private fun BottomBar(
    page: Page,
    mode: Mode,
    shrunk: Boolean,
    onPage: (Page) -> Unit,
    onMode: (Mode) -> Unit,
    modifier: Modifier,
) {
    val library = Tab(Lucide.drawable.lucide_ic_images, stringResource(R.string.library))
    val albums = Tab(Lucide.drawable.lucide_ic_library, stringResource(R.string.albums))
    val search = Tab(Lucide.drawable.lucide_ic_search, stringResource(R.string.search))
    val modes = listOf(stringResource(R.string.years), stringResource(R.string.months), stringResource(R.string.all))
    Column(
        modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (page == Page.Library && mode != Mode.All) {
            Box(Modifier.glass().padding(3.dp)) {
                Segmented(modes, mode.ordinal, Modifier.width(270.dp)) { onMode(Mode.entries[it]) }
            }
        }
        AnimatedContent(
            shrunk,
            transitionSpec = {
                (fadeIn() + scaleIn(initialScale = 0.92f)).togetherWith(fadeOut() + scaleOut(targetScale = 0.92f))
                    .using(SizeTransform(clip = false))
            },
            label = "bar",
        ) { small ->
            if (small) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Box(Modifier.glass().padding(4.dp)) { TabItem(library, true, 54.dp, labelled = false) { onPage(Page.Library) } }
                    Box(Modifier.weight(1f).glass().padding(horizontal = 4.dp, vertical = 13.dp)) {
                        Segmented(modes, mode.ordinal, Modifier.fillMaxWidth()) { onMode(Mode.entries[it]) }
                    }
                    Box(Modifier.glass().padding(4.dp)) { TabItem(search, false, 54.dp, labelled = false) { onPage(Page.Search) } }
                }
            } else {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    Row(Modifier.glass().padding(4.dp).height(54.dp)) {
                        TabItem(library, page == Page.Library, 92.dp) { onPage(Page.Library) }
                        TabItem(albums, page == Page.Albums, 92.dp) { onPage(Page.Albums) }
                    }
                    Box(Modifier.glass().padding(4.dp)) { TabItem(search, page == Page.Search, 54.dp) { onPage(Page.Search) } }
                }
            }
        }
    }
}

@Composable
private fun DisclosureRow(icon: Int, text: String, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, 22.dp, palette.accent)
        Label(text, modifier = Modifier.weight(1f).padding(start = 12.dp))
        Icon(Lucide.drawable.lucide_ic_chevron_right, null, 18.dp, palette.secondary)
    }
}
