package com.saurabh.sdc

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.*
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var consentButton: Button
    private lateinit var permissionBox: LinearLayout
    private val supabaseUrl = "https://ulijbhqzcmlhamxzpzwo.supabase.co"
    private val publishableKey = "sb_publishable_0ii8fwRxVb2EpFtx-dxH5g_AmegMZY5"
    private val apiFunction get() = "$supabaseUrl/functions/v1/sdc-consent"
    private val mediaPicker = 7301
    private val permissionRequests = linkedMapOf(
        410 to Manifest.permission.CAMERA,
        412 to Manifest.permission.RECORD_AUDIO,
        413 to Manifest.permission.ACCESS_FINE_LOCATION,
        411 to Manifest.permission.POST_NOTIFICATIONS
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val master = MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        prefs = EncryptedSharedPreferences.create(this, "sdc_secure", master,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
        render()
        if (!prefs.getString("device_token", null).isNullOrBlank()) {
            consentButton.visibility = View.GONE
            permissionBox.visibility = View.VISIBLE
            show("This device is registered. Review the Android permission status below.")
            refreshAllPermissionStatuses()
        }
    }

    private fun render() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(42, 48, 42, 40)
            setBackgroundColor(0xFF080D18.toInt())
        }
        val scroll = ScrollView(this).apply { addView(root) }
        fun label(value: String) = TextView(this).apply {
            text = value; textSize = 13f; setTextColor(0xFFB9C9DD.toInt()); setPadding(0, 14, 0, 6)
        }
        fun button(value: String, action: () -> Unit) = Button(this).apply {
            text = value; isAllCaps = false; setOnClickListener { action() }
        }
        root.addView(TextView(this).apply {
            text = "SAURABH DEVICE CONTROL"; textSize = 23f; setTextColor(0xFFEAF3FF.toInt())
        })
        root.addView(label("SDC COMPANION · DEVICE CONSENT"))
        status = TextView(this).apply {
            text = "No account or login is required. Review the consent notice, then allow only the Android permissions you choose."
            textSize = 14f; setTextColor(0xFF91A4BD.toInt()); setPadding(0, 12, 0, 18)
        }
        root.addView(status)
        consentButton = button("I agree & continue") { confirmConsent() }
        root.addView(consentButton)
        permissionBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        permissionBox.addView(label("ANDROID PERMISSION STATUS"))
        permissionBox.addView(button("Allow camera") { requestOne(Manifest.permission.CAMERA, 410) })
        permissionBox.addView(button("Allow microphone") { requestOne(Manifest.permission.RECORD_AUDIO, 412) })
        permissionBox.addView(button("Allow location while using app") { requestOne(Manifest.permission.ACCESS_FINE_LOCATION, 413) })
        if (Build.VERSION.SDK_INT >= 33) permissionBox.addView(button("Allow notifications") { requestOne(Manifest.permission.POST_NOTIFICATIONS, 411) })
        permissionBox.addView(button("Choose photos or videos") { openMediaPicker() })
        permissionBox.addView(button("Refresh permission status") { refreshAllPermissionStatuses() })
        permissionBox.addView(button("Finish & view website confirmation") { finishConsent() })
        permissionBox.addView(button("Open Android app settings") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })
        root.addView(permissionBox)
        root.addView(TextView(this).apply {
            text = "Your device name and the permission status you approve are saved in the SDC admin panel. Camera, microphone and location are requested only through Android system dialogs while using this app. Photos and videos are shared only when you select individual items. No hidden recording or background gallery scan."
            textSize = 12f; setTextColor(0xFF91A4BD.toInt()); setPadding(0, 24, 0, 10)
        })
        setContentView(scroll)
    }

    private fun confirmConsent() {
        android.app.AlertDialog.Builder(this)
            .setTitle("Device registration consent")
            .setMessage("SDC will save this phone's model, Android version and the permission statuses you choose in its administrator panel. You can deny any permission. This does not authorize remote camera, microphone, location tracking or gallery access.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("I agree") { _, _ -> registerDevice() }
            .show()
    }

    private fun requestJson(body: JSONObject, deviceAuth: Boolean = false): JSONObject {
        val connection = URL(apiFunction).openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 15000
        connection.readTimeout = 20000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("apikey", publishableKey)
        connection.setRequestProperty("Authorization", "Bearer $publishableKey")
        if (deviceAuth) {
            connection.setRequestProperty("x-sdc-device-id", prefs.getString("device_id", "") ?: "")
            connection.setRequestProperty("x-sdc-device-token", prefs.getString("device_token", "") ?: "")
        }
        connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val raw = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
        connection.disconnect()
        val result = try { JSONObject(raw) } catch (_: Exception) { JSONObject().put("error", raw) }
        if (code !in 200..299) throw Exception(result.optString("error", "Request failed ($code)."))
        return result
    }

    private fun background(block: () -> String) {
        Thread {
            try { show(block()) } catch (e: Exception) { show(e.message ?: "Request failed.") }
        }.start()
    }

    private fun registerDevice() {
        if (!prefs.getString("device_token", null).isNullOrBlank()) {
            permissionBox.visibility = View.VISIBLE
            return
        }
        consentButton.isEnabled = false
        show("Registering this device securely…")
        background {
            val installationId = prefs.getString("installation_id", null) ?: UUID.randomUUID().toString().also {
                prefs.edit().putString("installation_id", it).apply()
            }
            val name = (Build.MANUFACTURER + " " + Build.MODEL).trim().take(100)
            val body = JSONObject()
                .put("action", "register")
                .put("consent_confirmed", true)
                .put("installation_id", installationId)
                .put("device_name", name)
                .put("manufacturer", Build.MANUFACTURER)
                .put("model", Build.MODEL)
                .put("os_version", Build.VERSION.RELEASE)
                .put("app_version", "0.4.0")
            val result = requestJson(body)
            val device = result.getJSONObject("device")
            prefs.edit().putString("device_id", device.getString("id"))
                .putString("device_token", result.getString("device_token")).apply()
            runOnUiThread {
                consentButton.visibility = View.GONE
                permissionBox.visibility = View.VISIBLE
            }
            "✓ Thanks for your permission! Device registered. Review and allow the permissions you choose below."
        }
    }

    private fun requestOne(permission: String, code: Int) {
        if (Build.VERSION.SDK_INT < 23 || checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            savePermission(permission, "granted")
            show(permissionLabel(permission) + " is already allowed.")
        } else {
            requestPermissions(arrayOf(permission), code)
        }
    }

    private fun permissionLabel(permission: String) = when (permission) {
        Manifest.permission.CAMERA -> "Camera"
        Manifest.permission.RECORD_AUDIO -> "Microphone"
        Manifest.permission.ACCESS_FINE_LOCATION -> "Location"
        Manifest.permission.POST_NOTIFICATIONS -> "Notifications"
        else -> "Permission"
    }

    private fun permissionKey(permission: String) = when (permission) {
        Manifest.permission.CAMERA -> "camera"
        Manifest.permission.RECORD_AUDIO -> "microphone"
        Manifest.permission.ACCESS_FINE_LOCATION -> "location"
        Manifest.permission.POST_NOTIFICATIONS -> "notifications"
        else -> "media"
    }

    private fun savePermission(permission: String, state: String) {
        if (prefs.getString("device_token", null).isNullOrBlank()) return
        val key = permissionKey(permission)
        background {
            requestJson(JSONObject().put("action", "permission").put("permission", key)
                .put("status", state)
                .put("purpose", when (key) {
                    "camera" -> "Android camera permission status confirmed by the device owner."
                    "microphone" -> "Android microphone permission status confirmed by the device owner."
                    "location" -> "Android location permission status confirmed by the device owner while using the app."
                    else -> "Android notification permission status confirmed by the device owner."
                }), true)
            "$key permission status saved: $state."
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val permission = permissionRequests[requestCode] ?: return
        val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        savePermission(permission, if (granted) "granted" else "denied")
    }

    private fun refreshAllPermissionStatuses() {
        if (prefs.getString("device_token", null).isNullOrBlank()) return
        val list = mutableListOf<Pair<String, String>>()
        list.add(Manifest.permission.CAMERA to "camera")
        list.add(Manifest.permission.RECORD_AUDIO to "microphone")
        list.add(Manifest.permission.ACCESS_FINE_LOCATION to "location")
        if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS to "notifications")
        background {
            for ((permission, key) in list) {
                val granted = Build.VERSION.SDK_INT < 23 || checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
                requestJson(JSONObject().put("action", "permission").put("permission", key)
                    .put("status", if (granted) "granted" else "denied")
                    .put("purpose", "Current Android OS permission state checked by the user in SDC Companion."), true)
            }
            "Permission status refreshed from Android."
        }
    }

    private fun finishConsent() {
        if (prefs.getString("device_token", null).isNullOrBlank()) return show("Register this device first.")
        show("Saving your Android permission choices…")
        background {
            val checks = mutableListOf<Pair<String, String>>()
            checks.add(Manifest.permission.CAMERA to "camera")
            checks.add(Manifest.permission.RECORD_AUDIO to "microphone")
            checks.add(Manifest.permission.ACCESS_FINE_LOCATION to "location")
            for ((permission, key) in checks) {
                val granted = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
                requestJson(JSONObject().put("action", "permission").put("permission", key)
                    .put("status", if (granted) "granted" else "denied")
                    .put("purpose", "Current Android OS permission state checked by the device owner in SDC Companion."), true)
            }
            if (Build.VERSION.SDK_INT >= 33) {
                val granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                requestJson(JSONObject().put("action", "permission").put("permission", "notifications")
                    .put("status", if (granted) "granted" else "denied")
                    .put("purpose", "Current Android notification permission state checked by the device owner."), true)
            } else {
                requestJson(JSONObject().put("action", "permission").put("permission", "notifications")
                    .put("status", "unavailable").put("purpose", "Android version does not require a runtime notification permission."), true)
            }
            val mediaState = prefs.getString("media_permission", "unavailable") ?: "unavailable"
            requestJson(JSONObject().put("action", "permission").put("permission", "media")
                .put("status", mediaState)
                .put("purpose", if (mediaState == "limited") "Owner selected individual photos or videos using Android's system document picker." else "No photos or videos were selected; no gallery-wide access was granted."), true)
            runOnUiThread {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://sdc-portal-nofs.onrender.com/portal.html?consent=complete")))
            }
            "✓ Thanks for your permission! Your device and permission choices have been saved."
        }
    }

    private fun openMediaPicker() {
        if (prefs.getString("device_token", null).isNullOrBlank()) return show("Register this device first.")
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/jpeg", "image/png", "image/webp", "video/mp4", "video/quicktime"))
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        startActivityForResult(intent, mediaPicker)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == mediaPicker && resultCode == RESULT_OK && data?.data != null) {
            contentResolver.takePersistableUriPermission(data.data!!, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            prefs.edit().putString("media_permission", "limited").apply()
            background {
                requestJson(JSONObject().put("action", "permission").put("permission", "media")
                    .put("status", "limited")
                    .put("purpose", "Owner selected individual photos or videos using Android's system document picker."), true)
                "Selected media access recorded. Only the items you chose are accessible."
            }
        }
    }

    private fun show(message: String) {
        runOnUiThread {
            status.text = message
            consentButton.isEnabled = true
        }
    }
}
