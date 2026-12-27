package io.github.dominikponniah.verso.data

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.Options
import okio.Buffer
import uniffi.verso_bridge.ApiConnection

/** An Asset's picture as the image loader is asked for it: the small thumbnail, or the larger preview. */
data class Thumbnail(val id: String, val preview: Boolean = false) {
    val key get() = if (preview) "$id-preview" else id
}

class ThumbnailKeyer : Keyer<Thumbnail> {
    override fun key(data: Thumbnail, options: Options) = data.key
}

/** Pictures come through the bridge, and are kept in the loader's disk cache. */
class ThumbnailFetcher(
    private val data: Thumbnail,
    private val options: Options,
    private val loader: ImageLoader,
    private val api: ApiConnection,
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val cache = loader.diskCache
        cache?.openSnapshot(data.key)?.let { snapshot ->
            return SourceFetchResult(
                ImageSource(snapshot.data, cache.fileSystem, closeable = snapshot), mimeType = null, DataSource.DISK,
            )
        }
        val bytes = api.assetThumbnail(data.id, data.preview)
        cache?.openEditor(data.key)?.let { editor ->
            try {
                cache.fileSystem.write(editor.data) { write(bytes) }
                editor.commit()
            } catch (error: java.io.IOException) {
                editor.abort()
            }
        }
        return SourceFetchResult(ImageSource(Buffer().write(bytes), options.fileSystem), mimeType = null, DataSource.NETWORK)
    }

    class Factory(private val api: ApiConnection) : Fetcher.Factory<Thumbnail> {
        override fun create(data: Thumbnail, options: Options, imageLoader: ImageLoader) =
            ThumbnailFetcher(data, options, imageLoader, api)
    }
}
