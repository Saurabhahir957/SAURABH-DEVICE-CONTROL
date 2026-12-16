package com.saurabh.sdc

import android.content.Context
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.provider.Settings
import android.app.AppOpsManager
import android.content.pm.PackageManager
import android.os.Process
import android.os.Build
import android.app.usage.UsageStatsManager
import android.icu.util.Calendar
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.activity.compose.rememberLauncherForActivityResult
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val AppBg = Premium.Ink
private val AppPanel = Premium.Glass
private val AppBlue = Premium.Blue

private suspend fun <T> onIo(block: () -> T): T = withContext(Dispatchers.IO) { block() }

@Composable
fun ParentFamilyApp() {
    var authenticated by remember { mutableStateOf(!Store.access.isNullOrBlank()) }
    var welcomed by remember { mutableStateOf(false) }
    val screen = when { !authenticated -> 0; !welcomed -> 1; else -> 2 }
    AnimatedContent(targetState = screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "parent-app-navigation") { target ->
        when (target) {
            0 -> AuthPanel("SDC Parent", onAuthenticated = { authenticated = true; welcomed = false })
            1 -> PremiumWelcomeScreen("PARENT CONSOLE", "Your family, clearly connected.", "Manage invitations, review approved device information and stay in control of family connections.", onContinue = { welcomed = true })
            else -> ParentDashboard(onLogout = { FamilyApi.logout(); authenticated = false; welcomed = false })
        }
    }
}

@Composable
fun ChildFamilyApp() {
    val context = LocalContext.current
    var authenticated by remember { mutableStateOf(!Store.access.isNullOrBlank()) }
    var welcomed by remember { mutableStateOf(false) }
    val screen = when { !authenticated -> 0; !welcomed -> 1; else -> 2 }
    AnimatedContent(targetState = screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "child-app-navigation") { target ->
        when (target) {
            0 -> AuthPanel("SDC Child Guardian", onAuthenticated = { authenticated = true; welcomed = false })
            1 -> PremiumWelcomeScreen("CHILD COMPANION", "Your device. Your choices.", "Review family connections, manage your permissions and choose what information you share.", onContinue = { welcomed = true })
            else -> ChildDashboard(onLogout = { DailyScreenTimeSync.disable(context); DeviceStatusSync.disable(context); FamilyApi.logout(); authenticated = false; welcomed = false })
        }
    }
}



