package com.saurabh.sdc
import android.app.*
import android.content.Context
import androidx.compose.runtime.*
class SdcApp : Application() {
    override fun onCreate() {
        super.onCreate(); Store.init(this); Ui.authed = Store.ownerToken != null; Ui.deviceId = Store.deviceId
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CH_SESSION, "Assistance sessions", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_SYNC, "Media sync", NotificationManager.IMPORTANCE_LOW))
    }
    companion object { const val CH_SESSION = "sdc_session"; const val CH_SYNC = "sdc_sync" }
}
object Ui {
    var tick by mutableIntStateOf(0); var authed by mutableStateOf(false); var deviceId by mutableStateOf<String?>(null)
    var lastBeat by mutableStateOf<Long?>(null); var beatError by mutableStateOf("")
}
