package com.saurabh.sdc

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Restarts the child guardian foreground service after reboot or app update.
 * Declared only in the child product flavor manifest.
 *
 * LOCKED_BOOT_COMPLETED is intentionally not handled: SDC preferences are not
 * device-protected storage, so accessing them before first unlock is unsafe.
 */
class GuardianBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        if (BuildConfig.APP_ROLE != "child") return

        val hasSession = !Store.access.isNullOrBlank() && !Store.deviceId.isNullOrBlank()
        if (!hasSession) {
            Log.i(TAG, "Boot received but no child session; skipping GuardianService")
            return
        }

        runCatching {
            GuardianService.start(context.applicationContext, syncNow = true)
            Log.i(TAG, "GuardianService start requested after $action")
        }.onFailure {
            Log.e(TAG, "Failed to request GuardianService start after $action", it)
        }
    }

    companion object {
        private const val TAG = "SDC.Boot"
    }
}
