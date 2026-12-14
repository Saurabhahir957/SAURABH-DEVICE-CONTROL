package com.saurabh.sdc

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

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
        val notification: Notification = Notification.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("SDC Companion is active")
            .setContentText("This phone is connected to your SDC account. Tap to manage permissions.")
            .setContentIntent(openApp)
            .setOngoing(true)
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
        var accessToken = prefs.getString("access_token", null) ?: return
        val deviceId = prefs.getString("device_id", null) ?: return
        val deviceToken = prefs.getString("device_token", null) ?: return
        val api = (prefs.getString("api_url", "https://sdc-api-nofs.onrender.com") ?: "").trimEnd('/')
        var code = heartbeat(api, deviceId, deviceToken, accessToken)
        if (code == 401) {
            val refresh = prefs.getString("refresh_token", null) ?: return
            val project = (prefs.getString("supabase_url", "") ?: "").trimEnd('/')
            val key = prefs.getString("anon_key", "") ?: ""
            val refreshed = refreshSession(project, key, refresh) ?: return
            accessToken = refreshed.first
            prefs.edit().putString("access_token", refreshed.first).putString("refresh_token", refreshed.second).apply()
            code = heartbeat(api, deviceId, deviceToken, accessToken)
        }
        if (code in 200..299) checkPendingSessions(api, deviceId, deviceToken, accessToken)
        if (code == 401 || code == 403 || code == 404) {
            getSystemService(NotificationManager::class.java).notify(2026,
                Notification.Builder(this, "sdc_companion_status")
                    .setSmallIcon(android.R.drawable.stat_notify_error)
                    .setContentTitle("SDC Companion needs attention")
                    .setContentText("Sign in again or check this device's registration.")
                    .setOngoing(true).build())
        }
    }

    private fun checkPendingSessions(api:String, deviceId:String, deviceToken:String, accessToken:String) {
        val connection = URL("$api/api/v1/device/sessions").openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 12_000
        connection.readTimeout = 12_000
        connection.setRequestProperty("Authorization", "Bearer $accessToken")
        connection.setRequestProperty("x-sdc-device-id", deviceId)
        connection.setRequestProperty("x-sdc-device-token", deviceToken)
        val code = connection.responseCode
        val body = (if(code in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() } ?: "{}"
        connection.disconnect()
        if(code !in 200..299) return
        val sessions = JSONObject(body).optJSONArray("sessions") ?: return
        if(sessions.length()==0) return
        val openApp = PendingIntent.getActivity(this, 1,
            Intent(this, MainActivity::class.java).putExtra("review_requests", true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        getSystemService(NotificationManager::class.java).notify(2027,
            Notification.Builder(this, "sdc_companion_status")
                .setSmallIcon(android.R.drawable.stat_notify_more)
                .setContentTitle("SDC assistance request")
                .setContentText("${sessions.length()} request(s) waiting. Tap to review on this phone.")
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .build())
    }

    private fun heartbeat(api:String, deviceId:String, deviceToken:String, accessToken:String):Int {
        val connection = URL("$api/api/v1/devices/$deviceId/heartbeat").openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 12_000
        connection.readTimeout = 12_000
        connection.setRequestProperty("Authorization", "Bearer $accessToken")
        connection.setRequestProperty("x-sdc-device-id", deviceId)
        connection.setRequestProperty("x-sdc-device-token", deviceToken)
        connection.setRequestProperty("Accept", "application/json")
        return try { connection.responseCode } finally { connection.disconnect() }
    }

    private fun refreshSession(project:String, key:String, refreshToken:String):Pair<String,String>? {
        if(project.isBlank() || key.isBlank()) return null
        val connection = URL("$project/auth/v1/token?grant_type=refresh_token").openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 12_000
        connection.readTimeout = 12_000
        connection.doOutput = true
        connection.setRequestProperty("apikey", key)
        connection.setRequestProperty("Content-Type", "application/json")
        connection.outputStream.use { it.write(JSONObject().put("refresh_token", refreshToken).toString().toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val body = (if (code in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() } ?: "{}"
        connection.disconnect()
        if (code !in 200..299) return null
        val json = JSONObject(body)
        val access = json.optString("access_token")
        val refresh = json.optString("refresh_token")
        return if(access.isNotBlank() && refresh.isNotBlank()) Pair(access,refresh) else null
    }

    override fun onDestroy() {
        running = false
        worker?.interrupt()
        worker = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
