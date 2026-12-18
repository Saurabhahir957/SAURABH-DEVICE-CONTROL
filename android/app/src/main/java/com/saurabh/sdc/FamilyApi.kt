package com.saurabh.sdc

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object FamilyApi {
    private val client = OkHttpClient.Builder().callTimeout(45, TimeUnit.SECONDS).build()
    private val jsonType = "application/json".toMediaType()

    private fun raw(method: String, path: String, body: JSONObject? = null, token: String? = Store.access): Pair<Int, String> {
        val builder = Request.Builder().url(Env.apiUrl + path)
        if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer $token")
        builder.method(method, if (method == "GET") null else (body?.toString() ?: "{}").toRequestBody(jsonType))
        client.newCall(builder.build()).execute().use { response ->
            return response.code to (response.body?.string() ?: "")
        }
    }

    private fun refresh(): Boolean {
        val refreshToken = Store.refresh ?: return false
        return try {
            val (code, body) = raw("POST", "/auth/refresh", JSONObject().put("refresh_token", refreshToken), null)
            if (code !in 200..299) return false
            val result = JSONObject(body)
            Store.access = result.getString("access_token")
            Store.refresh = result.getString("refresh_token")
            true
        } catch (_: Exception) { false }
    }

    private fun call(method: String, path: String, body: JSONObject? = null): String {
        var (code, response) = raw(method, path, body)
        if (code == 401 && refresh()) {
            val retry = raw(method, path, body)
            code = retry.first; response = retry.second
        }
        if (code !in 200..299) {
            val message = runCatching { JSONObject(response).optString("error") }.getOrDefault("")
            throw Api.ApiError(code, message.ifBlank { "Request failed ($code)" })
        }
        return response
    }

    private fun obj(method: String, path: String, body: JSONObject? = null) = JSONObject(call(method, path, body))
    fun createInvite() = obj("POST", "/family/invites")
    fun acceptInvite(token: String) = obj("POST", "/family/accept", JSONObject().put("token", token))
    fun links() = obj("GET", "/family/links")
    fun revokeLink(id: String) { call("POST", "/family/links/$id/revoke") }
    fun devices(linkId: String) = obj("GET", "/family/links/$linkId/devices")
    fun screenTime(linkId: String) = JSONArray(call("GET", "/family/links/$linkId/screen-time"))
    fun checkins(linkId: String) = JSONArray(call("GET", "/family/links/$linkId/check-ins"))
    fun sendCheckin(message: String = "I am okay") = obj("POST", "/family/check-in", JSONObject().put("message", message))
    fun registerDevice(name: String, info: JSONObject) = obj("POST", "/child-devices/register", JSONObject(info.toString()).put("name", name))
    fun heartbeat(deviceId: String, info: JSONObject) { call("POST", "/devices/$deviceId/heartbeat", info) }
    fun submitScreenTime(deviceId: String, date: String, minutes: Int) {
        call("POST", "/family/screen-time", JSONObject().put("device_id", deviceId).put("report_date", date).put("total_minutes", minutes))
    }
    fun screenTimeConsent(deviceId: String) = obj("GET", "/family/screen-time-consent?device_id=$deviceId")
    fun setScreenTimeConsent(deviceId: String, allowed: Boolean) = obj(
        "POST", "/family/screen-time-consent",
        JSONObject().put("device_id", deviceId).put("status", if (allowed) "granted" else "denied")
    )
    // ---- Strict guardian controls ----
    fun guardianPolicy(linkId: String) = obj("GET", "/guardian/links/$linkId/policy")
    fun saveGuardianPolicy(linkId: String, policy: JSONObject) = JSONObject(call("PUT", "/guardian/links/$linkId/policy", policy))
    fun guardianOverview(linkId: String) = obj("GET", "/guardian/links/$linkId/overview")
    fun sendGuardianCommand(linkId: String, type: String) = obj("POST", "/guardian/links/$linkId/commands", JSONObject().put("type", type))
    fun decideTimeRequest(id: String, approve: Boolean) = obj("POST", "/guardian/time-requests/$id/decide", JSONObject().put("approve", approve))
    fun myGuardianPolicy(deviceId: String, date: String) = obj("GET", "/guardian/my-policy?device_id=$deviceId&date=$date")
    fun guardianReport(report: JSONObject) { call("POST", "/guardian/report", report) }
    fun ackGuardianCommand(id: String, done: Boolean, result: String) { call("POST", "/guardian/commands/$id/ack", JSONObject().put("status", if (done) "done" else "failed").put("result", result.take(200))) }
    fun requestExtraTime(deviceId: String, date: String, minutes: Int, reason: String) = obj("POST", "/guardian/time-requests",
        JSONObject().put("device_id", deviceId).put("for_date", date).put("minutes", minutes).apply { if (reason.isNotBlank()) put("reason", reason.take(140)) })
    fun reportTamper(deviceId: String?, event: String, details: String = "") { call("POST", "/guardian/tamper",
        JSONObject().put("event", event).apply { if (deviceId != null) put("device_id", deviceId); if (details.isNotBlank()) put("details", details.take(200)) }) }
    // ---- Explicitly approved, foreground-only camera sessions ----
    fun cameraSessions() = JSONArray(call("GET", "/sessions"))
    fun requestCameraSession(deviceId: String) = obj("POST", "/sessions", JSONObject().put("device_id", deviceId).put("kind", "camera"))
    fun decideCameraSession(id: String, approve: Boolean) = obj("POST", "/sessions/$id/approve", JSONObject().put("approve", approve))
    fun startCameraSession(id: String) = obj("POST", "/sessions/$id/start")
    fun endCameraSession(id: String) = obj("POST", "/sessions/$id/end")
    fun setCameraPermission(deviceId: String, granted: Boolean) = obj("PUT", "/devices/$deviceId/permissions",
        JSONObject().put("permission", "camera").put("status", if (granted) "granted" else "denied"))
    fun sendCameraSignal(id: String, type: String, payload: JSONObject) = obj("POST", "/sessions/$id/signals",
        JSONObject().put("type", type).put("payload", payload))
    fun cameraSignals(id: String, after: String) = JSONArray(call("GET", "/sessions/$id/signals?after=" + java.net.URLEncoder.encode(after, "UTF-8")))
    fun cameraIceConfig(id: String) = obj("GET", "/sessions/$id/ice-config")
    fun notifications() = JSONArray(call("GET", "/me/notifications"))
    fun markNotificationRead(id: String) { call("POST", "/me/notifications/$id/read") }
    fun profile() = obj("GET", "/me")
    fun security() = obj("GET", "/me/security")
    fun deleteAccount() { call("DELETE", "/me", JSONObject().put("confirm", "DELETE")) }
    fun logout() {
        Store.access = null; Store.refresh = null; Store.ownerToken = null
        Store.deviceId = null; Store.reported = null
        Store.guardianPolicy = null; Store.guardianProtection = null
        Ui.authed = false; Ui.deviceId = null
    }
}