@Composable
private fun PremiumWelcomeScreen(kicker: String, headline: String, description: String, onContinue: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        PremiumBrandMark()
        Spacer(Modifier.height(34.dp))
        PremiumEyebrow(kicker)
        Spacer(Modifier.height(12.dp))
        Text(headline, style = MaterialTheme.typography.headlineSmall, color = Premium.Text)
        Spacer(Modifier.height(12.dp))
        Text(description, style = MaterialTheme.typography.bodyLarge, color = Premium.Muted)
        Spacer(Modifier.height(28.dp))
        PremiumCard {
            Text("Designed around clarity and consent", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text("Every section is clearly labelled. You stay informed about account status, connected devices and sharing permissions.", color = Premium.Muted)
        }
        Spacer(Modifier.height(22.dp))
        PremiumPrimaryButton("Continue to dashboard", true, onContinue)
    }
}
@Composable
private fun AuthPanel(title: String, onAuthenticated: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var registering by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 30.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Spacer(Modifier.height(28.dp))
        PremiumBrandMark()
        PremiumEyebrow("SECURE FAMILY PLATFORM")
        Text("Welcome back", style = MaterialTheme.typography.headlineMedium, color = Premium.Text)
        Text("A clearer, safer way to stay connected. Sign in to continue to $title.", color = Premium.Muted, style = MaterialTheme.typography.bodyLarge)
        PremiumCard {
            PremiumSectionHeader("ACCOUNT ACCESS", "Sign in to your space", "Your credentials stay within the secure sign-in flow.")
            OutlinedTextField(email, { email = it }, label = { Text("Email address") }, singleLine = true, shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Premium.Blue, unfocusedBorderColor = Premium.Edge, focusedLabelColor = Premium.Blue, cursorColor = Premium.Blue))
            OutlinedTextField(
                password, { password = it }, label = { Text("Password") }, singleLine = true,
                visualTransformation = if (passwordVisible) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = { TextButton(onClick = { passwordVisible = !passwordVisible }) { Text(if (passwordVisible) "HIDE" else "SHOW") } },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(15.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Premium.Blue, unfocusedBorderColor = Premium.Edge, focusedLabelColor = Premium.Blue, cursorColor = Premium.Blue)
            )
            if (message.isNotBlank()) Text(message, color = if (message.contains("failed", true) || message.contains("invalid", true)) Premium.Bad else Premium.Blue)
            Spacer(Modifier.height(10.dp))
            PremiumPrimaryButton(
                text = if (busy) "Please wait…" else if (registering) "Create account" else "Sign in securely",
                enabled = !busy && email.contains("@") && password.length >= 10
            ) {
                busy = true; message = ""
                scope.launch {
                    try {
                        if (registering) {
                            message = onIo { Api.register(email.trim(), password) }
                            registering = false
                        } else {
                            onIo { Api.login(email.trim(), password) }
                            onAuthenticated()
                        }
                    } catch (e: Exception) { message = e.message ?: "Authentication failed" }
                    finally { busy = false }
                }
            }
            TextButton(onClick = { registering = !registering; message = "" }) {
                Text(if (registering) "Already registered? Sign in" else "New here? Create an account")
            }
        }
        Text("Password must contain at least 10 characters, uppercase, lowercase and a number.", color = Premium.Muted, style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("●", color = Premium.Good)
            Spacer(Modifier.width(8.dp))
            Text("Your account is protected by secure sign-in.", color = Premium.Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}
@Composable
private fun ParentDashboard(onLogout: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var invite by remember { mutableStateOf<JSONObject?>(null) }
    var links by remember { mutableStateOf(JSONArray()) }
    var selectedLink by remember { mutableStateOf("") }
    var devices by remember { mutableStateOf(JSONArray()) }
    var permissions by remember { mutableStateOf(JSONArray()) }
    var screenTimeConsents by remember { mutableStateOf(JSONArray()) }
    var resourceConsents by remember { mutableStateOf(JSONArray()) }
    var reports by remember { mutableStateOf(JSONArray()) }
    var checkins by remember { mutableStateOf(JSONArray()) }
    var notifications by remember { mutableStateOf(JSONArray()) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var unlinkingId by remember { mutableStateOf("") }
    var cloudNotice by remember { mutableStateOf("") }
    var cloudTagline by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    fun loadLinks() {
        scope.launch {
            try {
                val result = onIo { FamilyApi.links() }
                links = result.optJSONArray("parent_links") ?: JSONArray()
                notifications = onIo { FamilyApi.notifications() }
            } catch (e: Exception) { message = e.message ?: "Could not load family dashboard" }
        }
    }
    fun loadChild(id: String) {
        selectedLink = id
        scope.launch {
            try {
                val result = onIo { FamilyApi.devices(id) }
                devices = result.optJSONArray("devices") ?: JSONArray()
                permissions = result.optJSONArray("permissions") ?: JSONArray()
                screenTimeConsents = result.optJSONArray("screen_time_consents") ?: JSONArray()
                resourceConsents = result.optJSONArray("resource_consents") ?: JSONArray()
                reports = onIo { FamilyApi.screenTime(id) }
                checkins = onIo { FamilyApi.checkins(id) }
                message = ""
            } catch (e: Exception) { message = e.message ?: "Could not load child details" }
        }
    }
    LaunchedEffect(selectedLink) {
        if (selectedLink.isNotBlank()) {
            while (true) {
                delay(30_000)
                val activeId = selectedLink
                try {
                    val result = onIo { FamilyApi.devices(activeId) }
                    devices = result.optJSONArray("devices") ?: JSONArray()
                    resourceConsents = result.optJSONArray("resource_consents") ?: JSONArray()
                } catch (_: Exception) {
                    // Keep the last successful status visible during temporary network loss.
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        loadLinks()
        try { val config = onIo { FamilyApi.remoteConfig() }; cloudNotice = config.optJSONObject("messages")?.optString("dashboardNotice").orEmpty(); cloudTagline = config.optJSONObject("brand")?.optString("tagline").orEmpty() }
        catch (_: Exception) { cloudNotice = "" }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PremiumDashboardHeader(
            role = "PARENT CONSOLE",
            headline = "Family dashboard",
            subtitle = cloudTagline.ifBlank { "Create trusted family links, review approved device information and manage permissions with clarity." },
            firstLabel = "Linked children",
            firstValue = links.length().toString(),
            secondLabel = "Notifications",
            secondValue = notifications.length().toString()
        )
        if (cloudNotice.isNotBlank()) PremiumCard { Text(cloudNotice, color = Premium.Text) }
        PremiumSectionHeader("OVERVIEW", "Your family space", "Manage invitations, linked devices and account activity in one place.")
        PremiumSectionHeader("CONNECTIONS", "Connect a child account", "Create a one-time invitation that the child accepts on their own device.")
        Card(colors = CardDefaults.cardColors(containerColor = AppPanel), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Link a child account", style = MaterialTheme.typography.titleLarge)
                Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    busy = true; message = ""
                    scope.launch {
                        try { invite = onIo { FamilyApi.createInvite() }; message = "Invitation created. It expires in 10 minutes." }
                        catch (e: Exception) { message = e.message ?: "Could not create invitation" }
                        finally { busy = false }
                    }
                }) { Text(if (busy) "Creating…" else "Create QR invitation") }
                invite?.let { data ->
                    val token = data.optString("token")
                    val qr = remember(token) { makeQr(token) }
                    qr?.let { Image(it.asImageBitmap(), "One-time family invitation QR", Modifier.size(190.dp).align(Alignment.CenterHorizontally)) }
                    Text("One-time code: $token", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("SDC one-time invitation code", token))
                        message = "One-time code copied. It expires in 10 minutes."
                    }) { Text("Copy one-time code") }
                    Text("Expires: " + data.optString("expires_at"), style = MaterialTheme.typography.bodySmall)
                    Button(modifier = Modifier.fillMaxWidth(), onClick = {
                        val share = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "SDC family invitation code: $token") }
                        context.startActivity(Intent.createChooser(share, "Share family invitation"))
                    }) { Text("Share invitation code") }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            PremiumSectionHeader("FAMILY", "Linked children", "Open a connection to review the information that has been approved.")
            TextButton(onClick = { loadLinks() }) { Text("Refresh") }
        }
        if (links.length() == 0) Text("No child account linked yet.")
        for (i in 0 until links.length()) {
            val link = links.optJSONObject(i) ?: JSONObject()
            val id = link.optString("id")
            Card(colors = CardDefaults.cardColors(containerColor = AppPanel), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Child account · " + link.optString("child_user_id").take(8), style = MaterialTheme.typography.titleMedium)
                    Text("Status: " + link.optString("status") + " · Linked: " + link.optString("accepted_at"))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { loadChild(id) }) { Text("Open dashboard") }
                        TextButton(enabled = unlinkingId.isBlank(), onClick = {
                            unlinkingId = id
                            message = "Ending family link…"
                            scope.launch {
                                try {
                                    onIo { FamilyApi.revokeLink(id) }
                                    links = JSONArray((0 until links.length()).mapNotNull { index ->
                                        links.optJSONObject(index)?.takeIf { it.optString("id") != id }
                                    })
                                    if (selectedLink == id) {
                                        selectedLink = ""
                                        devices = JSONArray(); permissions = JSONArray()
                                        screenTimeConsents = JSONArray(); resourceConsents = JSONArray(); reports = JSONArray(); checkins = JSONArray()
                                    }
                                    message = "Family link ended. Access has been revoked."
                                    loadLinks()
                                } catch (e: Exception) {
                                    message = e.message ?: "Could not unlink. Check your connection and retry."
                                } finally { unlinkingId = "" }
                            }
                        }) { Text(if (unlinkingId == id) "Unlinking…" else "Unlink") }
                    }
                }
            }
        }

        if (selectedLink.isNotBlank()) {
            PremiumSectionHeader("DEVICE OVERVIEW", "Child device details", "Only information shared by the linked child account appears here.")
            if (devices.length() == 0) Text("No device registered on this child account.")
            for (i in 0 until devices.length()) {
                val d = devices.optJSONObject(i) ?: JSONObject()
                Card(colors = CardDefaults.cardColors(containerColor = AppPanel), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(d.optString("name"), style = MaterialTheme.typography.titleMedium)
                        Text(d.optString("manufacturer") + " " + d.optString("model") + " · Android " + d.optString("os_version"))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PremiumFeatureTile("Battery", if (d.isNull("battery_pct")) "Not reported" else d.optInt("battery_pct").toString() + "% · auto sync", "🔋", Modifier.weight(1f))
                            PremiumFeatureTile("Storage", d.optLong("storage_free_mb").toString() + " MB free", "▣", Modifier.weight(1f))
                        }
                        Text("Last update: " + d.optString("last_seen_at"))
                        Text("Connection: " + if (d.optBoolean("approved")) "Registered" else "Pending")
                    }
                }
            }
            Text("Permission status", style = MaterialTheme.typography.titleMedium)
            for (i in 0 until permissions.length()) {
                val p = permissions.optJSONObject(i) ?: JSONObject()
                Text(p.optString("permission") + ": " + p.optString("status") + " · " + p.optString("updated_at"))
            }
            Text("Optional resource-sharing approvals", style = MaterialTheme.typography.titleSmall)
            if (resourceConsents.length() == 0) Text("No Camera, Contacts, Gallery or Screen Sharing approvals recorded.")
            for (i in 0 until resourceConsents.length()) {
                val consent = resourceConsents.optJSONObject(i) ?: JSONObject()
                Text("Device " + consent.optString("device_id").take(8) + " · " + consent.optString("resource") + " · " + consent.optString("status") + " · " + consent.optString("updated_at"))
            }
            Text("Daily screen-time consent", style = MaterialTheme.typography.titleSmall)
            if (screenTimeConsents.length() == 0) Text("No child approval recorded yet.")
            for (i in 0 until screenTimeConsents.length()) {
                val consent = screenTimeConsents.optJSONObject(i) ?: JSONObject()
                Text("Device " + consent.optString("device_id").take(8) + " · " + consent.optString("status") + " · " + consent.optString("updated_at"))
            }
            Text("Daily screen-time totals", style = MaterialTheme.typography.titleMedium)
            if (reports.length() == 0) Text("No screen-time report yet. Child must enable Usage Access and choose to sync a daily total.")
            for (i in 0 until reports.length()) {
                val item = reports.optJSONObject(i) ?: JSONObject()
                Text(item.optString("report_date") + " · " + item.optInt("total_minutes") + " minutes")
            }
            Text("Child check-ins", style = MaterialTheme.typography.titleMedium)
            if (checkins.length() == 0) Text("No check-ins yet.")
            for (i in 0 until checkins.length()) {
                val item = checkins.optJSONObject(i) ?: JSONObject()
                Text(item.optString("message") + " · " + item.optString("created_at"))
            }
            TextButton(onClick = { loadChild(selectedLink) }) { Text("Refresh child details") }
        }

        PremiumSectionHeader("ACTIVITY", "Notifications (" + notifications.length() + ")")
        for (i in 0 until notifications.length()) {
            val n = notifications.optJSONObject(i) ?: JSONObject()
            Card(colors = CardDefaults.cardColors(containerColor = AppPanel), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(n.optString("title"), style = MaterialTheme.typography.titleSmall)
                    Text(n.optString("body"))
                    Text(n.optString("created_at"), style = MaterialTheme.typography.bodySmall)
                    if (n.isNull("read_at")) TextButton(onClick = {
                        scope.launch {
                            try { onIo { FamilyApi.markNotificationRead(n.optString("id")) }; loadLinks() }
                            catch (e: Exception) { message = e.message ?: "Could not mark notification as read" }
                        }
                    }) { Text("Mark as read") } else Text("Read", color = AppBlue)
                }
            }
        }
        if (showSettings) {
            Card(colors = CardDefaults.cardColors(containerColor = AppPanel)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Account and security", style = MaterialTheme.typography.titleMedium)
                    Text("Account settings and security history")
                    Button(onClick = {
                        scope.launch { try { val s = onIo { FamilyApi.security() }; message = "Security events loaded: " + s.optJSONArray("logins")?.length().orZero() } catch (e: Exception) { message = e.message ?: "Security details unavailable" } }
                    }) { Text("Load security history") }
                    TextButton(onClick = { showDeleteDialog = true }) { Text("Delete account and data", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { onLogout() }) { Text("Sign out") }
                }
            }
        }
        TextButton(onClick = { showSettings = !showSettings }) { Text(if (showSettings) "Hide account settings" else "Account settings") }
        if (message.isNotBlank()) Text(message, color = AppBlue)
    }
    if (showDeleteDialog) DeleteAccountDialog(
        busy = busy,
        onDismiss = { if (!busy) showDeleteDialog = false },
        onConfirm = {
            busy = true
            scope.launch {
                try { onIo { FamilyApi.deleteAccount() }; onLogout() }
                catch (e: Exception) { message = e.message ?: "Account deletion failed" }
                finally { busy = false; showDeleteDialog = false }
            }
        }
    )
}

