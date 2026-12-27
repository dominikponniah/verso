package io.github.dominikponniah.verso.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import okio.Path.Companion.toOkioPath
import uniffi.verso_bridge.ApiConnection
import uniffi.verso_bridge.GalleryAssetChanges
import uniffi.verso_bridge.TimelineAsset
import uniffi.verso_bridge.TimelineSettings
import uniffi.verso_bridge.TimelineSource

const val COLUMNS = 3

/** One signed-in account: the connection, the pictures, the library's timeline and what has been made a favourite. */
class Library(context: Context, val account: Account) {
    val api = ApiConnection(account.server, account.credential, null)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val requests = Semaphore(3)

    private val thumbnailDirectory = context.cacheDir.resolve("thumbnails")
    val images: ImageLoader = ImageLoader.Builder(context)
        .components {
            add(ThumbnailKeyer())
            add(ThumbnailFetcher.Factory(api))
        }
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
        .diskCache { DiskCache.Builder().directory(thumbnailDirectory.toOkioPath()).maxSizeBytes(512L * 1024 * 1024).build() }
        .build()

    val timeline = Timeline(this, TimelineSource.LibraryStacked, oldestFirst = true)

    /** The account's id, once the server has said; an API key may not be allowed to ask. */
    var userId by mutableStateOf<String?>(null)
        private set

    /** What was set here, over what the lists read before say. */
    private val favorites = mutableStateMapOf<String, Boolean>()

    init {
        timeline.refresh()
        scope.launch {
            try {
                userId = api.me().id
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Without it every photo offers the heart, and the server says no where it must.
            }
        }
    }

    fun isFavorite(asset: TimelineAsset): Boolean = favorites[asset.id] ?: asset.isFavorite

    /** Only the owner of a photo can make it a favourite. */
    fun canFavorite(asset: TimelineAsset): Boolean = userId == null || asset.ownerId == null || asset.ownerId == userId

    /** Sets or clears the favourite, shown at once and taken back if the server refuses. */
    fun setFavorite(asset: TimelineAsset, favorite: Boolean, failed: (Throwable) -> Unit) {
        val before = isFavorite(asset)
        favorites[asset.id] = favorite
        // In the library's scope, so that leaving the photo does not undo the call.
        scope.launch {
            try {
                api.updateAssets(listOf(asset.id), GalleryAssetChanges(
                    favorite = favorite, visibility = null, dateTimeOriginal = null, dateTimeRelative = null, timeZone = null,
                    latitude = null, longitude = null, description = null, rating = null, clearRating = false,
                ))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                favorites[asset.id] = before
                failed(error)
            }
        }
    }

    /** Signing out takes the pictures with it. */
    fun forget() {
        images.memoryCache?.clear()
        images.diskCache?.clear()
        close()
    }

    fun close() {
        scope.cancel()
        images.shutdown()
    }
}
