package com.saurabh.sdc

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

// Background helpers shared by both apps. The screens live in ParentApp.kt and ChildApp.kt.

internal fun normalizeInvitationCode(raw: String): String {
    val text = raw.trim()
    val fromUri = runCatching {
        if (text.contains("://")) {
            val uri = android.net.Uri.parse(text)
            uri.getQueryParameter("token")
                ?: uri.getQueryParameter("code")
                ?: uri.lastPathSegment
        } else null
    }.getOrNull()
    val candidate = fromUri ?: text.substringAfterLast(':', text)
    return candidate.trim().trim('"', '\'').filterNot { it.isWhitespace() }
}

internal object UsageAccess {
    fun hasAccess(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    }
    fun todayMinutes(context: Context): Int {
        check(hasAccess(context)) { "Enable Usage Access in Android Settings first." }
        val calendar = java.util.Calendar.getInstance()
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
        calendar.set(java.util.Calendar.MINUTE, 0)
        calendar.set(java.util.Calendar.SECOND, 0)
        calendar.set(java.util.Calendar.MILLISECOND, 0)
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val stats = manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, calendar.timeInMillis, System.currentTimeMillis())
        val total = stats?.sumOf { it.totalTimeInForeground } ?: 0L
        return (total / 60_000L).toInt().coerceIn(0, 1440)
    }
}


private const val DEVICE_STATUS_WORK = "sdc-device-status-sync"

/**
 * Sends only the registered phone's basic device metadata and battery percentage.
 * No location, camera, microphone, photos, or files are collected by this worker.
 */
internal object DeviceStatusSync {
    fun enable(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<DeviceStatusWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            DEVICE_STATUS_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun disable(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(DEVICE_STATUS_WORK)
    }
}

class DeviceStatusWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val deviceId = Store.deviceId ?: return Result.success()
        if (Store.access.isNullOrBlank()) return Result.success()
        return try {
            FamilyApi.heartbeat(deviceId, Perms.deviceInfo(applicationContext))
            Result.success()
        } catch (error: Exception) {
            if (error is Api.ApiError && error.code in 400..499) Result.failure()
            else Result.retry()
        }
    }
}

private const val DAILY_SCREEN_TIME_WORK = "sdc-daily-screen-time"

internal object DailyScreenTimeSync {
    fun enable(context: Context) {
        Store.dailyScreenTimeSync = true
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val work = WorkManager.getInstance(context)
        // Send the first consented daily aggregate immediately; don't make the user
        // wait for the first 24-hour periodic window.
        val immediate = OneTimeWorkRequestBuilder<DailyScreenTimeWorker>()
            .setConstraints(constraints)
            .build()
        work.enqueueUniqueWork(
            "${DAILY_SCREEN_TIME_WORK}-initial",
            ExistingWorkPolicy.REPLACE,
            immediate
        )
        // Refresh the daily aggregate periodically while sharing remains enabled.
        val request = PeriodicWorkRequestBuilder<DailyScreenTimeWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        work.enqueueUniquePeriodicWork(
            DAILY_SCREEN_TIME_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun disable(context: Context) {
        Store.dailyScreenTimeSync = false
        WorkManager.getInstance(context).apply {
            cancelUniqueWork(DAILY_SCREEN_TIME_WORK)
            cancelUniqueWork("${DAILY_SCREEN_TIME_WORK}-initial")
        }
    }
}

/**
 * Sends only a daily aggregate after the child explicitly enables the setting.
 * It does not collect app names, URLs, messages, or per-app activity.
 */
class DailyScreenTimeWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!Store.dailyScreenTimeSync) return Result.success()
        val deviceId = Store.deviceId ?: return Result.success()
        if (!UsageAccess.hasAccess(applicationContext)) return Result.success()

        return try {
            // Re-check the child's server-side choice before every upload.
            val consent = FamilyApi.screenTimeConsent(deviceId).optString("status")
            if (consent != "granted") {
                DailyScreenTimeSync.disable(applicationContext)
                return Result.success()
            }
            val links = FamilyApi.links().optJSONArray("child_links") ?: JSONArray()
            val hasActiveParent = (0 until links.length()).any {
                links.optJSONObject(it)?.optString("status") == "active"
            }
            if (!hasActiveParent) {
                DailyScreenTimeSync.disable(applicationContext)
                return Result.success()
            }

            val minutes = UsageAccess.todayMinutes(applicationContext)
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            FamilyApi.submitScreenTime(deviceId, date, minutes)
            Result.success()
        } catch (error: Exception) {
            if (error is Api.ApiError && error.code in 400..499) Result.failure()
            else Result.retry()
        }
    }
}

