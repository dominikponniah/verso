package io.github.dominikponniah.verso.ui.albums

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.composables.icons.lucide.R as Lucide
import io.github.dominikponniah.verso.R
import io.github.dominikponniah.verso.data.Library
import io.github.dominikponniah.verso.data.Thumbnail
import io.github.dominikponniah.verso.ui.GlassButton
import io.github.dominikponniah.verso.ui.Icon
import io.github.dominikponniah.verso.ui.Label
import io.github.dominikponniah.verso.ui.LargeTitlePage
import io.github.dominikponniah.verso.ui.LocalPalette
import io.github.dominikponniah.verso.ui.Segmented
import io.github.dominikponniah.verso.ui.TextButton
import io.github.dominikponniah.verso.ui.Type
import io.github.dominikponniah.verso.ui.describe
import androidx.compose.ui.platform.LocalResources
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import uniffi.verso_bridge.AlbumFacts
import uniffi.verso_bridge.AlbumsHeader
import uniffi.verso_bridge.AlbumsOptions
import uniffi.verso_bridge.GalleryAlbum
import uniffi.verso_bridge.albumsSections
import java.text.Collator
import java.time.Instant

/** The account's albums, read when the page is first shown. */
class AlbumsState(private val library: Library) {
    var albums by mutableStateOf<List<GalleryAlbum>?>(null)
        private set
    var failure by mutableStateOf<Throwable?>(null)
        private set

    /** All, mine, or shared with me. */
    var shown by mutableIntStateOf(0)
    val list = LazyListState()

    fun refresh() {
        failure = null
        library.scope.launch {
            try {
                albums = library.api.albums()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                failure = error
            }
        }
    }
}

private val GalleryAlbum.owner get() = members.firstOrNull { it.role == "owner" }?.user

private fun time(text: String?): Instant? = text?.let { runCatching { Instant.parse(it) }.getOrNull() }

/** By year of their photos, the newest first and pinned ones ahead, as the shared core arranges them on every platform. */
private fun sections(albums: List<GalleryAlbum>, filter: String, userId: String?): List<Pair<AlbumsHeader?, List<GalleryAlbum>>> {
    val collator = Collator.getInstance()
    val names = (albums.map { it.name } + albums.map { it.owner?.name ?: "" }).distinct().sortedWith(collator)
    var rank = 0u
    val ranks = HashMap<String, UInt>()
    names.forEachIndexed { place, name ->
        if (place > 0 && collator.compare(names[place - 1], name) != 0) rank++
        ranks[name] = rank
    }
    val facts = albums.map {
        AlbumFacts(
            title = it.name, ownerId = it.owner?.id, ownerName = it.owner?.name ?: "", shared = it.shared,
            assetCount = it.assetCount, createdAt = time(it.createdAt), updatedAt = time(it.updatedAt),
            startDate = time(it.startDate), endDate = time(it.endDate), pinned = it.pinned == true,
        )
    }
    val options = AlbumsOptions(filter, "Year", "desc", "MostRecentPhoto", "desc")
    return albumsSections(facts, options, userId, ranks).map { section ->
        section.header to section.albums.map { albums[it.toInt()] }
    }
}

@Composable
fun AlbumsPage(library: Library, state: AlbumsState, onAccount: () -> Unit, onAlbum: (GalleryAlbum) -> Unit) {
    val palette = LocalPalette.current
    val resources = LocalResources.current
    val albums = state.albums
    val filters = listOf(stringResource(R.string.all), stringResource(R.string.mine), stringResource(R.string.shared_with_me))
    val sections = remember(albums, state.shown, library.userId) {
        albums?.let { sections(it, listOf("All", "Owned", "Shared")[state.shown], library.userId) }.orEmpty()
    }
    LargeTitlePage(
        stringResource(R.string.albums),
        state = state.list,
        trailing = {
            GlassButton(Lucide.drawable.lucide_ic_refresh_cw, stringResource(R.string.refresh)) { state.refresh() }
            Spacer(Modifier.padding(start = 8.dp))
            GlassButton(Lucide.drawable.lucide_ic_circle_user_round, stringResource(R.string.account), onAccount)
        },
    ) {
        item {
            Box(Modifier.fillMaxWidth().clip(CircleShape).background(palette.separator.copy(alpha = 0.14f))) {
                Segmented(filters, state.shown, Modifier.fillMaxWidth()) { state.shown = it }
            }
        }
        state.failure?.let { failure ->
            item {
                Label(resources.describe(failure), color = palette.destructive, modifier = Modifier.padding(top = 16.dp))
                TextButton(stringResource(R.string.retry)) { state.refresh() }
            }
        }
        if (sections.isEmpty() && state.failure == null) {
            item {
                Label(
                    stringResource(if (albums == null) R.string.loading else R.string.no_albums),
                    color = palette.secondary, modifier = Modifier.padding(top = 24.dp),
                )
            }
        }
        for ((header, members) in sections) {
            item {
                val title = when (header) {
                    is AlbumsHeader.Year -> header.year.toString()
                    AlbumsHeader.UnknownYear -> stringResource(R.string.unknown_year)
                    else -> null
                }
                title?.let { Label(it, Type.title, modifier = Modifier.padding(top = 20.dp)) }
            }
            members.chunked(2).forEach { pair ->
                item {
                    Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        for (album in pair) AlbumCard(library, album, Modifier.weight(1f)) { onAlbum(album) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumCard(library: Library, album: GalleryAlbum, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Column(modifier.clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                .background(palette.separator.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            val cover = album.thumbnailAssetId
            if (cover == null) {
                Icon(Lucide.drawable.lucide_ic_images, null, 32.dp, palette.secondary)
            } else {
                AsyncImage(Thumbnail(cover), null, library.images, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Label(album.name, Type.footnote, modifier = Modifier.padding(top = 6.dp), maxLines = 1)
        Label(pluralStringResource(R.plurals.items, album.assetCount.toInt(), album.assetCount.toInt()), Type.footnote, palette.secondary)
    }
}