private fun normalizeInvitationCode(raw: String): String {
    val text = raw.trim()
    val fromUri = runCatching {
        if (text.contains("://")) {
            val uri = android.net.Uri.parse(text)
            uri.getQueryParameter("token")
                ?: uri.getQueryParameter("code")
                ?: uri.lastPathSegment
        } else null
    }.getOrNull()
    val candidate = fromUri ?: text.substringAfterLast(':', text)
    return candidate.trim().trim('"', '\'').filterNot { it.isWhitespace() }
}

@Composable
private fun ChildDashboard(onLogout: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var inviteCode by remember { mutableStateOf("") }
    var childLinks by remember { mutableStateOf(JSONArray()) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var deviceId by remember { mutableStateOf(Store.deviceId ?: "") }
    var usageAccess by remember { mutableStateOf(UsageAccess.hasAccess(context)) }
    var dailyAutoShare by remember { mutableStateOf(Store.dailyScreenTimeSync) }
    var screenTimeConsent by remember { mutableStateOf(false) }
    var resourceConsents by remember { mutableStateOf(JSONArray()) }
    var cloudNotice by remember { mutableStateOf("") }
    var cloudTagline by remember { mutableStateOf("") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    val qrScanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        if (!result.contents.isNullOrBlank()) {
            inviteCode = normalizeInvitationCode(result.contents)
            message = if (inviteCode.length in 40..60)
                "QR scanned successfully. Check the code, then tap Accept invitation & connect."
            else "This QR does not contain a valid SDC invitation code. Ask the parent to create a fresh QR."
        } else {
            message = "QR scan cancelled. You can enter the one-time code manually."
        }
    }

    fun refreshLinks() {
        scope.launch {
            try {
                childLinks = onIo { FamilyApi.links() }.optJSONArray("child_links") ?: JSONArray()
                usageAccess = UsageAccess.hasAccess(context)
                dailyAutoShare = Store.dailyScreenTimeSync
                screenTimeConsent = if (deviceId.isNotBlank()) onIo { FamilyApi.screenTimeConsent(deviceId).optString("status") == "granted" } else false
                resourceConsents = if (deviceId.isNotBlank()) onIo { FamilyApi.resourceConsents(deviceId) } else JSONArray()
            } catch (e: Exception) { message = e.message ?: "Could not refresh family status" }
        }
    }
    LaunchedEffect(Unit) {
        DeviceStatusSync.enable(context)
        refreshLinks()
        try { val config = onIo { FamilyApi.remoteConfig() }; cloudNotice = config.optJSONObject("messages")?.optString("dashboardNotice").orEmpty(); cloudTagline = config.optJSONObject("brand")?.optString("tagline").orEmpty() }
        catch (_: Exception) { cloudNotice = "" }
    }

    val activeLinks = (0 until childLinks.length()).count { childLinks.optJSONObject(it)?.optString("status") == "active" }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PremiumDashboardHeader(
            role = "CHILD COMPANION",
            headline = "Your device. Your choices.",
            subtitle = cloudTagline.ifBlank { "See your connection status, review permissions and decide what information you share." },
            firstLabel = "Family connections",
            firstValue = activeLinks.toString(),
            secondLabel = "Device registered",
            secondValue = if (deviceId.isBlank()) "No" else "Yes"
        )
        if (cloudNotice.isNotBlank()) PremiumCard { Text(cloudNotice, color = Premium.Text) }
        PremiumSectionHeader("QUICK OVERVIEW", "Device features", "Each feature has its own status card. Unavailable features are clearly marked.")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PremiumFeatureTile("Battery", "Automatic status sync", "🔋", Modifier.weight(1f))
            PremiumFeatureTile("Location", "Not available in this build", "⌖", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PremiumFeatureTile("Gallery", "Consent control", "▧", Modifier.weight(1f))
            PremiumFeatureTile("Camera", "Consent control", "◎", Modifier.weight(1f))
        }
        PremiumSectionHeader("YOUR SPACE", "Device & sharing controls", "Your device, your permissions and your decisions.")
        Card(colors = CardDefaults.cardColors(containerColor = AppPanel), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PremiumSectionHeader("CONNECTION", "Family connection status")
                Text(if (activeLinks > 0) "Family link active — $activeLinks parent account(s) connected. This does not mean live device monitoring is running." else "Not connected — no parent account is linked.")
                Text("This status remains visible. You can review and end each family link below.")
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = AppPanel), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PremiumSectionHeader("FAMILY LINK", "Connect to a parent", "Scan a one-time QR invitation or enter the code you received.")
                Button(modifier = Modifier.fillMaxWidth(), onClick = {
                    qrScanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt("Scan your parent's SDC invitation").setBeepEnabled(false).setOrientationLocked(false))
                }) { Text("Scan parent QR invitation") }
                OutlinedTextField(
                    inviteCode,
                    { inviteCode = it },
                    label = { Text("Or enter one-time invitation code") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Button(enabled = !busy && inviteCode.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                    val code = normalizeInvitationCode(inviteCode)
                    if (code.length !in 40..60) {
                        message = "Invalid invitation code. Paste the full one-time code or scan the parent's QR again."
                    } else {
                        busy = true
                        message = "Connecting securely… please wait."
                        scope.launch {
                            try {
                                val accepted = onIo { FamilyApi.acceptInvite(code) }
                                inviteCode = ""
                                message = if (accepted.optString("status") == "active")
                                    "Connected successfully! Your family link is active. You can end it any time."
                                else "Invitation accepted. Refreshing family connection status…"
                                refreshLinks()
                            } catch (e: Exception) {
                                message = when (e) {
                                    is Api.ApiError -> when (e.code) {
                                        400 -> e.message ?: "Use a separate Child account to accept this invitation."
                                        401 -> "Session expired. Sign out and sign in to the Child account again."
                                        410 -> "This invitation has expired or was already used. Ask the parent to create a new QR/code."
                                        else -> "Connection failed (" + e.code + "): " + (e.message ?: "Please try again.")
                                    }
                                    else -> e.message ?: "Could not connect. Check your internet and try again."
                                }
                            } finally { busy = false }
                        }
                    }
                }) { Text(if (busy) "Connecting…" else "Accept invitation & connect") }
                if (message.isNotBlank()) {
                    Text(message, color = if (message.contains("failed", true) || message.contains("invalid", true) || message.contains("expired", true) || message.contains("error", true)) MaterialTheme.colorScheme.error else AppBlue)
                }
                Text("Accept only an invitation from a parent or guardian you know.")
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = AppPanel), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PremiumSectionHeader("DEVICE", "This device", "Register this phone to share its basic device status.")
                Text(if (deviceId.isBlank()) "This phone is not registered yet." else "Device linked · ID " + deviceId.take(8))
                Button(enabled = !busy && deviceId.isBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val info = onIo { Perms.deviceInfo(context) }
                            val registered = onIo { FamilyApi.registerDevice(Build.MANUFACTURER + " " + Build.MODEL, info) }
                            deviceId = registered.optString("id"); Store.deviceId = deviceId
                            onIo { FamilyApi.heartbeat(deviceId, Perms.deviceInfo(context)) }
                            DeviceStatusSync.enable(context)
                            message = "This phone is registered. Basic device status will sync automatically."
                            refreshLinks()
                        } catch (e: Exception) { message = e.message ?: "Device registration failed" }
                        finally { busy = false }
                    }
                }) { Text("Register this phone") }
                Text("Basic device status syncs automatically in the background. Android may delay background work to protect battery life.", color = Premium.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = AppPanel), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PremiumSectionHeader("PRIVACY", "Permission centre", "You decide which optional information can be shared.")
                Text("You decide what this phone shares. Your choice is saved to your account and shown on the linked parent's dashboard.")
                Text("Camera, Contacts, Gallery and Screen Sharing", style = MaterialTheme.typography.titleMedium)
                Text("These switches record your choice only. They do not activate the camera, read contacts, upload photos or start screen capture. Those features are not implemented in this app build.")
                val shareResources = listOf(
                    "camera" to "Camera session requests",
                    "contacts" to "Contacts sharing",
                    "gallery" to "Selected photo sharing",
                    "screen_sharing" to "Screen sharing sessions"
                )
                for ((resource, label) in shareResources) {
                    val allowed = (0 until resourceConsents.length()).any { index ->
                        val row = resourceConsents.optJSONObject(index) ?: JSONObject()
                        row.optString("resource") == resource && row.optString("status") == "granted"
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                            Text(if (allowed) "Consent approved" else "Not approved", style = MaterialTheme.typography.bodySmall, color = if (allowed) Premium.Good else Premium.Muted)
                        }
                        Switch(
                            checked = allowed,
                            enabled = !busy && deviceId.isNotBlank() && (allowed || activeLinks > 0),
                            onCheckedChange = { enabled ->
                                busy = true
                                scope.launch {
                                    try {
                                        onIo { FamilyApi.setResourceConsent(deviceId, resource, enabled) }
                                        resourceConsents = onIo { FamilyApi.resourceConsents(deviceId) }
                                        message = if (enabled) "$label approved. No capture or transfer starts automatically." else "$label consent revoked."
                                    } catch (e: Exception) { message = e.message ?: "Could not update sharing consent." }
                                    finally { busy = false }
                                }
                            }
                        )
                    }
                }
                if (deviceId.isBlank()) Text("Register this phone before changing resource-sharing preferences.", color = AppBlue)
                else if (activeLinks == 0) Text("Connect to a parent before granting sharing approval. You can always revoke an existing approval.", color = AppBlue)
                Text("You can revoke any approval at any time. Android system permission prompts and visible session controls will still be required when those features are implemented.", style = MaterialTheme.typography.bodySmall)
                Text("Daily screen-time total", style = MaterialTheme.typography.titleMedium)
                Text("Shares one total number of minutes per day only. It does not share app names, websites, messages, photos or activity details.")
                Text("Approval: " + if (screenTimeConsent) "Allowed" else "Not allowed")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !busy && deviceId.isNotBlank() && activeLinks > 0 && !screenTimeConsent,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    onIo { FamilyApi.setScreenTimeConsent(deviceId, true) }
                                    screenTimeConsent = true
                                    message = "You allowed sharing of the daily screen-time total. Automatic sharing remains off until you enable it."
                                } catch (e: Exception) { message = e.message ?: "Could not save permission" }
                                finally { busy = false }
                            }
                        }
                    ) { Text("Allow") }
                    OutlinedButton(
                        enabled = !busy && deviceId.isNotBlank() && screenTimeConsent,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    onIo { FamilyApi.setScreenTimeConsent(deviceId, false) }
                                    DailyScreenTimeSync.disable(context)
                                    dailyAutoShare = false
                                    screenTimeConsent = false
                                    message = "Permission declined/revoked. Screen-time sharing is stopped."
                                } catch (e: Exception) { message = e.message ?: "Could not update permission" }
                                finally { busy = false }
                            }
                        }
                    ) { Text("Decline / Revoke") }
                }
                if (deviceId.isBlank()) Text("Register this phone first to manage permissions.", color = AppBlue)
                else if (activeLinks == 0) Text("Connect to a parent account before allowing sharing.", color = AppBlue)
                Text("You can change this decision any time.", style = MaterialTheme.typography.bodySmall)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = AppPanel), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PremiumSectionHeader("WELLBEING", "Screen-time summary", "Optional daily totals only; no app names or activity details.")
                Text(if (usageAccess) "Usage Access is enabled." else "Usage Access is off. Enable it in Android Settings before sharing a total.")
                Text(if (screenTimeConsent) "Your Permission Centre approval is active." else "Permission Centre approval is required before any total can be shared.")
                Button(modifier = Modifier.fillMaxWidth(), onClick = {
                    context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                }) { Text("Open Usage Access settings") }
                OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                    usageAccess = UsageAccess.hasAccess(context)
                    message = if (usageAccess) "Usage Access permission is enabled." else "Usage Access is still off. No screen-time report can be sent."
                }) { Text("Refresh permission status") }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Automatically share one daily total", style = MaterialTheme.typography.titleSmall)
                        Text("Optional · only total minutes, no app names or activity details.", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = dailyAutoShare,
                        enabled = dailyAutoShare || (deviceId.isNotBlank() && usageAccess && screenTimeConsent && activeLinks > 0),
                        onCheckedChange = { enabled ->
                            dailyAutoShare = enabled
                            if (enabled && screenTimeConsent) {
                                DailyScreenTimeSync.enable(context)
                                message = "Daily aggregate sharing enabled. You can switch it off any time."
                            } else {
                                DailyScreenTimeSync.disable(context)
                                message = "Automatic daily screen-time sharing stopped."
                            }
                        }
                    )
                }
                if (dailyAutoShare && !usageAccess) Text("Automatic sharing is paused because Usage Access is off. You can still switch it off here.", color = MaterialTheme.colorScheme.error)
                Button(enabled = usageAccess && deviceId.isNotBlank() && screenTimeConsent && !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val minutes = onIo { UsageAccess.todayMinutes(context) }
                            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                            onIo { FamilyApi.submitScreenTime(deviceId, date, minutes) }
                            message = "Today's total shared: $minutes minutes."
                        } catch (e: Exception) { message = e.message ?: "Screen-time report failed" }
                        finally { busy = false }
                    }
                }) { Text("Share today's total screen-time") }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = AppPanel), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PremiumSectionHeader("SUPPORT", "Check-in and help", "Send a check-in or request help from linked parent accounts.")
                Button(enabled = activeLinks > 0 && !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    busy = true
                    scope.launch { try { onIo { FamilyApi.sendCheckin() }; message = "Your check-in was sent." } catch (e: Exception) { message = e.message ?: "Check-in failed" } finally { busy = false } }
                }) { Text("Send 'I am okay' check-in") }
                OutlinedButton(enabled = activeLinks > 0 && !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    busy = true
                    scope.launch { try { onIo { FamilyApi.sendCheckin("SOS: I need help. Please contact me.") }; message = "Your help alert was sent to linked parent account(s)." } catch (e: Exception) { message = e.message ?: "Help alert failed" } finally { busy = false } }
                }) { Text("Send help alert to parent") }
            }
        }

        PremiumSectionHeader("TRANSPARENCY", "Feature availability", "See what this app version does and does not share.")
        FeatureLine("Device status and battery", if (deviceId.isNotBlank()) "Available · update is manual in this build" else "Not registered")
        FeatureLine("Screen-time", if (usageAccess) "Usage Access enabled · share only when you choose" else "Permission not enabled")
        FeatureLine("Location sharing", "Not included in this release")
        FeatureLine("Camera and screen sessions", "Not included in this release")
        FeatureLine("Photos and files", "Not included in this release")
        FeatureLine("Call activity", "Not collected")
        Text("No camera, microphone, location or gallery data is collected by this build. Android permission prompts cannot be bypassed.")
        PremiumSectionHeader("FAMILY", "Your family links", "Review or end a connection at any time.")
        if (childLinks.length() == 0) Text("No parent or guardian linked.")
        for (i in 0 until childLinks.length()) {
            val link = childLinks.optJSONObject(i) ?: JSONObject()
            val id = link.optString("id")
            Card(colors = CardDefaults.cardColors(containerColor = AppPanel), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Parent account · " + link.optString("parent_user_id").take(8))
                    Text("Status: " + link.optString("status"))
                    TextButton(enabled = !busy, onClick = {
                        busy = true
                        message = "Ending family link…"
                        scope.launch {
                            try {
                                onIo { FamilyApi.revokeLink(id) }
                                DailyScreenTimeSync.disable(context)
                                dailyAutoShare = false
                                childLinks = JSONArray((0 until childLinks.length()).mapNotNull { index ->
                                    childLinks.optJSONObject(index)?.takeIf { it.optString("id") != id }
                                })
                                message = "Family link ended. Sharing stopped."
                                refreshLinks()
                            } catch (e: Exception) {
                                message = e.message ?: "Could not end link. Check your connection and retry."
                            } finally { busy = false }
                        }
                    }) { Text(if (busy) "Ending…" else "End this family link") }
                }
            }
        }
        TextButton(onClick = { refreshLinks() }) { Text("Refresh family status") }
        TextButton(onClick = { showDeleteDialog = true }) { Text("Delete account and data", color = MaterialTheme.colorScheme.error) }
        TextButton(onClick = onLogout) { Text("Sign out") }
        if (message.isNotBlank()) Text(message, color = AppBlue)
    }
    if (showDeleteDialog) DeleteAccountDialog(
        busy = busy,
        onDismiss = { if (!busy) showDeleteDialog = false },
        onConfirm = {
            busy = true
            scope.launch {
                try { onIo { FamilyApi.deleteAccount() }; onLogout() }
                catch (e: Exception) { message = e.message ?: "Account deletion failed" }
                finally { busy = false; showDeleteDialog = false }
            }
        }
    )
}

