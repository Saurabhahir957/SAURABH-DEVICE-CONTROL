package com.saurabh.sdc

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class AdminActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface { AdminRoot() } } }
    }
}

@Composable
private fun AdminRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var signedIn by remember { mutableStateOf(Store.access != null) }
    var verified by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("Overview") }
    var stats by remember { mutableStateOf<JSONObject?>(null) }
    var devices by remember { mutableStateOf<JSONArray?>(null) }
    var sessions by remember { mutableStateOf<JSONArray?>(null) }
    var logs by remember { mutableStateOf<JSONArray?>(null) }
    var security by remember { mutableStateOf<JSONArray?>(null) }
    var users by remember { mutableStateOf<JSONArray?>(null) }
    var browserConsents by remember { mutableStateOf<JSONArray?>(null) }
    var browserDetail by remember { mutableStateOf<JSONObject?>(null) }
    var detail by remember { mutableStateOf<JSONObject?>(null) }

    suspend fun verifyAndLoad() {
        val s = withContext(Dispatchers.IO) { Api.adminStats() }
        stats = s
        verified = true
        error = ""
    }
    suspend fun refresh() {
        when (tab) {
            "Overview" -> stats = withContext(Dispatchers.IO) { Api.adminStats() }
            "Devices" -> devices = withContext(Dispatchers.IO) { Api.adminDevices() }
            "Sessions" -> sessions = withContext(Dispatchers.IO) { Api.sessions() }
            "Users" -> users = withContext(Dispatchers.IO) { Api.adminUsers() }
            "Security" -> security = withContext(Dispatchers.IO) { Api.adminSecurityEvents() }
            "Audit" -> logs = withContext(Dispatchers.IO) { Api.adminAuditLogs() }
            "Browser" -> browserConsents = withContext(Dispatchers.IO) { Api.adminBrowserConsents() }
        }
        error = ""
    }

    LaunchedEffect(Unit) {
        if (Store.access != null) {
            runCatching { verifyAndLoad() }.onFailure {
                Store.clearAll(); signedIn = false; verified = false
                error = "This account is not an administrator, or the server is unavailable."
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("SAURABH DEVICE CONTROL", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("PRIVATE ADMIN CONSOLE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        if (!signedIn || !verified) {
            OutlinedTextField(email, { email = it }, label = { Text("Admin email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(password, { password = it }, label = { Text("Password") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            Button(enabled = !busy && email.isNotBlank() && password.isNotBlank(), onClick = {
                busy = true; error = ""
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { Api.login(email.trim(), password) }
                        verifyAndLoad()
                        signedIn = true
                        password = ""
                    } catch (e: Exception) {
                        Store.clearAll(); signedIn = false; verified = false
                        error = if (e is Api.ApiError && e.code == 403) "Admin access is not assigned to this account." else (e.message ?: "Sign-in failed")
                    } finally { busy = false }
                }
            }) { Text(if (busy) "Checking…" else "Sign in as admin") }
            Text("Only accounts assigned an owner/admin role can open this app. User approval is still required for every camera or microphone session.", style = MaterialTheme.typography.bodySmall)
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Admin dashboard", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = {
                    Store.clearAll(); signedIn = false; verified = false
                    stats = null; devices = null; sessions = null; detail = null; browserDetail = null
                }) { Text("Log out") }
            }
            if (detail != null) {
                TextButton(onClick = { detail = null; tab = "Devices" }) { Text("← Back to devices") }
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                DeviceDetails(detail!!, onRefresh = {
                    scope.launch { runCatching { detail = withContext(Dispatchers.IO) { Api.adminDevice(detail!!.getString("id")) } }.onFailure { error = it.message ?: "Refresh failed" } }
                }, onApprove = { id ->
                    scope.launch { runCatching { withContext(Dispatchers.IO) { Api.adminApproveDevice(id) }; detail = withContext(Dispatchers.IO) { Api.adminDevice(id) }; devices = withContext(Dispatchers.IO) { Api.adminDevices() } }.onFailure { error = it.message ?: "Approve failed" } }
                }, onRequest = { id, kind ->
                    scope.launch { runCatching { withContext(Dispatchers.IO) { Api.requestSession(id, kind) }; error = "$kind request sent. The device owner must approve it." }.onFailure { error = it.message ?: "Request failed" } }
                }, onOpenMedia = { id ->
                    scope.launch { runCatching {
                        val url = withContext(Dispatchers.IO) { Api.adminMediaUrl(id).getString("url") }
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }.onFailure { error = it.message ?: "Could not open media" } }
                })
            } else if (browserDetail != null) {
                TextButton(onClick = { browserDetail = null; tab = "Browser" }) { Text("← Back to browser consents") }
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                BrowserConsentDetails(browserDetail!!,
                    onRefresh = { scope.launch { runCatching { browserDetail = withContext(Dispatchers.IO) { Api.adminBrowserConsent(browserDetail!!.getString("id")) } }.onFailure { error = it.message ?: "Refresh failed" } } },
                    onRevoke = { id -> scope.launch { runCatching { withContext(Dispatchers.IO) { Api.adminRevokeBrowserConsent(id) }; browserDetail = withContext(Dispatchers.IO) { Api.adminBrowserConsent(id) }; browserConsents = withContext(Dispatchers.IO) { Api.adminBrowserConsents() }; error = "Consent revoked." }.onFailure { error = it.message ?: "Revoke failed" } } },
                    onOpenMedia = { id -> scope.launch { runCatching { val url = withContext(Dispatchers.IO) { Api.adminBrowserMediaUrl(id).getString("url") }; context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.onFailure { error = it.message ?: "Could not open shared media" } } },
                    onRequestSession = { id, kind -> scope.launch { runCatching { withContext(Dispatchers.IO) { Api.requestBrowserSession(id, kind) }; browserDetail = withContext(Dispatchers.IO) { Api.adminBrowserConsent(id) }; error = "$kind request sent. The user must approve and start it in the browser." }.onFailure { error = it.message ?: "Request failed" } } },
                    onEndSession = { id, sessionId -> scope.launch { runCatching { withContext(Dispatchers.IO) { Api.endBrowserSession(sessionId) }; browserDetail = withContext(Dispatchers.IO) { Api.adminBrowserConsent(id) }; error = "Session ended." }.onFailure { error = it.message ?: "End failed" } } },
                    onJoinSession = { sessionId -> context.startActivity(Intent(context, LiveSessionActivity::class.java).putExtra(LiveSessionActivity.EXTRA_SESSION_ID, sessionId)) }
                )
            } else {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Overview", "Devices", "Browser", "Sessions", "Users", "Security", "Audit").forEach { name ->
                        TextButton(onClick = { tab = name; scope.launch { busy = true; runCatching { refresh() }.onFailure { error = it.message ?: "Load failed" }; busy = false } }) { Text(name) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !busy, onClick = { scope.launch { busy = true; runCatching { refresh() }.onFailure { error = it.message ?: "Refresh failed" }; busy = false } }) { Text(if (busy) "Loading…" else "Refresh") }
                }
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                when (tab) {
                    "Overview" -> {
                        val s = stats
                        if (s == null) Text("Tap Refresh to load dashboard data.")
                        else listOf("Users" to "users", "Devices" to "devices", "Online" to "online", "Offline" to "offline", "Active sessions" to "active_sessions", "Pending devices" to "pending_pairings", "Stored media bytes" to "media_bytes").forEach { (label, key) -> Metric(label, s.optString(key, "0")) }
                    }
                    "Devices" -> {
                        val a = devices
                        if (a == null) Text("Tap Refresh to load devices.")
                        else if (a.length() == 0) Text("No devices are registered.")
                        else for (i in 0 until a.length()) {
                            val d = a.optJSONObject(i) ?: continue
                            Card(Modifier.fillMaxWidth().clickable {
                                scope.launch { runCatching { detail = withContext(Dispatchers.IO) { Api.adminDevice(d.getString("id")) } }.onFailure { error = it.message ?: "Could not load device" } }
                            }) { Column(Modifier.padding(14.dp)) {
                                Text(d.optString("name", "Unnamed device"), fontWeight = FontWeight.SemiBold)
                                Text(listOf(d.optString("manufacturer"), d.optString("model")).filter { it.isNotBlank() && it != "null" }.joinToString(" "))
                                Text(if (d.optBoolean("online")) "Online" else if (!d.optBoolean("approved")) "Pending approval" else "Offline")
                            } }
                        }
                    }
                    "Sessions" -> {
                        val a = sessions
                        if (a == null) Text("Tap Refresh to load sessions.")
                        else if (a.length() == 0) Text("No sessions.")
                        else for (i in 0 until a.length()) {
                            val s = a.optJSONObject(i) ?: continue
                            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) {
                                Text(s.optString("kind", "Session").uppercase(), fontWeight = FontWeight.SemiBold)
                                Text("Status: " + s.optString("status"))
                                Text("Expiry: " + s.optString("expires_at"))
                                if (s.optString("status") in listOf("requested", "approved", "active")) {
                                    OutlinedButton(onClick = { scope.launch { runCatching { withContext(Dispatchers.IO) { Api.end(s.getString("id")) }; refresh() }.onFailure { error = it.message ?: "End failed" } } }) { Text("End session") }
                                }
                            } }
                        }
                    }
                    "Browser" -> {
                        val a = browserConsents
                        if (a == null) Text("Tap Refresh to load browser consent sessions.")
                        else if (a.length() == 0) Text("No browser consent sessions yet.")
                        else for (i in 0 until a.length()) {
                            val item = a.optJSONObject(i) ?: continue
                            Card(Modifier.fillMaxWidth().clickable {
                                scope.launch { runCatching { browserDetail = withContext(Dispatchers.IO) { Api.adminBrowserConsent(item.getString("id")) } }.onFailure { error = it.message ?: "Could not load consent" } }
                            }) { Column(Modifier.padding(14.dp)) {
                                Text(item.optString("device_name", "Browser device"), fontWeight = FontWeight.SemiBold)
                                Text("Status: " + item.optString("status"))
                                Text("Expires: " + item.optString("allowed_until"))
                                Text("Media: " + item.optJSONObject("permissions")?.optBoolean("media", false))
                            } }
                        }
                    }
                    "Users" -> JsonList(users, "No users.")
                    "Security" -> JsonList(security, "No security events.")
                    "Audit" -> JsonList(logs, "No activity logs.")
                }
            }
        }
    }
}

