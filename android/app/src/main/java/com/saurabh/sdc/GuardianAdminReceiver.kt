package com.saurabh.sdc

import android.app.admin.DeviceAdminReceiver
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlin.concurrent.thread

/** Device admin: remote lock and tamper alerts. Becomes device owner when provisioned on a reset phone. */
class GuardianAdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Turning this off tells your parent that SDC protection was removed and stops remote lock."
    override fun onDisabled(context: Context, intent: Intent) {
        val pending = goAsync()
        thread { runCatching { FamilyApi.reportTamper(Store.deviceId, "device_admin_turned_off") }; pending.finish() }
    }
    override fun onEnabled(context: Context, intent: Intent) { GuardianService.start(context) }
}

/** Restarts protection after a reboot or app update. */
class GuardianBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED ->
                if (!Store.access.isNullOrBlank() && Store.deviceId != null) GuardianService.start(context)
        }
    }
}