@Composable
private fun DeleteAccountDialog(busy: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    var confirmation by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete SDC account?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("This permanently deletes this account and its associated SDC data. It cannot be undone.")
                OutlinedTextField(value = confirmation, onValueChange = { confirmation = it }, label = { Text("Type DELETE to confirm") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = confirmation == "DELETE" && !busy, onClick = onConfirm) { Text(if (busy) "Deleting…" else "Delete permanently", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun FeatureLine(name: String, status: String) {
    Card(colors = CardDefaults.cardColors(containerColor = AppPanel), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(name, modifier = Modifier.weight(1f))
            Text(status, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = AppBlue)
        }
    }
}

private fun makeQr(value: String): Bitmap? = runCatching {
    val matrix = MultiFormatWriter().encode(value, BarcodeFormat.QR_CODE, 520, 520)
    Bitmap.createBitmap(520, 520, Bitmap.Config.ARGB_8888).also { bitmap ->
        for (x in 0 until 520) for (y in 0 until 520) bitmap.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
    }
}.getOrNull()

private object UsageAccess {
    fun hasAccess(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    }
    fun todayMinutes(context: Context): Int {
        check(hasAccess(context)) { "Enable Usage Access in Android Settings first." }
        val calendar = java.util.Calendar.getInstance()
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
        calendar.set(java.util.Calendar.MINUTE, 0)
        calendar.set(java.util.Calendar.SECOND, 0)
        calendar.set(java.util.Calendar.MILLISECOND, 0)
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val stats = manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, calendar.timeInMillis, System.currentTimeMillis())
        val total = stats?.sumOf { it.totalTimeInForeground } ?: 0L
        return (total / 60_000L).toInt().coerceIn(0, 1440)
    }
}


private const val DEVICE_STATUS_WORK = "sdc-device-status-sync"

/**
 * Sends only the registered phone's basic device metadata and battery percentage.
 * No location, camera, microphone, photos, or files are collected by this worker.
 */
private object DeviceStatusSync {
    fun enable(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<DeviceStatusWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            DEVICE_STATUS_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun disable(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(DEVICE_STATUS_WORK)
    }
}

class DeviceStatusWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val deviceId = Store.deviceId ?: return Result.success()
        if (Store.access.isNullOrBlank()) return Result.success()
        return try {
            FamilyApi.heartbeat(deviceId, Perms.deviceInfo(applicationContext))
            Result.success()
        } catch (error: Exception) {
            if (error is Api.ApiError && error.code in 400..499) Result.failure()
            else Result.retry()
        }
    }
}

private const val DAILY_SCREEN_TIME_WORK = "sdc-daily-screen-time"

private object DailyScreenTimeSync {
    fun enable(context: Context) {
        Store.dailyScreenTimeSync = true
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<DailyScreenTimeWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            DAILY_SCREEN_TIME_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun disable(context: Context) {
        Store.dailyScreenTimeSync = false
        WorkManager.getInstance(context).cancelUniqueWork(DAILY_SCREEN_TIME_WORK)
    }
}

/**
 * Sends only a daily aggregate after the child explicitly enables the setting.
 * It does not collect app names, URLs, messages, or per-app activity.
 */
class DailyScreenTimeWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!Store.dailyScreenTimeSync) return Result.success()
        val deviceId = Store.deviceId ?: return Result.success()
        if (!UsageAccess.hasAccess(applicationContext)) return Result.success()

        return try {
            val links = FamilyApi.links().optJSONArray("child_links") ?: JSONArray()
            val hasActiveParent = (0 until links.length()).any {
                links.optJSONObject(it)?.optString("status") == "active"
            }
            if (!hasActiveParent) {
                DailyScreenTimeSync.disable(applicationContext)
                return Result.success()
            }

            val minutes = UsageAccess.todayMinutes(applicationContext)
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            FamilyApi.submitScreenTime(deviceId, date, minutes)
            Result.success()
        } catch (error: Exception) {
            if (error is Api.ApiError && error.code in 400..499) Result.failure()
            else Result.retry()
        }
    }
}

private fun Int?.orZero(): Int = this ?: 0
