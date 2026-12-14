package com.saurabh.sdc
import android.content.ContentUris
import android.content.Context
import android.content.pm.ServiceInfo
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.work.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
class MediaItem(val id: Long, val name: String, val mime: String, val size: Long)
/** Uploads only what MediaStore exposes under the user's current permission, only while a user-started job is running. */
class SyncWorker(private val ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    companion object {
        const val NAME = "sdc-sync"
        fun pending(c: Context): List<MediaItem> {
            val done = Store.uploaded; val out = ArrayList<MediaItem>()
            val q = "(${MediaStore.Files.FileColumns.MEDIA_TYPE}=${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE} OR ${MediaStore.Files.FileColumns.MEDIA_TYPE}=${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})"
            c.contentResolver.query(MediaStore.Files.getContentUri("external"), arrayOf("_id", "_display_name", "mime_type", "_size"), q, null, "date_added DESC")?.use { cur ->
                while (cur.moveToNext() && out.size < 500) { val id = cur.getLong(0); if (id.toString() !in done) out.add(MediaItem(id, cur.getString(1) ?: "file", cur.getString(2) ?: "application/octet-stream", cur.getLong(3))) }
            }
            return out
        }
        fun enqueue(c: Context) = WorkManager.getInstance(c).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<SyncWorker>().build())
        fun cancel(c: Context) { WorkManager.getInstance(c).cancelUniqueWork(NAME) }
    }
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val n = NotificationCompat.Builder(ctx, SdcApp.CH_SYNC).setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle("SDC is syncing the media you chose").setOngoing(true).build()
        return ForegroundInfo(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }
    override suspend fun doWork(): Result {
        val dev = Store.deviceId ?: return Result.failure(); val job = Store.jobId ?: return Result.failure()
        runCatching { setForeground(getForegroundInfo()) }
        val items = pending(ctx); var done = 0
        for (m in items) {
            if (isStopped) return Result.success()
            if (Perms.status(ctx, "media") == "denied") { runCatching { Api.patchJob(job, "cancelled") }; return Result.success() }  // revoked: stop immediately
            val a = try { Api.authorize(dev, m.name, m.mime, m.size) } catch (e: Api.ApiError) {
                if (e.code == 409 || e.code == 403 || e.code == 404) return Result.success()   // paused, stopped or permission revoked
                if (e.code == 413 || e.code == 415) continue else return Result.retry() }
            val uri = ContentUris.withAppendedId(MediaStore.Files.getContentUri("external"), m.id)
            val body = object : RequestBody() {
                override fun contentType() = m.mime.toMediaTypeOrNull(); override fun contentLength() = m.size
                override fun writeTo(sink: BufferedSink) { ctx.contentResolver.openInputStream(uri)!!.use { sink.writeAll(it.source()) } }
            }
            // NOTE: raw-body PUT to the signed upload URL; verify against your Supabase project (see ANDROID_GUIDE.md).
            val ok = Api.http.newCall(Request.Builder().url(a.getString("upload_url")).put(body).header("x-upsert", "false").build()).execute().use { it.isSuccessful }
            if (!ok) continue
            Api.complete(a.getString("media_id")); Store.uploaded = Store.uploaded + m.id.toString(); done++
            setProgress(workDataOf("done" to done, "total" to items.size))
        }
        runCatching { Api.patchJob(job, "completed") }
        return Result.success()
    }
}
