package io.github.dominikponniah.verso.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.dominikponniah.verso.R
import io.github.dominikponniah.verso.data.Account
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.verso_bridge.ApiConnection
import uniffi.verso_bridge.TimelineSettings
import uniffi.verso_bridge.TimelineSource

private sealed interface Home {
    data object Loading : Home
    class Failed(val message: String) : Home
    class Loaded(val count: Int, val version: String, val newest: ImageBitmap?) : Home
}

/** Checkpoint B: the sign-in proven by the library's count and its newest photo's preview, all through the bridge. */
@Composable
fun HomeScreen(account: Account, onSignOut: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    val resources = LocalResources.current
    val state by produceState<Home>(Home.Loading, account, attempt) {
        value = Home.Loading
        value = try {
            ApiConnection(account.server, account.credential, null).use { api ->
                val settings = TimelineSettings(
                    favoritesOnly = false, oldestFirst = false, byDateAdded = false, stacked = true, coordinates = false,
                )
                val months = api.timelineMonths(TimelineSource.LibraryStacked, settings)
                val newest = months.firstOrNull()?.let {
                    api.timelineMonth(TimelineSource.LibraryStacked, settings, it.bucket).firstOrNull()
                }
                val picture = newest?.let {
                    val bytes = api.assetThumbnail(it.id, true)
                    withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
                }
                val version = api.serverVersion()
                Home.Loaded(months.sumOf { it.count.toInt() }, "${version.major}.${version.minor}.${version.patch}", picture)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Home.Failed(resources.describe(error))
        }
    }
    val palette = LocalPalette.current
    Column(
        Modifier.fillMaxSize().background(palette.background).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Label(stringResource(R.string.library), Type.largeTitle)
        when (val current = state) {
            Home.Loading -> Label(stringResource(R.string.loading), color = palette.secondary)
            is Home.Failed -> {
                Label(current.message, color = palette.destructive)
                TextButton(stringResource(R.string.retry)) { attempt++ }
            }
            is Home.Loaded -> {
                current.newest?.let {
                    Image(
                        it, contentDescription = null, contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().aspectRatio(it.width.toFloat() / it.height).clip(RoundedCornerShape(12.dp)),
                    )
                } ?: Label(stringResource(R.string.empty_library), color = palette.secondary)
                Label(pluralStringResource(R.plurals.items, current.count, current.count))
                Label(stringResource(R.string.server_version, current.version), Type.footnote, palette.secondary)
            }
        }
        TextButton(stringResource(R.string.sign_out), palette.destructive, onSignOut)
        Label(stringResource(R.string.unofficial), Type.footnote, palette.secondary)
    }
}
