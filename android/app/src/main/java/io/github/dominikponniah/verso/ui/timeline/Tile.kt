package io.github.dominikponniah.verso.ui.timeline

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.composables.icons.lucide.R as Lucide
import io.github.dominikponniah.verso.data.Library
import io.github.dominikponniah.verso.data.ThumbHash
import io.github.dominikponniah.verso.data.Thumbnail
import io.github.dominikponniah.verso.ui.Icon
import io.github.dominikponniah.verso.ui.Label
import io.github.dominikponniah.verso.ui.LocalPalette
import io.github.dominikponniah.verso.ui.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.verso_bridge.TimelineAsset

/** The ThumbHash's blurred picture, decoded off the drawing thread. */
@Composable
fun rememberPlaceholder(hash: String?): BitmapPainter? {
    val bitmap by produceState<Bitmap?>(hash?.let(ThumbHash::cached), hash) {
        value = hash?.let { ThumbHash.cached(it) ?: withContext(Dispatchers.Default) { ThumbHash.bitmap(it) } }
    }
    return remember(bitmap) { bitmap?.let { BitmapPainter(it.asImageBitmap()) } }
}

fun duration(milliseconds: ULong): String {
    val seconds = (milliseconds / 1000u).toLong()
    return if (seconds >= 3600) {
        "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    } else {
        "%d:%02d".format(seconds / 60, seconds % 60)
    }
}

/** A photo's picture filling its space: the placeholder until the thumbnail is there. */
@Composable
fun Picture(library: Library, asset: TimelineAsset?, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Box(modifier.background(palette.separator.copy(alpha = 0.18f))) {
        if (asset == null) return@Box
        val placeholder = rememberPlaceholder(asset.thumbhash)
        // Underneath, not the loader's placeholder: it may be decoded after the request has begun.
        placeholder?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        AsyncImage(
            model = Thumbnail(asset.id),
            imageLoader = library.images,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** A grid's tile: the picture with what marks the photo. */
@Composable
fun Tile(library: Library, asset: TimelineAsset?, modifier: Modifier = Modifier) {
    Box(modifier) {
        Picture(library, asset, Modifier.fillMaxSize())
        if (asset == null) return@Box
        val corner = Modifier.padding(5.dp)
        if (!asset.isImage) {
            Label(asset.durationMs?.let(::duration) ?: "", Type.caption, Color.White, corner.align(Alignment.BottomEnd))
        }
        if (library.isFavorite(asset)) {
            Box(corner.align(Alignment.BottomStart)) { Icon(Lucide.drawable.lucide_ic_heart, null, 15.dp, Color.White) }
        }
        if (asset.stackId != null) {
            Box(corner.align(Alignment.TopEnd)) { Icon(Lucide.drawable.lucide_ic_layers, null, 15.dp, Color.White) }
        }
    }
}
