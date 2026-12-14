package com.saurabh.sdc
import android.Manifest.permission.*
import android.content.Context
import android.content.pm.PackageManager
import android.os.*
import android.app.ActivityManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
object Perms {
    val KEYS = listOf("camera", "microphone", "location", "media", "notifications")
    val PURPOSE = mapOf(
        "camera" to "Needed to scan the pairing QR code and for camera assistance sessions you approve.",
        "microphone" to "Needed only for voice assistance sessions you approve.",
        "location" to "Optional. Only whether it is granted is reported; no location is sent.",
        "media" to "Needed to sync the photos and videos you choose. Limited access is supported.",
        "notifications" to "Shows the session indicator and sync progress.")
    private fun g(c: Context, p: String) = ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED
    fun status(c: Context, key: String): String = when (key) {
        "camera" -> if (g(c, CAMERA)) "granted" else "denied"
        "microphone" -> if (g(c, RECORD_AUDIO)) "granted" else "denied"
        "location" -> if (g(c, ACCESS_COARSE_LOCATION)) "granted" else "denied"
        "notifications" -> if (Build.VERSION.SDK_INT >= 33) (if (g(c, POST_NOTIFICATIONS)) "granted" else "denied") else if (NotificationManagerCompat.from(c).areNotificationsEnabled()) "granted" else "denied"
        else -> when {
            Build.VERSION.SDK_INT >= 33 -> { val full = g(c, READ_MEDIA_IMAGES) && g(c, READ_MEDIA_VIDEO)
                if (full) "granted" else if (g(c, READ_MEDIA_IMAGES) || g(c, READ_MEDIA_VIDEO) || (Build.VERSION.SDK_INT >= 34 && g(c, READ_MEDIA_VISUAL_USER_SELECTED))) "limited" else "denied" }
            else -> if (g(c, READ_EXTERNAL_STORAGE)) "granted" else "denied"
        }
    }
    fun toRequest(key: String): Array<String> = when (key) {
        "camera" -> arrayOf(CAMERA); "microphone" -> arrayOf(RECORD_AUDIO); "location" -> arrayOf(ACCESS_COARSE_LOCATION)
        "notifications" -> if (Build.VERSION.SDK_INT >= 33) arrayOf(POST_NOTIFICATIONS) else emptyArray()
        else -> when { Build.VERSION.SDK_INT >= 34 -> arrayOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED)
            Build.VERSION.SDK_INT >= 33 -> arrayOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO); else -> arrayOf(READ_EXTERNAL_STORAGE) }
    }
    /** Reports the real OS status to the server (only changes). Call off the main thread. */
    fun report(c: Context) {
        val id = Store.deviceId ?: return
        val last = runCatching { JSONObject(Store.reported ?: "{}") }.getOrDefault(JSONObject())
        for (k in KEYS) { val s = status(c, k); if (last.optString(k) != s) { Api.putPermission(id, k, s); last.put(k, s); Store.reported = last.toString() } }
    }
    fun deviceInfo(c: Context): JSONObject {
        val dm = c.resources.displayMetrics
        val bm = c.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val free = StatFs(Environment.getDataDirectory().path).availableBytes / 1_000_000
        val bat = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val o = JSONObject().put("manufacturer", Build.MANUFACTURER).put("model", Build.MODEL).put("os_version", Build.VERSION.RELEASE)
            .put("app_version", BuildConfig.VERSION_NAME).put("screen", "${dm.widthPixels}x${dm.heightPixels}")
            .put("storage_free_mb", free)
        if (bat in 1..100) o.put("battery_pct", bat)   // never report an invented value
        return o
    }
}
