package com.saurabh.sdc
import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.work.WorkManager
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.*
import org.json.JSONObject

suspend fun <T> bg(f: () -> T): T = withContext(Dispatchers.IO) { f() }
private val Blue = Color(0xFF2F7BFF); private val Navy = Color(0xFF050B1A); private val Panel = Color(0xFF0B1630)

class MainActivity : ComponentActivity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        // Connectivity signal: heartbeat only while the app is visible, so "online" means the app is really open.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { beat(applicationContext); delay(30_000) } } }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Blue, background = Navy, surface = Panel, onBackground = Color(0xFFE8EEFC), onSurface = Color(0xFFE8EEFC))) {
                Surface(Modifier.fillMaxSize(), color = Navy) { Root() }
            }
        }
    }
    override fun onResume() { super.onResume(); Ui.tick++ }
}
suspend fun beat(c: Context) {
    val id = Store.deviceId ?: return
    try { bg { Api.heartbeat(id, Perms.deviceInfo(c)); Perms.report(c) }; Ui.lastBeat = System.currentTimeMillis(); Ui.beatError = "" }
    catch (e: Api.ApiError) { if (e.code == 404) { Store.deviceId = null; Ui.deviceId = null } else Ui.beatError = e.message ?: "" }
    catch (e: Exception) { Ui.beatError = "No connection" }
}
@Composable fun Err(e: String) { if (e.isNotBlank()) Text(e, color = Color(0xFFFF5D6C), modifier = Modifier.padding(vertical = 6.dp)) }
@Composable fun Box2(content: @Composable ColumnScope.() -> Unit) = Card(Modifier.fillMaxWidth().padding(vertical = 6.dp), colors = CardDefaults.cardColors(containerColor = Panel)) { Column(Modifier.padding(14.dp), content = content) }

