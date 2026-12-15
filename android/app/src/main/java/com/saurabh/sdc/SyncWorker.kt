package com.saurabh.sdc

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.WorkManager

/**
 * Legacy worker retained only for binary/source compatibility.
 *
 * Gallery-wide MediaStore enumeration and background upload are intentionally
 * disabled. The app's supported sharing flow uses Android's system document
 * picker and uploads only the exact URI selected by the user in FamilyApps.kt.
 * Do not reintroduce MediaStore queries or automatic gallery scans here.
 */
class SyncWorker(
    private val ctx: Context,
    params: WorkerParameters
) : CoroutineWorker(ctx, params) {
    companion object {
        const val NAME = "sdc-sync"

        @Deprecated("Use the explicit system file picker flow in FamilyApps")
        fun pending(c: Context): List<MediaItem> = emptyList()

        @Deprecated("Background gallery sync is disabled; use explicit file selection")
        fun enqueue(c: Context) {
            WorkManager.getInstance(c).cancelUniqueWork(NAME)
        }

        fun cancel(c: Context) {
            WorkManager.getInstance(c).cancelUniqueWork(NAME)
        }
    }

    override suspend fun doWork(): Result {
        // No implicit access to photos/videos. Selected-file uploads are handled
        // directly by the foreground UI after the user chooses a file.
        return Result.success()
    }
}

/** Kept temporarily for source compatibility with any older references. */
@Deprecated("Gallery-wide MediaStore sync has been removed")
class MediaItem(
    val id: Long,
    val name: String,
    val mime: String,
    val size: Long
)
