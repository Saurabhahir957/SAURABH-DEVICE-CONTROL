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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.Color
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
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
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
private val AppPanel = Color(0xFFF4F6F9)
private val AppBlue = Premium.Blue

private suspend fun <T> onIo(block: () -> T): T = withContext(Dispatchers.IO) { block() }

@Composable
fun ParentFamilyApp() {
    var authenticated by remember { mutableStateOf(!Store.access.isNullOrBlank()) }
    var welcomed by remember { mutableStateOf(Store.welcomed) }
    val screen = when { !authenticated -> 0; !welcomed -> 1; else -> 2 }
    AnimatedContent(targetState = screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "parent-app-navigation") { target ->
        when (target) {
            0 -> AuthPanel("SDC Parent", onAuthenticated = { authenticated = true; welcomed = false })
            1 -> PremiumWelcomeScreen("PARENT CONSOLE", "Your family, clearly connected.", "Link your child's phone, set screen-time rules and see their activity in one place.", onContinue = { Store.welcomed = true; welcomed = true })
            else -> ParentDashboard(onLogout = { FamilyApi.logout(); authenticated = false; welcomed = false })
        }
    }
}

@Composable
fun ChildFamilyApp() {
    val context = LocalContext.current
    var authenticated by remember { mutableStateOf(!Store.access.isNullOrBlank()) }
    var welcomed by remember { mutableStateOf(Store.welcomed) }
    val screen = when { !authenticated -> 0; !welcomed -> 1; else -> 2 }
    AnimatedContent(targetState = screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "child-app-navigation") { target ->
        when (target) {
            0 -> AuthPanel("SDC Child Guardian", onAuthenticated = { authenticated = true; welcomed = false })
            1 -> PremiumWelcomeScreen("CHILD COMPANION", "Your device and your family's rules.", "See your parent's rules and exactly what this phone shares with them.", onContinue = { Store.welcomed = true; welcomed = true })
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
            Text("Visible to everyone in the family", style = MaterialTheme.typography.titleMedium)
            Text("The child phone always shows a notification while rules are on, and lists everything the parent can see.", color = Premium.Muted)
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
    var isError by remember { mutableStateOf(false) }
    var passwordVisible by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 30.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Spacer(Modifier.height(28.dp))
        PremiumBrandMark()
        PremiumEyebrow("SECURE FAMILY PLATFORM")
        Text(if (registering) "Create your account" else "Welcome back", style = MaterialTheme.typography.headlineMedium, color = Premium.Text)
        Text(if (registering) "Create an account to use $title." else "Sign in to continue to $title.", color = Premium.Muted, style = MaterialTheme.typography.bodyLarge)
        PremiumCard {
            OutlinedTextField(email, { email = it }, label = { Text("Email address") }, singleLine = true, shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Premium.Blue, unfocusedBorderColor = Premium.Edge, focusedLabelColor = Premium.Blue, cursorColor = Premium.Blue))
            OutlinedTextField(
                password, { password = it }, label = { Text("Password") }, singleLine = true,
                visualTransformation = if (passwordVisible) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = { TextButton(onClick = { passwordVisible = !passwordVisible }) { Text(if (passwordVisible) "Hide" else "Show") } },
                supportingText = if (registering) ({ Text("At least 10 characters with uppercase, lowercase and a number.") }) else null,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(15.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Premium.Blue, unfocusedBorderColor = Premium.Edge, focusedLabelColor = Premium.Blue, cursorColor = Premium.Blue)
            )
            if (message.isNotBlank()) Text(message, color = if (isError) Premium.Bad else Premium.Good)
            PremiumPrimaryButton(
                text = if (busy) "Please wait…" else if (registering) "Create account" else "Sign in",
                enabled = !busy && email.contains("@") && (if (registering) password.length >= 10 else password.isNotEmpty())
            ) {
                busy = true; message = ""; isError = false
                scope.launch {
                    try {
                        if (registering) {
                            message = onIo { Api.register(email.trim(), password) }
                            registering = false
                        } else {
                            onIo { Api.login(email.trim(), password) }
                            onAuthenticated()
                        }
                    } catch (e: Exception) { isError = true; message = e.message ?: "Sign-in failed. Check your email and password." }
                    finally { busy = false }
                }
            }
            TextButton(onClick = { registering = !registering; message = "" }) {
                Text(if (registering) "Already have an account? Sign in" else "New here? Create an account")
            }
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
    var reports by remember { mutableStateOf(JSONArray()) }
    var checkins by remember { mutableStateOf(JSONArray()) }
    var notifications by remember { mutableStateOf(JSONArray()) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var confirmUnlink by remember { mutableStateOf("") }

    fun loadChild(id: String) {
        selectedLink = id
        scope.launch {
            try {
                val result = onIo { FamilyApi.devices(id) }
                devices = result.optJSONArray("devices") ?: JSONArray()
                permissions = result.optJSONArray("permissions") ?: JSONArray()
                screenTimeConsents = result.optJSONArray("screen_time_consents") ?: JSONArray()
                reports = onIo { FamilyApi.screenTime(id) }
                checkins = onIo { FamilyApi.checkins(id) }
                message = ""
            } catch (e: Exception) { message = e.message ?: "Could not load child details" }
        }
    }
    fun loadLinks() {
        scope.launch {
            try {
                val result = onIo { FamilyApi.links() }
                links = result.optJSONArray("parent_links") ?: JSONArray()
                notifications = onIo { FamilyApi.notifications() }
                // With a single child there is nothing to choose, so open their details straight away.
                if (selectedLink.isBlank() && links.length() == 1) loadChild(links.optJSONObject(0)?.optString("id").orEmpty())
            } catch (e: Exception) { message = e.message ?: "Could not load family dashboard" }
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
                } catch (_: Exception) {
                    // Keep the last successful status visible during temporary network loss.
                }
            }
        }
    }

    LaunchedEffect(Unit) { loadLinks() }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 90.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PremiumDashboardHeader(
            role = "PARENT CONSOLE",
            headline = "Family dashboard",
            subtitle = "Link your child's phone, set rules and see today's activity.",
            firstLabel = "Linked children",
            firstValue = links.length().toString(),
            secondLabel = "Notifications",
            secondValue = notifications.length().toString()
        )
        PremiumSectionHeader("CONNECT", if (links.length() == 0) "Link your child's phone" else "Link another child",
            "Create a one-time QR code, then scan it in SDC Child Guardian on the child's phone.")
        Card(colors = CardDefaults.cardColors(containerColor = AppPanel), border = BorderStroke(1.dp, Premium.Edge), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    Text("Code: $token", style = MaterialTheme.typography.bodySmall, color = Premium.Muted)
                    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("SDC one-time invitation code", token))
                        message = "One-time code copied. It expires in 10 minutes."
                    }) { Text("Copy one-time code") }
                    Text("Expires " + Fmt.time(data.optString("expires_at")).substringAfter(", "), style = MaterialTheme.typography.bodySmall, color = Premium.Warn)
                    Button(modifier = Modifier.fillMaxWidth(), onClick = {
                        val share = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "SDC family invitation code: $token") }
                        context.startActivity(Intent.createChooser(share, "Share family invitation"))
                    }) { Text("Share invitation code") }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            PremiumSectionHeader("FAMILY", "Linked children", "Tap a child to see their rules and activity.", Modifier.weight(1f))
            TextButton(onClick = { loadLinks() }) { Text("Refresh") }
        }
        if (links.length() == 0) Text("No child linked yet. Create a QR code above to start.", color = Premium.Muted)
        for (i in 0 until links.length()) {
            val link = links.optJSONObject(i) ?: JSONObject()
            val id = link.optString("id")
            Card(colors = CardDefaults.cardColors(containerColor = AppPanel), border = BorderStroke(1.dp, Premium.Edge), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Child " + (i + 1) + " · account " + link.optString("child_user_id").take(8), style = MaterialTheme.typography.titleMedium)
                    Text(Fmt.label(link.optString("status")) + " · linked " + Fmt.time(link.optString("accepted_at")), color = Premium.Muted, style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (selectedLink == id) OutlinedButton(onClick = { selectedLink = "" }, modifier = Modifier.weight(1f)) { Text("Hide details") }
                        else Button(onClick = { loadChild(id) }, modifier = Modifier.weight(1f)) { Text("View details") }
                        TextButton(onClick = { confirmUnlink = id }) { Text("Unlink", color = Premium.Bad) }
                    }
                }
            }
        }

        if (selectedLink.isNotBlank()) {
            ParentGuardianPanel(selectedLink)
            PremiumSectionHeader("DEVICE", "Child's phone", "Basic status sent by the child's phone.")
            if (devices.length() == 0) Text("No phone registered yet. Ask your child to tap Register this phone in SDC Child Guardian.", color = Premium.Muted)
            for (i in 0 until devices.length()) {
                val d = devices.optJSONObject(i) ?: JSONObject()
                Card(colors = CardDefaults.cardColors(containerColor = AppPanel), border = BorderStroke(1.dp, Premium.Edge), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(d.optString("name"), style = MaterialTheme.typography.titleMedium)
                        Text(d.optString("manufacturer").replaceFirstChar { it.uppercase() } + " " + d.optString("model") + " · Android " + d.optString("os_version"), color = Premium.Muted, style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PremiumFeatureTile("Battery", if (d.isNull("battery_pct")) "Not reported" else d.optInt("battery_pct").toString() + "%", "🔋", Modifier.weight(1f))
                            PremiumFeatureTile("Storage", if (d.isNull("storage_free_mb")) "Not reported" else String.format(Locale.US, "%.1f GB free", d.optLong("storage_free_mb") / 1024.0), "▣", Modifier.weight(1f))
                        }
                        RuleLine("Last update", Fmt.time(d.optString("last_seen_at")))
                        RuleLine("Registration", if (d.optBoolean("approved")) "Registered" else "Pending")
                    }
                }
            }
            PremiumCard {
                PremiumSectionHeader("SHARING", "Permissions on the child's phone")
                if (permissions.length() == 0 && screenTimeConsents.length() == 0) Text("Nothing reported yet.", color = Premium.Muted)
                for (i in 0 until permissions.length()) {
                    val p = permissions.optJSONObject(i) ?: JSONObject()
                    RuleLine(Fmt.label(p.optString("permission")), Fmt.label(p.optString("status")))
                }
                for (i in 0 until screenTimeConsents.length()) {
                    val consent = screenTimeConsents.optJSONObject(i) ?: JSONObject()
                    RuleLine("Daily total sharing", if (consent.optString("status") == "granted") "Allowed" else "Not allowed")
                }
            }
            PremiumCard {
                PremiumSectionHeader("CHECK-INS", "Messages from your child")
                if (checkins.length() == 0) Text("No check-ins yet.", color = Premium.Muted)
                for (i in 0 until checkins.length()) {
                    val item = checkins.optJSONObject(i) ?: JSONObject()
                    val sos = item.optString("message").startsWith("SOS", true)
                    RuleLine(if (sos) "Help requested" else item.optString("message"), Fmt.time(item.optString("created_at")))
                }
                if (reports.length() > 0) {
                    Text("Shared daily totals", style = MaterialTheme.typography.titleSmall)
                    for (i in 0 until minOf(reports.length(), 7)) {
                        val item = reports.optJSONObject(i) ?: JSONObject()
                        RuleLine(Fmt.day(item.optString("report_date")), Fmt.minutes(item.optInt("total_minutes")))
                    }
                }
            }
            TextButton(onClick = { loadChild(selectedLink) }) { Text("Refresh child details") }
        }

        val unread = (0 until notifications.length()).count { notifications.optJSONObject(it)?.isNull("read_at") == true }
        PremiumSectionHeader("ALERTS", "Notifications", if (unread > 0) "$unread unread" else "All caught up")
        if (notifications.length() == 0) Text("No notifications yet.", color = Premium.Muted)
        for (i in 0 until notifications.length()) {
            val n = notifications.optJSONObject(i) ?: JSONObject()
            Card(colors = CardDefaults.cardColors(containerColor = AppPanel), border = BorderStroke(1.dp, Premium.Edge), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(n.optString("title"), style = MaterialTheme.typography.titleSmall)
                    Text(n.optString("body"), style = MaterialTheme.typography.bodyMedium)
                    Text(Fmt.time(n.optString("created_at")), style = MaterialTheme.typography.bodySmall, color = Premium.Muted)
                    if (n.isNull("read_at")) TextButton(onClick = {
                        scope.launch {
                            try { onIo { FamilyApi.markNotificationRead(n.optString("id")) }; loadLinks() }
                            catch (e: Exception) { message = e.message ?: "Could not mark notification as read" }
                        }
                    }) { Text("Mark as read") } else Text("Read", color = Premium.Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (showSettings) {
            Card(colors = CardDefaults.cardColors(containerColor = AppPanel), border = BorderStroke(1.dp, Premium.Edge), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Account and security", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                        scope.launch { try { val s = onIo { FamilyApi.security() }; message = "Recent sign-ins on this account: " + s.optJSONArray("logins")?.length().orZero() } catch (e: Exception) { message = e.message ?: "Could not load security history" } }
                    }) { Text("Check recent sign-ins") }
                    TextButton(onClick = { showDeleteDialog = true }) { Text("Delete account and data", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { onLogout() }) { Text("Sign out") }
                }
            }
        }
        TextButton(onClick = { showSettings = !showSettings }) { Text(if (showSettings) "Hide account settings" else "Account settings") }
    }
    StatusBanner(message) { message = "" }
    }
    if (confirmUnlink.isNotBlank()) ConfirmDialog(
        title = "Unlink this child?",
        body = "Their rules stop right away and you will no longer see their activity. You'll need a new QR code to link again.",
        confirm = "Unlink",
        onDismiss = { confirmUnlink = "" }
    ) {
        val id = confirmUnlink
        scope.launch {
            try { onIo { FamilyApi.revokeLink(id) }; if (selectedLink == id) selectedLink = ""; loadLinks(); message = "Child unlinked." }
            catch (e: Exception) { message = e.message ?: "Could not unlink" }
        }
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
    var showDeleteDialog by remember { mutableStateOf(false) }
    var confirmEnd by remember { mutableStateOf("") }
    val qrScanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        if (!result.contents.isNullOrBlank()) {
            inviteCode = normalizeInvitationCode(result.contents)
            message = if (inviteCode.length in 40..60)
                "QR code scanned. Tap Connect to parent to finish."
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
            } catch (e: Exception) { message = e.message ?: "Could not refresh family status" }
        }
    }
    LaunchedEffect(Unit) { DeviceStatusSync.enable(context); refreshLinks() }

    val activeLinks = (0 until childLinks.length()).count { childLinks.optJSONObject(it)?.optString("status") == "active" }
    val strict = Guardian.isStrict()
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 90.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PremiumDashboardHeader(
            role = "CHILD COMPANION",
            headline = if (strict) "Your parent's rules are on" else "Your phone, your family",
            subtitle = if (strict) "Everything your parent can see and control is listed on this screen." else "See your family connection and choose what this phone shares.",
            firstLabel = "Parents linked",
            firstValue = activeLinks.toString(),
            secondLabel = "Device registered",
            secondValue = if (deviceId.isBlank()) "No" else "Yes"
        )
        PremiumSectionHeader("AT A GLANCE", "What's shared right now")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PremiumFeatureTile("App activity", if (strict) "Shared with parent" else "Not shared", "◷", Modifier.weight(1f))
            PremiumFeatureTile("Location", if (strict && Guardian.cachedPolicy().locationEnabled) "Shared with parent" else "Not shared", "⌖", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PremiumFeatureTile("Battery", if (deviceId.isBlank()) "Not shared" else "Shared with parent", "🔋", Modifier.weight(1f))
            PremiumFeatureTile("Messages & photos", "Never shared", "✕", Modifier.weight(1f))
        }
        ChildGuardianSection(deviceId, activeLinks)
        Card(colors = CardDefaults.cardColors(containerColor = AppPanel), border = BorderStroke(1.dp, Premium.Edge), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PremiumSectionHeader("FAMILY LINK", if (activeLinks > 0) "Connected to $activeLinks parent" + (if (activeLinks > 1) "s" else "") else "Connect to a parent",
                    if (activeLinks > 0) "To add another parent, scan their QR code." else "Scan the QR code shown in your parent's SDC Parent app.")
                Button(modifier = Modifier.fillMaxWidth(), onClick = {
                    qrScanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt("Scan your parent's SDC invitation").setBeepEnabled(false).setOrientationLocked(false))
                }) { Text("Scan parent's QR code") }
                OutlinedTextField(
                    inviteCode,
                    { inviteCode = it },
                    label = { Text("Or paste the code") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Button(enabled = !busy && inviteCode.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                    val code = normalizeInvitationCode(inviteCode)
                    if (code.length !in 40..60) {
                        message = "Invalid invitation code. Paste the full one-time code or scan the parent's QR again."
                    } else {
                        busy = true
                        message = "Connecting…"
                        scope.launch {
                            try {
                                val accepted = onIo { FamilyApi.acceptInvite(code) }
                                inviteCode = ""
                                message = if (accepted.optString("status") == "active")
                                    "Connected to your parent."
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
                }) { Text(if (busy) "Connecting…" else "Connect to parent") }
                Text("Only accept a code from your own parent or guardian.", color = Premium.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = AppPanel), border = BorderStroke(1.dp, Premium.Edge), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PremiumSectionHeader("DEVICE", "This phone", if (deviceId.isBlank()) "Register this phone so your parent's rules can apply to it." else "")
                Text(if (deviceId.isBlank()) "Not registered yet." else "Registered · ID " + deviceId.take(8), color = if (deviceId.isBlank()) Premium.Warn else Premium.Good)
                if (deviceId.isBlank()) Button(enabled = !busy && activeLinks > 0, modifier = Modifier.fillMaxWidth(), onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val info = onIo { Perms.deviceInfo(context) }
                            val registered = onIo { FamilyApi.registerDevice(Build.MANUFACTURER + " " + Build.MODEL, info) }
                            deviceId = registered.optString("id"); Store.deviceId = deviceId
                            onIo { FamilyApi.heartbeat(deviceId, Perms.deviceInfo(context)) }
                            DeviceStatusSync.enable(context)
                            GuardianService.start(context, syncNow = true)
                            message = "This phone is registered."
                            refreshLinks()
                        } catch (e: Exception) { message = e.message ?: "Device registration failed" }
                        finally { busy = false }
                    }
                }) { Text("Register this phone") }
                if (deviceId.isBlank() && activeLinks == 0) Text("Connect to a parent first.", color = Premium.Muted, style = MaterialTheme.typography.bodySmall)
                else Text("Battery and storage sync in the background. Android may delay this to save battery.", color = Premium.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }

        // The optional daily total is redundant while strict mode already shares app usage.
        if (!strict) {
        Card(colors = CardDefaults.cardColors(containerColor = AppPanel), border = BorderStroke(1.dp, Premium.Edge), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PremiumSectionHeader("OPTIONAL", "Share a daily total", "One number of minutes per day. No app names, websites, messages or photos.")
                RuleLine("Your choice", if (screenTimeConsent) "Allowed" else "Not allowed")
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
                                    message = "Daily total sharing allowed. Turn on automatic sharing below if you want it."
                                } catch (e: Exception) { message = e.message ?: "Could not save permission" }
                                finally { busy = false }
                            }
                        }
                    ) { Text("Allow", maxLines = 1) }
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
                                    message = "Daily total sharing stopped."
                                } catch (e: Exception) { message = e.message ?: "Could not update permission" }
                                finally { busy = false }
                            }
                        }
                    ) { Text("Stop sharing", maxLines = 1) }
                }
                if (deviceId.isBlank()) Text("Register this phone first.", color = Premium.Muted, style = MaterialTheme.typography.bodySmall)
                else if (activeLinks == 0) Text("Connect to a parent first.", color = Premium.Muted, style = MaterialTheme.typography.bodySmall)
                else Text("You can change this any time.", color = Premium.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = AppPanel), border = BorderStroke(1.dp, Premium.Edge), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PremiumSectionHeader("SCREEN TIME", "Send your daily total")
                RuleLine("Usage access", if (usageAccess) "On" else "Off")
                if (!usageAccess) Button(modifier = Modifier.fillMaxWidth(), onClick = {
                    context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                }) { Text("Turn on usage access") }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Share automatically", style = MaterialTheme.typography.titleSmall)
                        Text("Updates about every 15 minutes.", style = MaterialTheme.typography.bodySmall, color = Premium.Muted)
                    }
                    Switch(
                        checked = dailyAutoShare,
                        enabled = dailyAutoShare || (deviceId.isNotBlank() && usageAccess && screenTimeConsent && activeLinks > 0),
                        onCheckedChange = { enabled ->
                            dailyAutoShare = enabled
                            if (enabled && screenTimeConsent) {
                                DailyScreenTimeSync.enable(context)
                                message = "Automatic sharing is on."
                            } else {
                                DailyScreenTimeSync.disable(context)
                                message = "Automatic sharing is off."
                            }
                        }
                    )
                }
                if (dailyAutoShare && !usageAccess) Text("Paused because usage access is off.", color = MaterialTheme.colorScheme.error)
                OutlinedButton(enabled = usageAccess && deviceId.isNotBlank() && screenTimeConsent && !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val minutes = onIo { UsageAccess.todayMinutes(context) }
                            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                            onIo { FamilyApi.submitScreenTime(deviceId, date, minutes) }
                            message = "Sent today's total: " + Fmt.minutes(minutes) + "."
                        } catch (e: Exception) { message = e.message ?: "Screen-time report failed" }
                        finally { busy = false }
                    }
                }) { Text("Send today's total now") }
            }
        }

        }
        Card(colors = CardDefaults.cardColors(containerColor = AppPanel), border = BorderStroke(1.dp, Premium.Edge), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PremiumSectionHeader("SUPPORT", "Check in or get help", if (activeLinks == 0) "Connect to a parent to use these." else "Your parent gets a notification.")
                Button(enabled = activeLinks > 0 && !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    busy = true
                    scope.launch { try { onIo { FamilyApi.sendCheckin() }; message = "Check-in sent to your parent." } catch (e: Exception) { message = e.message ?: "Check-in failed" } finally { busy = false } }
                }) { Text("I'm okay") }
                OutlinedButton(colors = ButtonDefaults.outlinedButtonColors(contentColor = Premium.Bad), enabled = activeLinks > 0 && !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    busy = true
                    scope.launch { try { onIo { FamilyApi.sendCheckin("SOS: I need help. Please contact me.") }; message = "Help alert sent to your parent." } catch (e: Exception) { message = e.message ?: "Help alert failed" } finally { busy = false } }
                }) { Text("I need help") }
            }
        }

        PremiumSectionHeader("TRANSPARENCY", "What SDC shares", "The full list, kept up to date.")
        FeatureLine("Battery and storage", if (deviceId.isNotBlank()) "Shared automatically" else "Not shared")
        FeatureLine("App usage and installed apps", if (strict) "Shared while strict mode is on" else "Not shared")
        FeatureLine("Location", if (strict && Guardian.cachedPolicy().locationEnabled) "Shared while strict mode is on" else "Not shared")
        FeatureLine("Daily screen-time total", if (dailyAutoShare) "Shared automatically" else if (screenTimeConsent) "Only when you send it" else "Not shared")
        FeatureLine("Messages, typing, photos, calls", "Never collected")
        FeatureLine("Camera, microphone, screen", "Never used")
        PremiumSectionHeader("FAMILY", "Your family links", if (strict) "Links can't be ended while strict mode is on." else "You can end a link at any time.")
        if (childLinks.length() == 0) Text("No parent linked yet.", color = Premium.Muted)
        for (i in 0 until childLinks.length()) {
            val link = childLinks.optJSONObject(i) ?: JSONObject()
            val id = link.optString("id")
            Card(colors = CardDefaults.cardColors(containerColor = AppPanel), border = BorderStroke(1.dp, Premium.Edge), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Parent " + (i + 1) + " · account " + link.optString("parent_user_id").take(8), style = MaterialTheme.typography.titleMedium)
                    Text(Fmt.label(link.optString("status")) + " · linked " + Fmt.time(link.optString("accepted_at")), color = Premium.Muted, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        if (strict) message = "Strict mode is on. Ask your parent to turn it off before ending this link."
                        else confirmEnd = id
                    }) { Text(if (strict) "End link (locked by strict mode)" else "End this link", color = if (strict) Premium.Muted else Premium.Bad) }
                }
            }
        }
        TextButton(onClick = { refreshLinks() }) { Text("Refresh") }
        PremiumSectionHeader("ACCOUNT", "Your account", if (strict) "Signing out and deleting are locked while strict mode is on." else "")
        TextButton(onClick = {
            if (strict) message = "Strict mode is on. Ask your parent to turn it off before signing out."
            else { context.stopService(Intent(context, GuardianService::class.java)); onLogout() }
        }) { Text(if (strict) "Sign out (locked)" else "Sign out", color = if (strict) Premium.Muted else Premium.Deep) }
        TextButton(onClick = {
            if (strict) message = "Strict mode is on. Ask your parent to turn it off before deleting your account."
            else showDeleteDialog = true
        }) { Text(if (strict) "Delete account (locked)" else "Delete account and data", color = if (strict) Premium.Muted else MaterialTheme.colorScheme.error) }
    }
    StatusBanner(message) { message = "" }
    }
    if (confirmEnd.isNotBlank()) ConfirmDialog(
        title = "End this family link?",
        body = "Your parent will be told, and their rules and sharing will stop on this phone.",
        confirm = "End link",
        onDismiss = { confirmEnd = "" }
    ) {
        val id = confirmEnd
        scope.launch {
            try { onIo { FamilyApi.revokeLink(id) }; DailyScreenTimeSync.disable(context); dailyAutoShare = false; refreshLinks(); message = "Family link ended." }
            catch (e: Exception) { message = e.message ?: "Could not end link" }
        }
    }
    if (showDeleteDialog) DeleteAccountDialog(
        busy = busy,
        onDismiss = { if (!busy) showDeleteDialog = false },
        onConfirm = {
            busy = true
            scope.launch {
                try { onIo { FamilyApi.deleteAccount() }; context.stopService(Intent(context, GuardianService::class.java)); onLogout() }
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
    Card(colors = CardDefaults.cardColors(containerColor = AppPanel), border = BorderStroke(1.dp, Premium.Edge), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(10.dp))
            Text(status, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                color = if (status.startsWith("Never") || status.startsWith("Not")) Premium.Good else Premium.Blue, textAlign = androidx.compose.ui.text.style.TextAlign.End)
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
        val work = WorkManager.getInstance(context)
        // Send the first consented daily aggregate immediately; don't make the user
        // wait for the first 24-hour periodic window.
        val immediate = OneTimeWorkRequestBuilder<DailyScreenTimeWorker>()
            .setConstraints(constraints)
            .build()
        work.enqueueUniqueWork(
            "${DAILY_SCREEN_TIME_WORK}-initial",
            ExistingWorkPolicy.REPLACE,
            immediate
        )
        // Refresh the daily aggregate periodically while sharing remains enabled.
        val request = PeriodicWorkRequestBuilder<DailyScreenTimeWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        work.enqueueUniquePeriodicWork(
            DAILY_SCREEN_TIME_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun disable(context: Context) {
        Store.dailyScreenTimeSync = false
        WorkManager.getInstance(context).apply {
            cancelUniqueWork(DAILY_SCREEN_TIME_WORK)
            cancelUniqueWork("${DAILY_SCREEN_TIME_WORK}-initial")
        }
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
            // Re-check the child's server-side choice before every upload.
            val consent = FamilyApi.screenTimeConsent(deviceId).optString("status")
            if (consent != "granted") {
                DailyScreenTimeSync.disable(applicationContext)
                return Result.success()
            }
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