@Composable fun Root() {
    when { !Ui.authed -> AuthScreen(); else -> Tabs() }
}
@Composable fun AuthScreen() {
    var email by remember { mutableStateOf("") }; var pw by remember { mutableStateOf("") }; var err by remember { mutableStateOf("") }; var msg by remember { mutableStateOf("") }
    var reg by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope()
    Column(Modifier.padding(24.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Spacer(Modifier.height(40.dp)); Text("SAURABH DEVICE CONTROL", style = MaterialTheme.typography.headlineMedium); Text(if (reg) "Create owner account" else "Owner sign in")
        OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(pw, { pw = it }, label = { Text("Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        if (reg) Text("10+ characters with upper case, lower case and a number. Creating an account gives no one access to this phone.", style = MaterialTheme.typography.bodySmall)
        Err(err); if (msg.isNotBlank()) Text(msg, color = Color(0xFF2FD49A))
        Button(enabled = !busy, onClick = { busy = true; err = ""; scope.launch { try { if (reg) msg = bg { Api.register(email.trim(), pw) } else { bg { Api.login(email.trim(), pw) }; Ui.authed = true } } catch (e: Exception) { err = e.message ?: "Failed" }; busy = false } }) { Text(if (reg) "Create owner account" else "Owner sign in") }
        TextButton(onClick = { reg = !reg; err = ""; msg = "" }) { Text(if (reg) "Back to sign in" else "Create owner account") }
    }
}
@Composable fun PairScreen() {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }; var name by remember { mutableStateOf(android.os.Build.MODEL ?: "My phone") }; var err by remember { mutableStateOf("") }
    var scan by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }
    fun claim(c: String) { if (busy) return; busy = true; err = ""; scope.launch { try { val id = bg { Api.claim(c.trim(), name.trim(), Perms.deviceInfo(ctx)) }; Store.deviceId = id; Ui.deviceId = id; beat(ctx) } catch (e: Exception) { err = e.message ?: "Pairing failed" }; busy = false; scan = false } }
    val camPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) scan = true else err = "Camera permission was denied. Enter the code instead."; Ui.tick++ }
    Column(Modifier.padding(24.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Spacer(Modifier.height(30.dp)); Text("Pair this device", style = MaterialTheme.typography.headlineSmall)
        Text("In the web portal choose Add device, then scan the QR code or type the code. It works once, for 5 minutes. Pairing grants no permissions.")
        OutlinedTextField(name, { name = it }, label = { Text("Device name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (scan) { Box(Modifier.fillMaxWidth().height(280.dp)) { Scanner { claim(it.removePrefix("sdc://pair?code=")) } } }
        Button(onClick = { if (Perms.status(ctx, "camera") == "granted") scan = true else camPerm.launch(Manifest.permission.CAMERA) }) { Text("Scan QR code") }
        OutlinedTextField(code, { code = it }, label = { Text("Pairing code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Err(err); Button(enabled = code.length > 9 && !busy, onClick = { claim(code) }) { Text("Pair with code") }
        TextButton(onClick = { Store.clearAll(); Ui.authed = false }) { Text("Log out") }
    }
}
@Composable fun Scanner(onCode: (String) -> Unit) {
    val act = LocalContext.current as ComponentActivity
    AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
        val pv = PreviewView(c); val fut = ProcessCameraProvider.getInstance(c)
        fut.addListener({
            val prov = fut.get(); val prev = Preview.Builder().build().also { it.setSurfaceProvider(pv.surfaceProvider) }
            val an = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            val sc = BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
            an.setAnalyzer(ContextCompat.getMainExecutor(c)) { px ->
                val m = px.image
                if (m == null) px.close() else sc.process(InputImage.fromMediaImage(m, px.imageInfo.rotationDegrees))
                    .addOnSuccessListener { r -> r.firstOrNull()?.rawValue?.let(onCode) }.addOnCompleteListener { px.close() }
            }
            prov.unbindAll(); prov.bindToLifecycle(act, CameraSelector.DEFAULT_BACK_CAMERA, prev, an)
        }, ContextCompat.getMainExecutor(c)); pv })
}
@Composable fun CameraPreview() {
    val act = LocalContext.current as ComponentActivity
    AndroidView(modifier = Modifier.fillMaxWidth().height(260.dp), factory = { c ->
        val pv = PreviewView(c); val fut = ProcessCameraProvider.getInstance(c)
        fut.addListener({ val prov = fut.get(); val p = Preview.Builder().build().also { it.setSurfaceProvider(pv.surfaceProvider) }
            prov.unbindAll(); prov.bindToLifecycle(act, CameraSelector.DEFAULT_FRONT_CAMERA, p) }, ContextCompat.getMainExecutor(c)); pv },
        onRelease = { ProcessCameraProvider.getInstance(act).get().unbindAll() })
}
@Composable fun Tabs() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val names = listOf("Home", "Create Link", "Requests")
    Scaffold(containerColor = Navy, bottomBar = { NavigationBar(containerColor = Panel) {
        names.forEachIndexed { i, n -> NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = {}, label = { Text(n, maxLines = 1) }, alwaysShowLabel = true) }
    } }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState())) {
            when (tab) { 0 -> OwnerHome(); 1 -> ConsentScreen(); else -> ConsentHistoryScreen() }
        }
    }
}
@Composable fun OwnerHome() {
    Text("Owner dashboard", style = MaterialTheme.typography.headlineSmall)
    Box2 { Text("Create a temporary consent link and share it with the person who owns the other device.")
        Text("They can review each requested capability, approve only selected items, or decline. No access starts automatically.", style = MaterialTheme.typography.bodySmall) }
    Box2 { Text("Privacy safeguards", style = MaterialTheme.typography.titleMedium)
        Text("• Links expire after 15 minutes and can be answered once.\n• Maximum approved duration is 30 minutes.\n• Camera and microphone require a separate visible browser action and browser permission.\n• Files are only shared when the recipient chooses them.") }
}
@Composable fun ConsentScreen() {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var purpose by remember { mutableStateOf("Temporary support session requested by the device owner") }
    var duration by remember { mutableIntStateOf(10) }
    val options = listOf("location_once" to "One-time location", "selected_media" to "Recipient-selected files", "camera_live" to "Live camera (visible only)", "microphone_live" to "Live microphone (visible only)")
    var selected by remember { mutableStateOf(setOf("location_once")) }
    var link by remember { mutableStateOf("") }; var err by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    Text("Create consent link", style = MaterialTheme.typography.headlineSmall)
    OutlinedTextField(value = purpose, onValueChange = { purpose = it.take(180) }, label = { Text("Purpose") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
    Text("Permissions to request", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
    options.forEach { (key, label) -> Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = key in selected, onCheckedChange = { yes -> selected = if (yes) selected + key else selected - key })
        Text(label)
    } }
    Text("Maximum duration", style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(1,5,10,15,30).forEach { m -> FilterChip(selected = duration == m, onClick = { duration = m }, label = { Text("$m min") }) }
    }
    Err(err)
    Button(enabled = !busy && purpose.trim().length >= 5 && selected.isNotEmpty(), onClick = {
        busy = true; err = ""; link = ""
        scope.launch { try {
            val result = bg { Api.createConsent(purpose.trim(), selected.toList(), duration) }
            link = result.optString("url")
            if (link.isBlank()) link = BuildConfig.WEB_URL + "/#/consent/" + result.getString("token")
        } catch (e: Exception) { err = e.message ?: "Could not create link" } finally { busy = false } }
    }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Creating…" else "Create link") }
    if (link.isNotBlank()) Box2 {
        Text("Consent link created", style = MaterialTheme.typography.titleMedium)
        Text(link, style = MaterialTheme.typography.bodySmall)
        Button(onClick = { val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link); ctx.startActivity(Intent.createChooser(i, "Share consent link")) }) { Text("Share link") }
    }
}
@Composable fun ConsentHistoryScreen() {
    var rows by remember { mutableStateOf<JSONArray?>(null) }; var err by remember { mutableStateOf("") }; var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) { try { rows = bg { Api.myConsents() }; err = "" } catch (e: Exception) { err = e.message ?: "Could not load requests" } }
    Text("Recent consent requests", style = MaterialTheme.typography.headlineSmall); Err(err)
    if (rows == null) Text("Loading…") else if (rows!!.length() == 0) Text("No requests created yet.")
    else for (i in 0 until rows!!.length()) {
        val item = rows!!.getJSONObject(i)
        Box2 { Text(item.optString("purpose"), style = MaterialTheme.typography.titleMedium)
            Text("Status: " + item.optString("status"))
            Text("Requested: " + item.optJSONArray("requested")?.let { a -> (0 until a.length()).joinToString { a.getString(it) } })
            Text("Expires: " + item.optString("expires_at"), style = MaterialTheme.typography.bodySmall)
            if (item.optString("status") == "pending" || item.optString("status") == "approved") {
                TextButton(onClick = { CoroutineScope(Dispatchers.Main).launch { try { bg { Api.revokeConsent(item.getString("id")) }; tick++ } catch (e: Exception) { err = e.message ?: "Revoke failed" } } }) { Text("Revoke link") }
            }
        }
    }
    TextButton(onClick = { tick++ }) { Text("Refresh") }
}
@Composable fun Home() {
    val ctx = LocalContext.current; Ui.tick
    Text("This device", style = MaterialTheme.typography.headlineSmall)
    val ok = Ui.beatError.isBlank() && Ui.lastBeat != null
    Box2 { Text(if (ok) "● Connected" else "○ Not connected", color = if (ok) Color(0xFF2FD49A) else Color(0xFFFF5D6C)); Err(Ui.beatError)
        Text("Last check-in: " + (Ui.lastBeat?.let { ((System.currentTimeMillis() - it) / 1000).toString() + " s ago" } ?: "none yet"), style = MaterialTheme.typography.bodySmall) }
    val i = Perms.deviceInfo(ctx)
    Box2 { listOf("manufacturer" to "Manufacturer", "model" to "Model", "os_version" to "Android", "app_version" to "App version", "screen" to "Screen", "battery_pct" to "Battery %", "storage_free_mb" to "Free storage (MB)").forEach { (k, l) -> Text("$l: ${i.opt(k) ?: "not reported"}") } }
    Text("Nothing is shared with an admin unless you grant a permission and start a feature yourself.", style = MaterialTheme.typography.bodySmall)
}
@Composable fun PermissionsScreen() {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); Ui.tick
    val l = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { scope.launch { runCatching { bg { Perms.report(ctx) } }; Ui.tick++ } }
    Text("Permission center", style = MaterialTheme.typography.headlineSmall)
    Perms.KEYS.forEach { k -> val s = Perms.status(ctx, k)
        Box2 { Text(k.replaceFirstChar { it.uppercase() } + ": " + s, style = MaterialTheme.typography.titleMedium); Text(Perms.PURPOSE[k]!!, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (s != "granted") Button(onClick = { val r = Perms.toRequest(k); if (r.isNotEmpty()) l.launch(r) }) { Text(if (s == "limited") "Allow all" else "Allow") }
                TextButton(onClick = { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { Text(if (s == "granted" || s == "limited") "Revoke in settings" else "App settings") } } } }
    Text("Changes you make here or in Android settings are reported to your account automatically.", style = MaterialTheme.typography.bodySmall)
}
@Composable fun MediaScreen() {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); Ui.tick; var err by remember { mutableStateOf("") }
    val infos by WorkManager.getInstance(ctx).getWorkInfosForUniqueWorkFlow(SyncWorker.NAME).collectAsState(emptyList())
    val w = infos.firstOrNull(); val running = w != null && !w.state.isFinished
    val done = w?.progress?.getInt("done", 0) ?: 0; val total = w?.progress?.getInt("total", 0) ?: 0
    var uploaded by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(w?.state, Ui.tick) { uploaded = runCatching { bg { val a = Api.myMedia(); (0 until a.length()).map { a.getJSONObject(it).getString("file_name") } } }.getOrDefault(emptyList()) }
    fun act(f: () -> Unit) { err = ""; scope.launch { try { bg(f); Ui.tick++ } catch (e: Exception) { err = e.message ?: "Failed" } } }
    val st = Perms.status(ctx, "media")
    Text("Media sync", style = MaterialTheme.typography.headlineSmall)
    Box2 { Text("Media permission: $st"); Text("Only the photos and videos Android lets this app see are used (limited access respected). Nothing uploads until you tap Start.", style = MaterialTheme.typography.bodySmall)
        Err(err)
        if (running) { LinearProgressIndicator(progress = { if (total > 0) done.toFloat() / total else 0f }, Modifier.fillMaxWidth().padding(vertical = 8.dp)); Text("Uploading $done of $total")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { act { Store.jobId?.let { Api.patchJob(it, "paused") }; SyncWorker.cancel(ctx) } }) { Text("Pause") }
                Button(onClick = { act { Store.jobId?.let { Api.patchJob(it, "cancelled") }; SyncWorker.cancel(ctx) } }) { Text("Stop") } } }
        else { val job = Store.jobId
            Button(enabled = st != "denied", onClick = { act { val items = SyncWorker.pending(ctx); val id = Api.createJob(Store.deviceId!!, items.size); Store.jobId = id; SyncWorker.enqueue(ctx) } }) { Text("Start sync") }
            if (job != null) TextButton(onClick = { act { Api.patchJob(job, "running"); SyncWorker.enqueue(ctx) } }) { Text("Resume paused sync") } } }
    Text("Uploaded copies (${uploaded.size}). Delete them any time in the web portal.", style = MaterialTheme.typography.bodySmall); uploaded.take(30).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
}
@Composable fun SessionsScreen() {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); var list by remember { mutableStateOf<List<JSONObject>>(emptyList()) }; var err by remember { mutableStateOf("") }
    var me by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { while (true) { try { list = bg { val a = Api.sessions(); (0 until a.length()).map { a.getJSONObject(it) } }; err = "" } catch (e: Exception) { err = e.message ?: "" }; delay(5000) } }
    fun call(f: () -> Unit, after: () -> Unit = {}) { scope.launch { try { bg(f); after() } catch (e: Exception) { err = e.message ?: "Failed" } } }
    Text("Assistance sessions", style = MaterialTheme.typography.headlineSmall); Err(err)
    val active = list.firstOrNull { it.getString("status") == "active" }
    if (active != null) Box2 { Text("● ${active.getString("kind")} session is live", color = Color(0xFFFF5D6C), style = MaterialTheme.typography.titleMedium)
        if (active.getString("kind") == "camera" && Perms.status(ctx, "camera") == "granted") CameraPreview()
        Button(onClick = { val id = active.getString("id"); ctx.stopService(Intent(ctx, SessionService::class.java)); call({ Api.end(id) }) }) { Text("End session now") } }
    if (list.isEmpty()) Text("No requests. If an admin asks for a session, you can approve or deny it here.")
    list.filter { it.getString("status") in listOf("requested", "approved") }.forEach { s -> val id = s.getString("id"); val kind = s.getString("kind")
        Box2 { Text("${kind.replaceFirstChar { it.uppercase() }} session - ${s.getString("status")}", style = MaterialTheme.typography.titleMedium)
            if (s.getString("status") == "requested") { Text("An admin is asking to start a $kind session on this phone. Nothing starts unless you approve.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button(onClick = { call({ Api.decide(id, true) }) }) { Text("Approve") }; OutlinedButton(onClick = { call({ Api.decide(id, false) }) }) { Text("Deny") } } }
            else { val blocked = Perms.status(ctx, "notifications") != "granted" || Perms.status(ctx, kind) != "granted"
                if (blocked) Text("Allow notifications and $kind permission in the Permissions tab so the session indicator can show.", style = MaterialTheme.typography.bodySmall)
                Button(enabled = !blocked, onClick = { call({ Api.start(id) }, { ContextCompat.startForegroundService(ctx, Intent(ctx, SessionService::class.java).putExtra("sid", id).putExtra("kind", kind)) }) }) { Text("Start session") }
                OutlinedButton(onClick = { call({ Api.end(id) }) }) { Text("Cancel") } } } }
    Text("Note: this version covers approval, indicator and local preview. Live video streaming to the admin (WebRTC) is not built yet.", style = MaterialTheme.typography.bodySmall)
}
@Composable fun SettingsScreen() {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); var err by remember { mutableStateOf("") }; var confirm by remember { mutableStateOf(false) }; var del by remember { mutableStateOf("") }
    fun wipeLocal() { SyncWorker.cancel(ctx); ctx.stopService(Intent(ctx, SessionService::class.java)) }
    Text("Security and account", style = MaterialTheme.typography.headlineSmall); Err(err)
    Box2 { Text("Disconnect this device"); Text("Stops sync, ends any session and removes the device from your account.", style = MaterialTheme.typography.bodySmall)
        Button(onClick = { scope.launch { try { bg { Api.disconnect(Store.deviceId!!) }; wipeLocal(); Store.deviceId = null; Store.jobId = null; Store.reported = null; Ui.deviceId = null } catch (e: Exception) { err = e.message ?: "Failed" } } }) { Text("Disconnect now") } }
    Box2 { Text("Log out"); Text("Tokens are removed from this phone.", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { wipeLocal(); Store.access = null; Store.refresh = null; Ui.authed = false }) { Text("Log out") } }
    Box2 { Text("Delete account"); Text("Permanently deletes your account, devices, logs and uploaded media.", style = MaterialTheme.typography.bodySmall)
        if (!confirm) OutlinedButton(onClick = { confirm = true }) { Text("Delete account...") } else { OutlinedTextField(del, { del = it }, label = { Text("Type DELETE") }, singleLine = true)
            Button(enabled = del == "DELETE", onClick = { scope.launch { try { bg { Api.deleteAccount() }; wipeLocal(); Store.clearAll(); Ui.deviceId = null; Ui.authed = false } catch (e: Exception) { err = e.message ?: "Failed" } } }) { Text("Delete everything") } } }
}
