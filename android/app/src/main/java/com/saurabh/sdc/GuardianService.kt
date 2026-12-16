package com.saurabh.sdc

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * SDC Child Guardian protection service.
 *
 * Always shows a persistent notification while it runs (Google Play monitoring-app rule),
 * enforces the parent's rules (blocked apps, daily limit, bedtime), runs parent commands
 * (lock, ring, sync) and reports per-app usage, installed apps, location and protection status.
 * It never reads messages, keystrokes, screen contents, camera or microphone.
 */
class GuardianService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loop: Job? = null
    private var player: MediaPlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground()
        if (loop?.isActive != true) loop = scope.launch { runLoop() }
        if (intent?.action == ACTION_SYNC_NOW) scope.launch { runCatching { report(force = true) } }
        return START_STICKY
    }

    private fun startInForeground() {
        val strict = Guardian.isStrict()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "SDC Child Guardian protection", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shown at all times while your parent's SDC rules are active."
        })
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle(if (strict) "SDC Child Guardian is active" else "SDC Child Guardian is connected")
            .setContentText(if (strict) "Your parent can see app usage, installed apps and location, and set limits." else "Strict mode is off. Nothing is being monitored right now.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (strict) "Your parent can see which apps you use and for how long, your installed apps and your location, and can block apps, set limits and bedtime, lock or ring this phone. Tap to see everything that is shared." else "Strict mode is off. SDC is waiting for your parent's rules and is not sending app usage or location."))
            .setOngoing(true).setContentIntent(open).setCategory(NotificationCompat.CATEGORY_STATUS).build()
        var type = 0
        if (Build.VERSION.SDK_INT >= 34) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        if (Build.VERSION.SDK_INT >= 29 && Guardian.hasLocation(this)) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, n, type)
        } catch (e: Exception) {
            // Location type may be refused when started from the background; keep protection running without it.
            val fallback = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, n, fallback)
        }
    }

    private suspend fun runLoop() {
        running = true
        var tick = 0L
        var usedMinutes = Guardian.todayUsage(this).sumOf { it.minutes }
        while (currentCoroutineContext().isActive) {
            if (Store.access.isNullOrBlank() || Store.deviceId == null) { delay(30_000); continue }
            // Every 60 s: refresh rules and run commands.  Every 5 min: send report.
            if (tick % 30L == 0L) {
                runCatching { syncPolicyAndCommands() }
                usedMinutes = Guardian.todayUsage(this).sumOf { it.minutes }
                runCatching { checkTamper() }
            }
            if (tick % 150L == 0L) runCatching { report(force = false) }
            runCatching { enforce(usedMinutes) }
            tick++
            delay(2_000)
        }
    }

    private fun enforce(usedMinutes: Int) {
        val policy = Guardian.cachedPolicy()
        if (!policy.strict) return
        val pkg = Guardian.foregroundPackage(this) ?: return
        val reason = Guardian.blockReason(this, policy, pkg, usedMinutes) ?: return
        if (BlockActivity.visible) return
        startActivity(Intent(this, BlockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            .putExtra(BlockActivity.EXTRA_REASON, reason).putExtra(BlockActivity.EXTRA_PACKAGE, pkg)
            .putExtra(BlockActivity.EXTRA_LABEL, Guardian.label(this, pkg)))
    }

    private fun syncPolicyAndCommands() {
        val deviceId = Store.deviceId ?: return
        val result = FamilyApi.myGuardianPolicy(deviceId, Guardian.today())
        val policyJson = result.optJSONObject("policy") ?: JSONObject()
        val wasStrict = Guardian.isStrict()
        Store.guardianPolicy = policyJson.toString()
        val policy = GuardianPolicy.from(policyJson)
        if (wasStrict != policy.strict) startInForeground()
        Guardian.applyDeviceOwner(this, policy)
        val commands = result.optJSONArray("commands") ?: JSONArray()
        for (i in 0 until commands.length()) {
            val cmd = commands.optJSONObject(i) ?: continue
            val id = cmd.optString("id")
            val (done, note) = when (cmd.optString("type")) {
                "lock" -> if (Guardian.lockNow(this)) true to "Phone locked" else false to "Device admin is not enabled on the child phone"
                "ring" -> ring()
                "sync_now" -> runCatching { report(force = true) }.fold({ true to "Report sent" }, { false to (it.message ?: "Report failed") })
                else -> false to "Unknown command"
            }
            runCatching { FamilyApi.ackGuardianCommand(id, done, note) }
        }
    }

    private fun ring(): Pair<Boolean, String> = runCatching {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        player?.release()
        player = MediaPlayer().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            setDataSource(this@GuardianService, uri); isLooping = true; prepare(); start()
        }
        scope.launch { delay(30_000); player?.runCatching { stop(); release() }; player = null }
        true to "Ringing for 30 seconds"
    }.getOrElse { false to (it.message ?: "Could not ring") }

    private fun report(force: Boolean) {
        val deviceId = Store.deviceId ?: return
        val policy = Guardian.cachedPolicy()
        if (!policy.strict) return
        val apps = Guardian.todayUsage(this)
        val body = JSONObject().put("device_id", deviceId).put("report_date", Guardian.today())
            .put("total_minutes", apps.sumOf { it.minutes }.coerceIn(0, 1440))
            .put("apps", JSONArray().apply { apps.take(300).forEach { put(JSONObject().put("package", it.pkg).put("label", it.label.take(80)).put("minutes", it.minutes)) } })
            .put("protection", Guardian.protection(this, true))
        val now = System.currentTimeMillis()
        if (force || now - Store.guardianInstalledAt > 6 * 3600_000L) {
            body.put("installed", Guardian.installedApps(this)); Store.guardianInstalledAt = now
        }
        if (policy.locationEnabled) Guardian.lastLocation(this)?.let { loc ->
            body.put("location", JSONObject().put("latitude", loc.latitude).put("longitude", loc.longitude)
                .put("accuracy_m", loc.accuracy.toDouble()).put("at", Instant.ofEpochMilli(loc.time).toString()))
        }
        FamilyApi.guardianReport(body)
        runCatching { FamilyApi.heartbeat(deviceId, Perms.deviceInfo(this)) }
    }

    /** Tells the parent when a protection the child set up is switched off. */
    private fun checkTamper() {
        if (!Guardian.isStrict()) return
        val now = Guardian.protection(this, true)
        val before = runCatching { JSONObject(Store.guardianProtection ?: "{}") }.getOrDefault(JSONObject())
        Store.guardianProtection = now.toString()
        listOf("usage_access" to "usage_access_turned_off", "overlay" to "display_over_apps_turned_off",
            "device_admin" to "device_admin_turned_off", "notifications" to "notifications_turned_off", "location" to "location_turned_off").forEach { (key, event) ->
            if (before.optBoolean(key, false) && !now.optBoolean(key)) runCatching { FamilyApi.reportTamper(Store.deviceId, event) }
        }
    }

    override fun onDestroy() {
        running = false
        loop?.cancel(); scope.cancel(); player?.runCatching { release() }
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "sdc_guardian"
        const val NOTIFICATION_ID = 41
        const val ACTION_SYNC_NOW = "com.saurabh.sdc.GUARDIAN_SYNC_NOW"
        @Volatile var running = false
        fun start(c: Context, syncNow: Boolean = false) {
            if (BuildConfig.APP_ROLE != "child") return
            val i = Intent(c, GuardianService::class.java).apply { if (syncNow) action = ACTION_SYNC_NOW }
            runCatching { ContextCompat.startForegroundService(c, i) }
        }
    }
}
