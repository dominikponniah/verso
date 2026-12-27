package io.github.dominikponniah.verso.upload

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.InputStream
import java.time.Instant

/** A photo or video on the phone, as the media store has it. */
class MediaItem(
    val id: Long,
    val isVideo: Boolean,
    val name: String,
    val size: Long,
    val taken: Instant,
    val modified: Instant,
    val folder: String,
    val folderName: String,
    val path: String,
) {
    /** Changes when the file does, so that an edited photo is looked at again. */
    val key get() = "$id $size ${modified.epochSecond}"

    private val uri: Uri
        get() = ContentUris.withAppendedId(
            if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id,
        )

    /**
     * The file as it is, with where it was taken. Android hands out a copy without that unless asked for the original,
     * which must never reach the server.
     */
    fun open(context: Context): InputStream {
        val original = try {
            MediaStore.setRequireOriginal(uri)
        } catch (error: UnsupportedOperationException) {
            if (!isVideo) throw error
            uri
        }
        return context.contentResolver.openInputStream(original) ?: throw java.io.IOException("The file cannot be opened")
    }
}

class MediaFolder(val id: String, val name: String, val count: Int, val isCamera: Boolean)

object Media {
    /** What to ask the person for. */
    val permissions: Array<String> = buildList {
        if (Build.VERSION.SDK_INT >= 33) {
            add(Manifest.permission.READ_MEDIA_IMAGES)
            add(Manifest.permission.READ_MEDIA_VIDEO)
            add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        if (Build.VERSION.SDK_INT >= 34) add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        add(Manifest.permission.ACCESS_MEDIA_LOCATION)
    }.toTypedArray()

    private fun granted(context: Context, permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    enum class Access { None, Some, All }

    /** How much may be read. Without the right to the places in photos, nothing: see [MediaItem.open]. */
    fun access(context: Context): Access {
        if (!granted(context, Manifest.permission.ACCESS_MEDIA_LOCATION)) return Access.None
        if (Build.VERSION.SDK_INT < 33) {
            return if (granted(context, Manifest.permission.READ_EXTERNAL_STORAGE)) Access.All else Access.None
        }
        if (granted(context, Manifest.permission.READ_MEDIA_IMAGES) && granted(context, Manifest.permission.READ_MEDIA_VIDEO)) {
            return Access.All
        }
        val chosen = Build.VERSION.SDK_INT >= 34 && granted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        return if (chosen) Access.Some else Access.None
    }

    /** Every finished photo and video, the newest first; pending and trashed ones are left out by the media store. */
    fun items(context: Context): List<MediaItem> {
        val columns = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_TAKEN,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.BUCKET_ID,
            MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME,
            MediaStore.Files.FileColumns.RELATIVE_PATH,
        )
        val image = MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE
        val video = MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
        val found = ArrayList<MediaItem>()
        context.contentResolver.query(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), columns,
            "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN ($image, $video)", null,
            "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC",
        )?.use { rows ->
            while (rows.moveToNext()) {
                val size = rows.getLong(3)
                val name = rows.getString(2) ?: continue
                if (size <= 0) continue
                val modified = Instant.ofEpochSecond(rows.getLong(5))
                val taken = rows.getLong(4).takeIf { it > 0 }?.let(Instant::ofEpochMilli) ?: modified
                found.add(
                    MediaItem(
                        id = rows.getLong(0), isVideo = rows.getInt(1) == video, name = name, size = size, taken = taken,
                        modified = modified, folder = rows.getString(6) ?: "", folderName = rows.getString(7) ?: "",
                        path = rows.getString(8) ?: "",
                    ),
                )
            }
        }
        return found
    }

    /** The folders holding photos or videos, the camera's first. */
    fun folders(items: List<MediaItem>): List<MediaFolder> = items.groupBy { it.folder }
        .map { (id, members) ->
            val first = members.first()
            MediaFolder(id, first.folderName, members.size, first.path.equals("DCIM/Camera/", ignoreCase = true))
        }
        .sortedWith(compareByDescending<MediaFolder> { it.isCamera }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
}
