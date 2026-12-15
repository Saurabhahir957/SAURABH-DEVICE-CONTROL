package com.saurabh.sdc

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Navy = Color(0xFF050B1A)
private val Panel = Color(0xFF0B1630)
private val Blue = Color(0xFF2F7BFF)

private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Blue, background = Navy, surface = Panel)) {
                Surface(Modifier.fillMaxSize(), color = Navy) {
                    if (Store.ownerToken == null) OwnerSetupScreen() else OwnerDashboard()
                }
            }
        }
    }
}

@Composable
private fun OwnerSetupScreen() {
    var setupCode by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("My SDC owner phone") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(Modifier.height(36.dp))
        Text("SAURABH DEVICE CONTROL", style = MaterialTheme.typography.headlineSmall)
        Text("Secure owner setup", style = MaterialTheme.typography.titleLarge)
        Text("This app is the owner console. Recipients review temporary links and can explicitly share one location fix or manually selected files. Camera and microphone streaming are not available in this release.")
        OutlinedTextField(value = label, onValueChange = { label = it.take(60) }, label = { Text("Owner phone label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = setupCode, onValueChange = { setupCode = it }, label = { Text("One-time server setup code") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        if (error.isNotBlank()) Text(error, color = Color(0xFFFF6B78))
        Button(
            enabled = !busy && setupCode.length >= 24,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                busy = true; error = ""
                scope.launch {
                    try {
                        Store.ownerToken = io { Api.enroll(setupCode, label.trim().ifBlank { "My SDC owner phone" }) }
                    } catch (e: Exception) {
                        error = e.message ?: "Owner setup failed"
                    } finally { busy = false }
                }
            }
        ) { Text(if (busy) "Setting up…" else "Secure this phone") }
        Text("Keep the setup code private. After enrollment, the app stores a separate owner token in encrypted Android storage.")
    }
}

@Composable
private fun OwnerDashboard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var purpose by remember { mutableStateOf("Temporary assistance requested by me") }
    var duration by remember { mutableIntStateOf(10) }
    var location by remember { mutableStateOf(false) }
    var media by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf(false) }
    var microphone by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var createdLink by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var requests by remember { mutableStateOf(JSONArray()) }
    var refreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshKey) {
        try { requests = io { Api.myConsents() }; error = "" }
        catch (e: Exception) { error = e.message ?: "Could not load requests" }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("SDC OWNER CONSOLE", style = MaterialTheme.typography.labelLarge, color = Color(0xFF8FB9FF))
        Text("Consent requests", style = MaterialTheme.typography.headlineSmall)
        Text("Create a temporary consent link. The recipient decides what to approve and separately starts any sharing. Location is one-time; files must be manually selected. No hidden device access.")
        Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("New consent link", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(value = purpose, onValueChange = { purpose = it.take(180) }, label = { Text("Purpose (explain why)") }, modifier = Modifier.fillMaxWidth())
                Text("Ask only for what is necessary", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Checkbox(location, { location = it }); Text("One-time location") }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Checkbox(media, { media = it }); Text("Files selected by recipient") }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Checkbox(camera, { camera = it }); Text("Visible live camera session") }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Checkbox(microphone, { microphone = it }); Text("Visible live microphone session") }
                Text("Maximum session duration: $duration minutes")
                Slider(value = duration.toFloat(), onValueChange = { duration = it.toInt().coerceIn(1, 30) }, valueRange = 1f..30f, steps = 28)
                Button(
                    enabled = !busy && purpose.trim().length >= 5 && (location || media || camera || microphone),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        busy = true; error = ""; createdLink = ""
                        val caps = buildList {
                            if (location) add("location_once")
                            if (media) add("selected_media")
                            if (camera) add("camera_live")
                            if (microphone) add("microphone_live")
                        }
                        scope.launch {
                            try {
                                val result = io { Api.createConsent(purpose.trim(), caps, duration) }
                                createdLink = result.optString("url")
                                if (createdLink.isBlank()) createdLink = "Consent created. Configure PUBLIC_WEB_URL on the server to receive a shareable link."
                                requests = io { Api.myConsents() }
                            } catch (e: Exception) { error = e.message ?: "Could not create link" }
                            finally { busy = false }
                        }
                    }
                ) { Text(if (busy) "Creating…" else "Create temporary link") }
                if (createdLink.isNotBlank()) {
                    Text(createdLink, color = Color(0xFF9BC2FF))
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, createdLink)
                            }
                            context.startActivity(Intent.createChooser(send, "Share consent link"))
                        }
                    ) { Text("Share link") }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Recent requests", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { refreshKey++ }) { Text("Refresh") }
        }
        for (i in 0 until requests.length()) {
            val item = requests.optJSONObject(i) ?: JSONObject()
            val id = item.optString("id")
            var sharedFiles by remember(id) { mutableStateOf(JSONArray()) }
            Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(item.optString("purpose", "Consent request"), style = MaterialTheme.typography.titleMedium)
                    Text("Status: " + item.optString("status") + " · Expires: " + item.optString("expires_at"))
                    Text("Requested: " + item.optJSONArray("requested").let { a -> (0 until (a?.length() ?: 0)).joinToString { a!!.optString(it) } })
                    item.optJSONObject("device_context")?.let { info ->
                        Text("Recipient device: " + info.optString("device_type") + " · " + info.optString("os"))
                        Text("Browser: " + info.optString("browser") + " · Language: " + info.optString("language"))
                    }
                    if (item.optJSONArray("approved")?.let { arr -> (0 until arr.length()).any { arr.optString(it) == "selected_media" } } == true) {
                        TextButton(onClick = {
                            scope.launch {
                                try { sharedFiles = io { Api.consentMedia(id) } }
                                catch (e: Exception) { error = e.message ?: "Could not load shared files" }
                            }
                        }) { Text("Load recipient-shared files") }
                        for (j in 0 until sharedFiles.length()) {
                            val file = sharedFiles.optJSONObject(j) ?: JSONObject()
                            TextButton(onClick = {
                                val url = file.optString("url")
                                if (url.startsWith("https://")) context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }) { Text(file.optString("file_name") + " · " + file.optLong("size_bytes") / 1024 + " KB") }
                        }
                    }
                    item.optJSONObject("shared_location")?.let { loc ->
                        Text("Location shared: " + item.optString("location_shared_at"))
                        Text("Latitude: " + loc.optDouble("latitude") + " · Longitude: " + loc.optDouble("longitude"))
                        Text("Accuracy: " + loc.opt("accuracy_m").toString() + " m")
                    }
                    if (item.optString("status") == "pending" || item.optString("status") == "approved") {
                        TextButton(onClick = {
                            scope.launch {
                                try { io { Api.revokeConsent(id) }; requests = io { Api.myConsents() } }
                                catch (e: Exception) { error = e.message ?: "Could not revoke request" }
                            }
                        }) { Text("Revoke", color = Color(0xFFFF7884)) }
                    }
                }
            }
        }
        if (error.isNotBlank()) Text(error, color = Color(0xFFFF6B78))
        TextButton(onClick = {
            Store.ownerToken = null
            createdLink = ""
            refreshKey++
        }) { Text("Remove owner token from this phone") }
    }
}
