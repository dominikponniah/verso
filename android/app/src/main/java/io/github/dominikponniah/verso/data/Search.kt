package io.github.dominikponniah.verso.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uniffi.verso_bridge.GalleryAsset
import uniffi.verso_bridge.GallerySearch
import uniffi.verso_bridge.TimelineAsset
import java.time.Duration
import java.time.OffsetDateTime

private const val PAGE = 100u

/** The search page's words and what was found, read a page at a time. */
class Search(private val library: Library) : Photos {
    var text by mutableStateOf("")
        private set

    /** By file name; otherwise by what is in the photos (smart search). */
    var byName by mutableStateOf(false)
        private set

    /** False where the server has smart search turned off, which leaves file names. */
    var smart by mutableStateOf(true)
        private set
    var searching by mutableStateOf(false)
        private set
    var searched by mutableStateOf(false)
        private set
    var failure by mutableStateOf<Throwable?>(null)
        private set

    private val found = mutableStateListOf<TimelineAsset>()
    private var next: GallerySearch? = null
    private var job: Job? = null

    init {
        library.scope.launch {
            try {
                if (!library.api.serverFeatures().smartSearch) {
                    smart = false
                    byName = true
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // The search itself will say what is wrong.
            }
        }
    }

    override val count: Int get() = found.size

    override fun asset(photo: Int): TimelineAsset? = found.getOrNull(photo)

    /** Near the end of what was found, the next page. */
    override fun ensure(photo: Int) {
        if (photo >= found.size - PAGE.toInt() / 3) more()
    }

    fun write(words: String) {
        if (words == text) return
        text = words
        start(wait = 500)
    }

    fun choose(name: Boolean) {
        if (name == byName) return
        byName = name
        start(wait = 0)
    }

    fun again() = start(wait = 0)

    private fun start(wait: Long) {
        job?.cancel()
        found.clear()
        next = null
        failure = null
        searched = false
        val words = text.trim()
        searching = words.isNotEmpty()
        if (words.isEmpty()) return
        val asked = GallerySearch(
            query = words.takeUnless { byName },
            originalFileName = words.takeIf { byName },
            description = null, ocr = null, personIds = null, tagIds = null, country = null, state = null, city = null,
            make = null, model = null, lensModel = null, takenAfter = null, takenBefore = null, kind = null,
            visibility = null, isFavorite = null, isNotInAlbum = null, rating = null, page = null, cursor = null,
            order = null,
            size = PAGE,
            withExif = true,
            withStacked = true,
        )
        job = library.scope.launch {
            delay(wait)
            read(asked)
        }
    }

    private fun more() {
        val asked = next ?: return
        next = null
        searching = true
        job = library.scope.launch { read(asked) }
    }

    private suspend fun read(asked: GallerySearch) {
        try {
            val page = library.api.search(asked, asked.query != null)
            found.addAll(page.assets.map(::row))
            val number = page.nextPage?.toUIntOrNull()
            next = if (number != null || page.nextCursor != null) asked.copy(page = number, cursor = page.nextCursor) else null
            searched = true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            failure = error
        }
        searching = false
    }
}

/** A search result as the grid and the viewer show photos. */
fun row(asset: GalleryAsset): TimelineAsset {
    val offset = runCatching {
        Duration.between(OffsetDateTime.parse(asset.fileCreatedAt), OffsetDateTime.parse(asset.localDateTime)).seconds / 3600.0
    }.getOrDefault(0.0)
    val width = asset.exif?.imageWidth?.toDouble() ?: asset.width?.toDouble()
    val height = asset.exif?.imageHeight?.toDouble() ?: asset.height?.toDouble()
    // The exif's size is the stored one; an orientation of 5 to 8 turns it a quarter.
    val turned = asset.exif?.imageWidth != null && (asset.exif?.orientation?.toIntOrNull() ?: 1) >= 5
    val ratio = if (width != null && height != null && width > 0 && height > 0) {
        if (turned) height / width else width / height
    } else {
        null
    }
    return TimelineAsset(
        id = asset.id,
        fileCreatedAt = asset.fileCreatedAt,
        localOffsetHours = offset,
        isTrashed = asset.isTrashed,
        visibility = asset.visibility,
        isImage = asset.kind == "IMAGE",
        ratio = ratio,
        thumbhash = asset.thumbhash,
        isFavorite = asset.isFavorite,
        durationMs = asset.durationMs,
        livePhotoVideoId = asset.livePhotoVideoId,
        ownerId = asset.ownerId,
        stackId = null,
        stackCount = null,
        latitude = asset.exif?.latitude,
        longitude = asset.exif?.longitude,
        city = asset.exif?.city,
        country = asset.exif?.country,
    )
}
