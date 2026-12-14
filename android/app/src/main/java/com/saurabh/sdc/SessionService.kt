package com.saurabh.sdc
import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.*
/** Keeps a visible, ongoing notification (with End session) for as long as an approved session is active. */
class SessionService : Service() {
    private var watch: Job? = null
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        if (i == null) { stopSelf(); return START_NOT_STICKY }
        val sid = i.getStringExtra("sid") ?: run { stopSelf(); return START_NOT_STICKY }
        if (i.action == "END") { CoroutineScope(Dispatchers.IO).launch { runCatching { Api.end(sid) }; stopSelf() }; return START_NOT_STICKY }
        val kind = i.getStringExtra("kind") ?: "camera"
        val end = PendingIntent.getService(this, 0, Intent(this, SessionService::class.java).setAction("END").putExtra("sid", sid), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(this, SdcApp.CH_SESSION).setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("SDC $kind session is active").setContentText("An admin was approved to assist you. Tap End to stop.").setOngoing(true)
            .addAction(0, "End session", end).build()
        ServiceCompat.startForeground(this, 1, n, if (kind == "camera") ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        watch?.cancel()
        watch = CoroutineScope(Dispatchers.IO).launch {
            while (isActive) {
                delay(5000)
                val list = runCatching { Api.sessions() }.getOrNull() ?: continue   // network error: keep indicator, retry
                var active = false
                for (k in 0 until list.length()) { val s = list.getJSONObject(k); if (s.getString("id") == sid && s.getString("status") == "active") active = true }
                if (!active) { stopSelf(); break }
            }
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() { watch?.cancel(); super.onDestroy() }
}
