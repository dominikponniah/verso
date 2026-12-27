package io.github.dominikponniah.verso.upload

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.composables.icons.lucide.R as Lucide
import io.github.dominikponniah.verso.R
import io.github.dominikponniah.verso.data.AccountStore
import io.github.dominikponniah.verso.ui.describe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import uniffi.verso_bridge.ApiConnection
import uniffi.verso_bridge.BridgeException
import java.io.File
import java.io.IOException
import java.security.MessageDigest

private const val BATCH = 20
private const val FAILURES_IN_A_ROW = 3
private const val PER_FILE = 2 * 60 * 60 * 1000L
private const val CHANNEL = "upload"

/** Where an upload stands. */
data class UploadProgress(val total: Int, val done: Int, val sent: Int, val failed: Int, val error: String?) {
    fun data(): Data = workDataOf("total" to total, "done" to done, "sent" to sent, "failed" to failed, "error" to error)

    companion object {
        fun from(data: Data) = UploadProgress(
            data.getInt("total", 0), data.getInt("done", 0), data.getInt("sent", 0), data.getInt("failed", 0),
            data.getString("error"),
        )
    }
}

/**
 * Sends the chosen folders' photos and videos the server does not have. It only adds: nothing is changed or deleted,
 * on the phone or on the server.
 */
class UploadWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    private var total = 0
    private var done = 0
    private var sent = 0
    private var failed = 0
    private var inARow = 0
    private var lastError: String? = null
    private var stop = false
    private var albumsRefused = false

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val account = AccountStore(applicationContext).load() ?: return@withContext Result.failure()
        if (Media.access(applicationContext) == Media.Access.None) return@withContext Result.failure()
        // Without the right to run in the foreground, the upload still runs as long as the system lets it.
        runCatching { setForeground(getForegroundInfo()) }

        val settings = UploadSettings(applicationContext)
        val ledger = Ledger(applicationContext)
        val tried = HashSet<String>()

        val temporary = File(applicationContext.cacheDir, "upload").apply { deleteRecursively(); mkdirs() }
        val api = ApiConnection(account.server, account.credential, null)
        val albums = FolderAlbums(api, settings, ledger)
        try {
            // Again until a look finds nothing new: photos are taken while others go.
            while (!stop) {
                val all = Media.items(applicationContext)
                val chosen = settings.chosen(Media.folders(all))
                val items = all.filter { it.folder in chosen }
                val open = items.filter { it.key !in ledger && it.key !in tried && allowed(it, settings) }
                total = items.size
                done = items.count { it.key in ledger }
                report()
                if (settings.folderAlbums) {
                    identify(api, items, ledger)
                    if (!stop) file(albums, items)
                }
                if (open.isEmpty() || stop) break
                for (batch in open.chunked(BATCH)) {
                    batch.forEach { tried.add(it.key) }
                    upload(api, batch.filter { allowed(it, settings) }, ledger, temporary)
                    if (settings.folderAlbums && !stop) file(albums, batch)
                    if (stop) break
                }
            }
        } finally {
            temporary.deleteRecursively()
            api.destroy()
        }
        val output = UploadProgress(total, done, sent, failed, lastError).data()
        if (stop) Result.failure(output) else Result.success(output)
    }

    /** Whether the network in use may carry this file: on a metered one, only what the settings let through. */
    private fun allowed(item: MediaItem, settings: UploadSettings): Boolean {
        val network = applicationContext.getSystemService(ConnectivityManager::class.java)
        if (!network.isActiveNetworkMetered) return true
        return if (item.isVideo) settings.cellularVideos else settings.cellularPhotos
    }

    private suspend fun upload(api: ApiConnection, batch: List<MediaItem>, ledger: Ledger, temporary: File) {
        val checksums = batch.mapNotNull { item -> attempt(server = false) { item to checksum(item) } }
        if (checksums.isEmpty()) return
        val there = attempt { api.uploadCheck(checksums.map { it.second }) } ?: return
        for ((place, pair) in checksums.withIndex()) {
            if (stop) return
            val item = pair.first
            val check = there[place]
            val known = if (check.wanted) attempt { send(api, item, temporary) } else Sent(check.assetId)
            if (known != null) {
                ledger.add(item.key, known.asset)
                done++
            }
            report()
        }
    }

    /**
     * One step of the upload: a failure is counted, and the next file has its turn. Only what involves the server
     * counts towards stopping: a file that cannot be read says nothing about the next.
     */
    private suspend fun <T> attempt(server: Boolean = true, work: suspend () -> T): T? {
        currentCoroutineContext().ensureActive()
        return try {
            work().also { if (server) inARow = 0 }
        } catch (error: kotlinx.coroutines.TimeoutCancellationException) {
            note(error, server)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            note(error, server)
        }
    }

    /** Filing into albums. An account or key that may not touch albums still uploads. */
    private suspend fun file(albums: FolderAlbums, items: List<MediaItem>) {
        if (albumsRefused) return
        attempt {
            try {
                albums.file(items)
            } catch (error: BridgeException.NotPermitted) {
                albumsRefused = true
                failed++
                lastError = applicationContext.resources.describe(error)
            }
        }
    }

    private fun note(error: Exception, server: Boolean): Nothing? {
        failed++
        if (server) inARow++
        // What the next file would meet as well ends the run at once: signed out, no right to upload, the server full.
        val hopeless = error is BridgeException.NotAuthenticated || error is BridgeException.NotPermitted ||
            error is BridgeException.UntrustedCertificate || (error is BridgeException.Refused && error.status.toInt() == 507)
        if (hopeless || inARow >= FAILURES_IN_A_ROW) stop = true
        lastError = applicationContext.resources.describe(error)
        return null
    }

    private suspend fun checksum(item: MediaItem): String {
        val digest = MessageDigest.getInstance("SHA-1")
        item.open(applicationContext).use { stream ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = stream.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Ask for the Assets of files known to be on the server without one noted, for their albums. One no longer there is
     * not sent again, and one without an Asset to name is not asked about twice.
     */
    private suspend fun identify(api: ApiConnection, items: List<MediaItem>, ledger: Ledger) {
        val unknown = items.filter { it.key in ledger && ledger.asset(it.key) == null && !ledger.isAlbumed(it.key) }
        for (batch in unknown.chunked(BATCH)) {
            if (stop) return
            val checksums = batch.mapNotNull { item -> attempt(server = false) { item to checksum(item) } }
            if (checksums.isEmpty()) continue
            val there = attempt { api.uploadCheck(checksums.map { it.second }) } ?: continue
            for ((place, pair) in checksums.withIndex()) {
                val asset = there[place].assetId
                if (asset != null) ledger.add(pair.first.key, asset) else ledger.markAlbumed(listOf(pair.first.key))
            }
        }
    }

    /** A file the server now has, and the Asset holding it, if it named one. */
    private class Sent(val asset: String?)

    /** The core uploads a file by its path, so the original is copied into the app's cache for the time of it. */
    private suspend fun send(api: ApiConnection, item: MediaItem, directory: File): Sent {
        if (directory.usableSpace < item.size + 200L * 1024 * 1024) throw IOException("Not enough free space to copy ${item.name}")
        val copy = File(directory, "original")
        try {
            item.open(applicationContext).use { source -> copy.outputStream().use { source.copyTo(it, 256 * 1024) } }
            if (copy.length() != item.size) throw IOException("${item.name} changed while it was read")
            val uploaded = withTimeout(PER_FILE) { api.uploadOriginal(copy.path, item.name, item.taken, item.modified) }
            if (uploaded.new) sent++
            return Sent(uploaded.assetId)
        } finally {
            copy.delete()
        }
    }

    private suspend fun report() {
        setProgress(UploadProgress(total, done, sent, failed, lastError).data())
        runCatching { setForeground(getForegroundInfo()) }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, applicationContext.getString(R.string.upload), NotificationManager.IMPORTANCE_LOW),
        )
        val notification = Notification.Builder(applicationContext, CHANNEL)
            .setSmallIcon(Lucide.drawable.lucide_ic_images)
            .setContentTitle(applicationContext.getString(R.string.uploading))
            .setContentText(applicationContext.getString(R.string.upload_progress, done, total))
            .setProgress(total, done, total == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        return ForegroundInfo(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    companion object {
        const val NAME = "upload"

        /**
         * Ask for an upload. One runs at a time; by hand it takes the place of one still waiting, and does not wait for
         * the charger.
         */
        fun start(context: Context, byHand: Boolean) {
            val settings = UploadSettings(context)
            val cellular = settings.cellularPhotos || settings.cellularVideos
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (cellular) NetworkType.CONNECTED else NetworkType.UNMETERED)
                .setRequiresCharging(!byHand && settings.chargingOnly)
                .build()
            val request = OneTimeWorkRequestBuilder<UploadWorker>().setConstraints(constraints).build()
            val policy = if (byHand) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, policy, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