@Composable
private fun DeviceDetails(
    d: JSONObject,
    onRefresh: () -> Unit,
    onApprove: (String) -> Unit,
    onRequest: (String, String) -> Unit,
    onOpenMedia: (String) -> Unit
) {
    val id = d.optString("id")
    Text(d.optString("name", "Device"), style = MaterialTheme.typography.headlineSmall)
    Text(listOf(d.optString("manufacturer"), d.optString("model"), d.optString("os_version")).filter { it.isNotBlank() && it != "null" }.joinToString(" · "))
    Text(if (d.optBoolean("online")) "Online" else "Offline")
    if (!d.optBoolean("approved")) Button(onClick = { onApprove(id) }) { Text("Approve device") }
    OutlinedButton(onClick = onRefresh) { Text("Refresh details") }
    Text("Permissions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    val perms = d.optJSONArray("permissions") ?: JSONArray()
    for (i in 0 until perms.length()) {
        val p = perms.optJSONObject(i) ?: continue
        Text(p.optString("permission") + ": " + p.optString("status"))
    }
    Text("Request an assistance session", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Text("The device owner receives a request and must approve it before any session starts.")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { onRequest(id, "camera") }) { Text("Request camera") }
        OutlinedButton(onClick = { onRequest(id, "microphone") }) { Text("Request microphone") }
    }
    Text("User-shared media", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    val media = d.optJSONArray("media") ?: JSONArray()
    if (media.length() == 0) Text("No photos or videos have been shared.")
    for (i in 0 until media.length()) {
        val m = media.optJSONObject(i) ?: continue
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text(m.optString("file_name"))
                Text(m.optString("mime_type") + " · " + m.optString("size_bytes") + " bytes", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { onOpenMedia(m.getString("id")) }) { Text("Open") }
        }
    }
}


