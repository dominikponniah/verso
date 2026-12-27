package io.github.dominikponniah.verso.upload

import android.content.Context
import androidx.work.WorkManager
import java.io.File

/** What the person chose for uploads. */
class UploadSettings(context: Context) {
    private val preferences = context.getSharedPreferences("upload", Context.MODE_PRIVATE)

    /** The chosen folders; null until chosen, which means the camera's. */
    var folders: Set<String>?
        get() = preferences.getStringSet("folders", null)
        set(value) = preferences.edit().putStringSet("folders", value).apply()

    /** New photos and videos go on their own. */
    var automatic: Boolean
        get() = preferences.getBoolean("automatic", false)
        set(value) = preferences.edit().putBoolean("automatic", value).apply()

    var cellularPhotos: Boolean
        get() = preferences.getBoolean("cellular_photos", false)
        set(value) = preferences.edit().putBoolean("cellular_photos", value).apply()

    var cellularVideos: Boolean
        get() = preferences.getBoolean("cellular_videos", false)
        set(value) = preferences.edit().putBoolean("cellular_videos", value).apply()

    /** For uploading on its own; an upload started by hand runs either way. */
    var chargingOnly: Boolean
        get() = preferences.getBoolean("charging_only", false)
        set(value) = preferences.edit().putBoolean("charging_only", value).apply()

    /** Each folder's photos go into an album of its name. */
    var folderAlbums: Boolean
        get() = preferences.getBoolean("folder_albums", false)
        set(value) = preferences.edit().putBoolean("folder_albums", value).apply()

    /** The album made or found for a folder's name. */
    fun album(folderName: String): String? = preferences.getString("album $folderName", null)

    fun setAlbum(folderName: String, id: String) = preferences.edit().putString("album $folderName", id).apply()

    fun chosen(all: List<MediaFolder>): Set<String> = folders ?: all.filter { it.isCamera }.map { it.id }.toSet()
}

/**
 * The files the server is known to have, with the Asset holding each, so that they are read once only, and one deleted
 * on the server is not sent again; and those already put into their folder's album, so that one taken out stays out.
 * It belongs to the account signed in.
 */
class Ledger(context: Context) {
    private val file = File(context.filesDir, "uploaded")
    private val albumFile = File(context.filesDir, "albumed")

    /** By file key; no id where the server did not name one. A later line stands for an earlier one. */
    private val assets = HashMap<String, String?>()
    private val albumed = if (albumFile.exists()) albumFile.readLines().toHashSet() else HashSet()

    init {
        if (file.exists()) {
            file.forEachLine { line -> assets[line.substringBefore('\t')] = line.substringAfter('\t', "").ifEmpty { null } }
        }
    }

    operator fun contains(key: String) = key in assets

    fun asset(key: String): String? = assets[key]

    fun add(key: String, asset: String?) {
        assets[key] = asset
        file.appendText(if (asset == null) "$key\n" else "$key\t$asset\n")
    }

    fun isAlbumed(key: String) = key in albumed

    fun markAlbumed(keys: List<String>) {
        val new = keys.filter(albumed::add)
        if (new.isNotEmpty()) albumFile.appendText(new.joinToString("") { "$it\n" })
    }

    companion object {
        /** Signing out stops the upload and forgets what was sent. */
        fun forget(context: Context) {
            AutoUpload.cancel(context)
            File(context.filesDir, "uploaded").delete()
            File(context.filesDir, "albumed").delete()
            context.getSharedPreferences("upload", Context.MODE_PRIVATE).edit().clear().apply()
        }
    }
}
