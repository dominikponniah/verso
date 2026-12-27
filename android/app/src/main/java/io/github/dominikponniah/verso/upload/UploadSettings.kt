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

    var wifiOnly: Boolean
        get() = preferences.getBoolean("wifi_only", true)
        set(value) = preferences.edit().putBoolean("wifi_only", value).apply()

    fun chosen(all: List<MediaFolder>): Set<String> = folders ?: all.filter { it.isCamera }.map { it.id }.toSet()
}

/**
 * The files the server is known to have, so that they are read once only, and one deleted on the server is not sent
 * again. It belongs to the account signed in.
 */
class Ledger(context: Context) {
    private val file = File(context.filesDir, "uploaded")
    private val keys = if (file.exists()) file.readLines().toHashSet() else HashSet()

    operator fun contains(key: String) = key in keys

    fun add(key: String) {
        if (keys.add(key)) file.appendText("$key\n")
    }

    companion object {
        /** Signing out stops the upload and forgets what was sent. */
        fun forget(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UploadWorker.NAME)
            File(context.filesDir, "uploaded").delete()
            context.getSharedPreferences("upload", Context.MODE_PRIVATE).edit().clear().apply()
        }
    }
}