@Composable
private fun BrowserConsentDetails(
    d: JSONObject,
    onRefresh: () -> Unit,
    onRevoke: (String) -> Unit,
    onOpenMedia: (String) -> Unit,
    onRequestSession: (String, String) -> Unit,
    onEndSession: (String, String) -> Unit,
    onJoinSession: (String) -> Unit
) {
    Text(d.optString("device_name", "Browser device"), style = MaterialTheme.typography.headlineSmall)
    Text("Consent status: " + d.optString("status"))
    Text("Allowed until: " + d.optString("allowed_until"))
    Text("Last seen: " + d.optString("last_seen_at"))
    val p = d.optJSONObject("permissions") ?: JSONObject()
    Text("Permission summary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    listOf("media", "location", "camera", "microphone").forEach { key ->
        Text(key.replaceFirstChar { it.uppercase() } + ": " + if (p.optBoolean(key)) "Shared" else "Not shared")
    }
    p.optJSONObject("location_data")?.let { loc ->
        Text("Shared location: ${loc.optDouble("latitude")}, ${loc.optDouble("longitude")}")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onRefresh) { Text("Refresh") }
        if (d.optString("status") == "active") Button(onClick = { onRevoke(d.getString("id")) }) { Text("Revoke consent") }
    }
    Text("Assistance sessions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    if (d.optString("status") == "active") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onRequestSession(d.getString("id"), "camera") }) { Text("Request camera") }
            OutlinedButton(onClick = { onRequestSession(d.getString("id"), "microphone") }) { Text("Request microphone") }
        }
    } else {
        Text("This browser consent is no longer active. New sessions cannot be requested.")
    }
    val sessions = d.optJSONArray("sessions") ?: JSONArray()
    if (sessions.length() == 0) Text("No browser session requests.")
    for (i in 0 until sessions.length()) {
        val s = sessions.optJSONObject(i) ?: continue
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text(s.optString("kind").uppercase() + " · " + s.optString("status"))
                Text("Expires: " + s.optString("expires_at"), style = MaterialTheme.typography.bodySmall)
            }
            if (s.optString("status") == "active") {
                Column {
                    TextButton(onClick = { onJoinSession(s.getString("id")) }) { Text("Join live") }
                    TextButton(onClick = { onEndSession(d.getString("id"), s.getString("id")) }) { Text("End") }
                }
            } else if (s.optString("status") in listOf("requested","approved")) {
                TextButton(onClick = { onEndSession(d.getString("id"), s.getString("id")) }) { Text("Cancel") }
            }
        }
    }
    Text("Photos and videos selected by the user", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    val media = d.optJSONArray("media") ?: JSONArray()
    if (media.length() == 0) Text("No media files shared.")
    for (i in 0 until media.length()) {
        val m = media.optJSONObject(i) ?: continue
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text(m.optString("file_name"))
                Text(m.optString("mime_type") + " · " + m.optString("size_bytes") + " bytes", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { onOpenMedia(m.getString("id")) }) { Text("Open") }
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    } }
}

@Composable
private fun JsonList(a: JSONArray?, empty: String) {
    if (a == null) { Text("Tap Refresh to load.") ; return }
    if (a.length() == 0) { Text(empty); return }
    for (i in 0 until a.length()) {
        val o = a.optJSONObject(i) ?: continue
        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
            Text(o.optString("type", o.optString("action", "Event")), fontWeight = FontWeight.SemiBold)
            Text(o.optString("created_at"))
            Text(o.toString(), style = MaterialTheme.typography.bodySmall)
        } }
    }
}
