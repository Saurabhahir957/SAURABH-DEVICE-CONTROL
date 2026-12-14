package com.saurabh.sdc
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.*
import java.util.concurrent.TimeUnit
object Api {
    class ApiError(val code: Int, msg: String) : Exception(msg)
    val http: OkHttpClient = OkHttpClient.Builder().callTimeout(10, TimeUnit.MINUTES).build()
    private val JSON = "application/json".toMediaType()
    private fun exec(method: String, path: String, body: JSONObject? = null, auth: Boolean = true): String {
        fun go(): Pair<Int, String> {
            val b = Request.Builder().url(BuildConfig.API_URL + path)
            if (auth) Store.access?.let { b.header("Authorization", "Bearer $it") }
            b.method(method, if (method == "GET") null else (body?.toString() ?: "{}").toRequestBody(JSON))
            http.newCall(b.build()).execute().use { r -> return r.code to (r.body?.string() ?: "") }
        }
        var (c, s) = go()
        if (c == 401 && auth && refresh()) { val r = go(); c = r.first; s = r.second }
        if (c !in 200..299) throw ApiError(c, runCatching { JSONObject(s).optString("error") }.getOrDefault("").ifBlank { "Request failed ($c)" })
        return s
    }
    private fun obj(m: String, p: String, b: JSONObject? = null, auth: Boolean = true) = JSONObject(exec(m, p, b, auth))
    private fun refresh(): Boolean {
        val rt = Store.refresh ?: return false
        return try {
            val j = JSONObject(exec("POST", "/auth/refresh", JSONObject().put("refresh_token", rt), false)); saveTokens(j); true
        } catch (e: Exception) { Store.access = null; Store.refresh = null; Ui.authed = false; false }
    }
    private fun saveTokens(j: JSONObject) { Store.access = j.getString("access_token"); Store.refresh = j.getString("refresh_token") }
    fun login(email: String, pw: String) { saveTokens(obj("POST", "/auth/login", JSONObject().put("email", email).put("password", pw), false)) }
    fun register(email: String, pw: String): String = obj("POST", "/auth/register", JSONObject().put("email", email).put("password", pw), false).optString("message")
    fun claim(token: String, name: String, info: JSONObject): String =
        obj("POST", "/devices/pairing/claim", JSONObject(info.toString()).put("token", token).put("name", name)).getString("id")
    fun heartbeat(id: String, info: JSONObject) { exec("POST", "/devices/$id/heartbeat", info) }
    fun putPermission(id: String, perm: String, status: String) { exec("PUT", "/devices/$id/permissions", JSONObject().put("permission", perm).put("status", status)) }
    fun disconnect(id: String) { exec("POST", "/devices/$id/disconnect") }
    fun sessions(): JSONArray = JSONArray(exec("GET", "/sessions"))
    fun decide(id: String, ok: Boolean) { exec("POST", "/sessions/$id/approve", JSONObject().put("approve", ok)) }
    fun start(id: String) { exec("POST", "/sessions/$id/start") }
    fun end(id: String) { exec("POST", "/sessions/$id/end") }
    fun createJob(dev: String, total: Int): String = obj("POST", "/media/jobs", JSONObject().put("device_id", dev).put("total", total)).getString("id")
    fun patchJob(id: String, status: String) { exec("PATCH", "/media/jobs/$id", JSONObject().put("status", status)) }
    fun authorize(dev: String, name: String, mime: String, size: Long): JSONObject =
        obj("POST", "/media/authorize", JSONObject().put("device_id", dev).put("file_name", name).put("mime_type", mime).put("size_bytes", size))
    fun complete(id: String) { exec("POST", "/media/$id/complete") }
    fun myMedia(): JSONArray = JSONArray(exec("GET", "/media"))
    fun adminStats(): JSONObject = obj("GET", "/admin/stats")
    fun adminDevices(): JSONArray = JSONArray(exec("GET", "/admin/devices"))
    fun adminDevice(id: String): JSONObject = obj("GET", "/admin/devices/$id")
    fun adminUsers(): JSONArray = JSONArray(exec("GET", "/admin/users"))
    fun adminSecurityEvents(): JSONArray = JSONArray(exec("GET", "/admin/security-events"))
    fun adminAuditLogs(): JSONArray = JSONArray(exec("GET", "/admin/audit-logs"))
    fun adminApproveDevice(id: String) { exec("POST", "/admin/devices/$id/approve") }
    fun requestSession(deviceId: String, kind: String): JSONObject =
        obj("POST", "/sessions", JSONObject().put("device_id", deviceId).put("kind", kind))
    fun adminMediaUrl(id: String): JSONObject = obj("GET", "/admin/media/$id/url")
    fun adminBrowserConsents(): JSONArray = JSONArray(exec("GET", "/admin/browser-consents"))
    fun adminBrowserConsent(id: String): JSONObject = obj("GET", "/admin/browser-consents/$id")
    fun adminRevokeBrowserConsent(id: String) { exec("POST", "/admin/browser-consents/$id/revoke") }
    fun adminBrowserMediaUrl(id: String): JSONObject = obj("GET", "/admin/browser-media/$id/url")
    fun requestBrowserSession(consentId: String, kind: String): JSONObject =
        obj("POST", "/admin/browser-consents/$consentId/sessions", JSONObject().put("kind", kind))
    fun endBrowserSession(id: String) { exec("POST", "/admin/browser-sessions/$id/end") }
    fun deleteAccount() { exec("DELETE", "/me", JSONObject().put("confirm", "DELETE")) }
}
