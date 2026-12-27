package io.github.dominikponniah.verso.upload

import android.content.Context
import android.provider.MediaStore
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.time.Duration

private const val WATCH = "upload-watch"
private const val PERIODIC = "upload-periodic"

/**
 * When uploading starts on its own: as the media store changes, every hour for what that missed, and as the app opens.
 * Each only asks for the one upload ([UploadWorker]); what it may use of the network and power is its own.
 */
object AutoUpload {
    /** Set up or take down the triggers as the settings say, and look for new photos now. */
    fun apply(context: Context) {
        val work = WorkManager.getInstance(context)
        if (!UploadSettings(context).automatic) {
            // The triggers only: an upload started by hand goes on.
            listOf(WATCH, PERIODIC).forEach(work::cancelUniqueWork)
            return
        }
        work.enqueueUniquePeriodicWork(
            PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UploadTrigger>(Duration.ofHours(1)).build(),
        )
        watch(context, ExistingWorkPolicy.KEEP)
        UploadWorker.start(context, byHand = false)
    }

    /** A content trigger fires once, so each run asks for the next. */
    fun watch(context: Context, policy: ExistingWorkPolicy) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
            .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
            .addContentUriTrigger(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)
            .setTriggerContentUpdateDelay(Duration.ofSeconds(10))
            .setTriggerContentMaxDelay(Duration.ofMinutes(2))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(WATCH, policy, OneTimeWorkRequestBuilder<MediaWatch>().setConstraints(constraints).build())
    }

    fun cancel(context: Context) {
        val work = WorkManager.getInstance(context)
        listOf(WATCH, PERIODIC, UploadWorker.NAME).forEach(work::cancelUniqueWork)
    }
}

class UploadTrigger(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        if (UploadSettings(applicationContext).automatic) UploadWorker.start(applicationContext, byHand = false)
        return Result.success()
    }
}

class MediaWatch(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        if (UploadSettings(applicationContext).automatic) {
            UploadWorker.start(applicationContext, byHand = false)
            AutoUpload.watch(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        }
        return Result.success()
    }
}
