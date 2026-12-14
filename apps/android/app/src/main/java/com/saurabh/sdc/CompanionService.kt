package com.saurabh.sdc

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.net.HttpURLConnection
import java.net.URL

class CompanionService : Service() {
    @Volatile private var running = false
    private var worker: Thread? = null

    override fun onCreate() {
        super.onCreate()
        val channelId = "sdc_companion_status"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "SDC companion status", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val openApp = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("SDC Companion is active")
            .setContentText("This phone is connected to your SDC account. Tap to manage permissions.")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        startForeground(2026, notification)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (worker?.isAlive != true) {
            running = true
            worker = Thread {
                while (running) {
                    try {
                        sendHeartbeat()
                    } catch (_: Exception) { }
                    try { Thread.sleep(60_000) } catch (_: InterruptedException) { break }
                }
            }.also { it.start() }
        }
        return START_STICKY
    }

    private fun sendHeartbeat() {
        val master = MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        val prefs = EncryptedSharedPreferences.create(this, "sdc_secure", master,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
        val token = prefs.getString("access_token", null) ?: return
        val deviceId = prefs.getString("device_id", null) ?: return
        val deviceToken = prefs.getString("device_token", null) ?: return
        val api = (prefs.getString("api_url", "https://sdc-api-nofs.onrender.com") ?: "").trimEnd('/')
        val connection = URL("$api/api/v1/devices/$deviceId/heartbeat").openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 12_000
        connection.readTimeout = 12_000
        connection.setRequestProperty("Authorization", "Bearer $token")
        connection.setRequestProperty("x-sdc-device-id", deviceId)
        connection.setRequestProperty("x-sdc-device-token", deviceToken)
        connection.setRequestProperty("Accept", "application/json")
        try { connection.responseCode } finally { connection.disconnect() }
    }

    override fun onDestroy() {
        running = false
        worker?.interrupt()
        worker = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
