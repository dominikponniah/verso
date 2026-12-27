package io.github.dominikponniah.verso.ui.viewer

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.dominikponniah.verso.R
import io.github.dominikponniah.verso.data.Library
import io.github.dominikponniah.verso.ui.Group
import io.github.dominikponniah.verso.ui.Label
import io.github.dominikponniah.verso.ui.LocalPalette
import io.github.dominikponniah.verso.ui.Type
import io.github.dominikponniah.verso.ui.describe
import kotlinx.coroutines.CancellationException
import uniffi.verso_bridge.GalleryAsset
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A photo's details, in grouped cards. */
@Composable
fun ColumnScope.Info(library: Library, id: String) {
    val resources = LocalResources.current
    val palette = LocalPalette.current
    val result by produceState<Result<GalleryAsset>?>(null, id) {
        value = try {
            Result.success(library.api.asset(id))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }
    val asset = result?.getOrElse {
        Label(resources.describe(it), color = palette.destructive)
        return
    } ?: run {
        Label(stringResource(R.string.loading), color = palette.secondary)
        return
    }
    val exif = asset.exif
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        exif?.description?.takeIf { it.isNotBlank() }?.let { Card { Label(it) } }
        Card {
            val taken = runCatching { LocalDateTime.parse(asset.localDateTime.removeSuffix("Z")) }.getOrNull()
            taken?.let {
                Label(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).format(it), Type.headline)
                Label(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(it), Type.footnote, palette.secondary)
            }
            Label(asset.originalFileName, Type.footnote, palette.secondary)
        }
        Card {
            val camera = listOfNotNull(exif?.make, exif?.model).joinToString(" ")
            Label(camera.ifEmpty { stringResource(R.string.no_camera) }, Type.headline)
            exif?.lensModel?.takeIf { it.isNotBlank() }?.let { Label(it, Type.footnote, palette.secondary) }
            val width = exif?.imageWidth ?: asset.width
            val height = exif?.imageHeight ?: asset.height
            val picture = listOfNotNull(
                if (width != null && height != null) "%.1f MP · %d × %d".format(width.toLong() * height.toLong() / 1e6, width.toLong(), height.toLong()) else null,
                exif?.fileSize?.let { Formatter.formatShortFileSize(context, it.toLong()) },
            ).joinToString(" · ")
            if (picture.isNotEmpty()) Label(picture, Type.footnote, palette.secondary)
            val shot = listOfNotNull(
                exif?.iso?.let { "ISO $it" },
                exif?.focalLength?.let { "%.0f mm".format(it) },
                exif?.fNumber?.let { "ƒ/%.1f".format(it) },
                exif?.exposureTime?.let { "$it s" },
            ).joinToString("   ")
            if (shot.isNotEmpty()) Label(shot, Type.footnote)
        }
        val place = listOfNotNull(exif?.city, exif?.state, exif?.country).joinToString(", ")
        val latitude = exif?.latitude
        val longitude = exif?.longitude
        if (place.isNotEmpty() || (latitude != null && longitude != null)) {
            Card {
                Label(place.ifEmpty { stringResource(R.string.location) }, Type.headline)
                if (latitude != null && longitude != null) {
                    Label("%.5f, %.5f".format(latitude, longitude), Type.footnote, palette.secondary)
                }
            }
        }
        val people = asset.people.filter { it.name.isNotBlank() }.joinToString(", ") { it.name }
        if (people.isNotEmpty()) {
            Card {
                Label(stringResource(R.string.people), Type.headline)
                Label(people, Type.footnote)
            }
        }
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Group { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content) }
}
