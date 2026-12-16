package com.saurabh.sdc

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private suspend fun <T> bg(block: () -> T): T = withContext(Dispatchers.IO) { block() }

// =====================================================================
// Child phone: setup checklist + full transparency of what is shared.
// =====================================================================
@Composable
fun ChildGuardianSection(deviceId: String, activeLinks: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var policy by remember { mutableStateOf(Guardian.cachedPolicy()) }
    var message by remember { mutableStateOf("") }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }

    LaunchedEffect(deviceId, activeLinks, refresh) {
        if (deviceId.isBlank() || activeLinks == 0) return@LaunchedEffect
        try {
            val result = bg { FamilyApi.myGuardianPolicy(deviceId, Guardian.today()) }
            Store.guardianPolicy = (result.optJSONObject("policy") ?: JSONObject()).toString()
            policy = Guardian.cachedPolicy()
            GuardianService.start(context)
        } catch (e: Exception) { message = e.message ?: "Could not load your parent's rules" }
    }
    LaunchedEffect(Unit) { while (true) { delay(5_000); refresh++ } }

    val usage = remember { mutableStateOf(Guardian.hasUsageAccess(context)) }
    val overlay = remember { mutableStateOf(Guardian.hasOverlay(context)) }
    val admin = remember { mutableStateOf(Guardian.isAdminActive(context)) }
    val owner = remember { mutableStateOf(Guardian.isDeviceOwner(context)) }
    val location = remember { mutableStateOf(Guardian.hasLocation(context)) }
    val bgLocation = remember { mutableStateOf(Guardian.hasBackgroundLocation(context)) }
    val notif = remember { mutableStateOf(Guardian.hasNotifications(context)) }
    LaunchedEffect(refresh) {
        usage.value = Guardian.hasUsageAccess(context); overlay.value = Guardian.hasOverlay(context)
        admin.value = Guardian.isAdminActive(context); owner.value = Guardian.isDeviceOwner(context)
        location.value = Guardian.hasLocation(context); bgLocation.value = Guardian.hasBackgroundLocation(context)
        notif.value = Guardian.hasNotifications(context)
    }

    PremiumCard {
        PremiumSectionHeader("PARENT RULES", if (policy.strict) "Strict mode is on" else "Strict mode is off",
            if (policy.strict) "These rules are active on this phone right now." else "Your parent hasn't turned on strict mode.")
        if (deviceId.isBlank() || activeLinks == 0) {
            Text("Connect to your parent and register this phone first.", color = Premium.Muted)
            return@PremiumCard
        }
        if (policy.strict) {
            RuleLine("Daily limit", policy.dailyLimitMinutes?.let { Fmt.minutes(it) + if (policy.extraMinutes > 0) " (+${policy.extraMinutes} min extra today)" else "" } ?: "No limit")
            RuleLine("Bedtime", policy.bedtimes.joinToString { "${it.first}–${it.second}" }.ifBlank { "Not set" })
            RuleLine("Blocked apps", if (policy.blocked.isEmpty()) "None" else policy.blocked.joinToString("\n") { Guardian.label(context, it) })
            Spacer(Modifier.height(6.dp))
            Text("What your parent can see", style = MaterialTheme.typography.titleSmall)
            Text("• Which apps you use and for how long\n• The apps installed on this phone\n" +
                (if (policy.locationEnabled) "• Where this phone is\n" else "") +
                "• Whether protection is switched on\nYour parent can also lock this phone or make it ring.",
                color = Premium.Muted, style = MaterialTheme.typography.bodyMedium)
            Text("SDC never reads your messages, what you type, your photos, or your screen, and never uses the camera or microphone.",
                color = Premium.Good, style = MaterialTheme.typography.bodySmall)
        }

        Spacer(Modifier.height(6.dp))
        Text("Setup checklist", style = MaterialTheme.typography.titleSmall)
        SetupStep("Usage access · needed for limits", usage.value) { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        SetupStep("Display over other apps · needed to block apps", overlay.value) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName)))
        }
        SetupStep("Notifications", notif.value) {
            if (Build.VERSION.SDK_INT >= 33) permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
        SetupStep("Location", location.value) {
            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        if (location.value && Build.VERSION.SDK_INT >= 29) SetupStep("Location \"Allow all the time\"", bgLocation.value) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
        }
        SetupStep("Device admin · remote lock", admin.value) { context.startActivity(Guardian.deviceAdminIntent(context)) }
        RuleLine("Uninstall protection", if (owner.value) "On" else "Off · set up from a computer")
        RuleLine("Protection service", if (GuardianService.running) "Running" else "Starting…")

        if (owner.value && !policy.strict) {
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                message = if (Guardian.releaseDeviceOwner(context)) "Device owner control released." else "Could not release device owner control."
                refresh++
            }) { Text("Release device owner control") }
        }
        if (message.isNotBlank()) Text(message, color = Premium.Blue)
    }
}

@Composable
private fun SetupStep(title: String, done: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(if (done) "✓" else "•", color = if (done) Premium.Good else Premium.Warn, modifier = Modifier.width(20.dp))
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        if (done) Text("On", color = Premium.Good, style = MaterialTheme.typography.bodySmall) else TextButton(onClick = onFix) { Text("Turn on") }
    }
}

@Composable
internal fun RuleLine(name: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.width(10.dp))
        Text(value, modifier = Modifier.widthIn(max = 170.dp), style = MaterialTheme.typography.bodySmall, color = Premium.Blue, textAlign = TextAlign.End)
    }
}

// =====================================================================
// Parent phone: strict rules editor, activity, commands and alerts.
// =====================================================================
@Composable
fun ParentGuardianPanel(linkId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var overview by remember(linkId) { mutableStateOf<JSONObject?>(null) }
    var message by remember(linkId) { mutableStateOf("") }
    var busy by remember(linkId) { mutableStateOf(false) }

    var strict by remember(linkId) { mutableStateOf(false) }
    var limit by remember(linkId) { mutableStateOf("") }
    var bedStart by remember(linkId) { mutableStateOf("") }
    var bedEnd by remember(linkId) { mutableStateOf("") }
    var locationOn by remember(linkId) { mutableStateOf(true) }
    var blocked by remember(linkId) { mutableStateOf(setOf<String>()) }
    var loadedPolicy by remember(linkId) { mutableStateOf(false) }
    var showApps by remember(linkId) { mutableStateOf(false) }

    suspend fun load() {
        val o = bg { FamilyApi.guardianOverview(linkId) }
        overview = o
        if (!loadedPolicy) {
            val p = o.optJSONObject("policy")
            strict = p?.optBoolean("strict_mode") ?: false
            limit = if (p == null || p.isNull("daily_limit_minutes")) "" else p.optInt("daily_limit_minutes").toString()
            bedStart = p?.optString("bedtime_start")?.takeIf { it != "null" } ?: ""
            bedEnd = p?.optString("bedtime_end")?.takeIf { it != "null" } ?: ""
            locationOn = p?.optBoolean("location_enabled", true) ?: true
            val arr = p?.optJSONArray("blocked_packages") ?: JSONArray()
            blocked = (0 until arr.length()).map { arr.optString(it) }.toSet()
            loadedPolicy = true
        }
    }
    LaunchedEffect(linkId) {
        while (true) {
            runCatching { load() }.onFailure { message = it.message ?: "Could not load strict controls" }
            delay(30_000)
        }
    }

    val o = overview
    val devices = o?.optJSONArray("devices") ?: JSONArray()
    val state = devices.optJSONObject(0)
    val usage = o?.optJSONArray("usage") ?: JSONArray()
    val today = usage.optJSONObject(0)

    val savedStrict = o?.optJSONObject("policy")?.optBoolean("strict_mode") == true
    PremiumSectionHeader("RULES", "Rules for this child", "Applied on your child's phone. Your child can always see them.")
    PremiumCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Strict mode", style = MaterialTheme.typography.titleMedium)
                Text("Turns on app blocking, limits, bedtime, activity reports and remote actions.", style = MaterialTheme.typography.bodySmall, color = Premium.Muted)
            }
            Switch(checked = strict, onCheckedChange = { strict = it })
        }
        OutlinedTextField(limit, { v -> limit = v.filter { it.isDigit() }.take(4) }, label = { Text("Daily limit in minutes") },
            placeholder = { Text("No limit") }, supportingText = { Text("Leave empty for no limit. 120 = 2 hours.") },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
        Text("Bedtime (24-hour time, leave empty for none)", style = MaterialTheme.typography.bodySmall, color = Premium.Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(bedStart, { bedStart = it.take(5) }, label = { Text("Starts") }, placeholder = { Text("21:30") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(bedEnd, { bedEnd = it.take(5) }, label = { Text("Ends") }, placeholder = { Text("07:00") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Share location", style = MaterialTheme.typography.titleSmall)
                Text("See where the phone is on a map.", style = MaterialTheme.typography.bodySmall, color = Premium.Muted)
            }
            Switch(checked = locationOn, onCheckedChange = { locationOn = it })
        }
        val installed = state?.optJSONArray("installed_apps") ?: JSONArray()
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { showApps = !showApps }) {
            Text(if (showApps) "Hide app list" else "Blocked apps · ${blocked.size} selected")
        }
        if (showApps) {
            if (installed.length() == 0) Text("The app list appears after your child's phone sends its first report.", color = Premium.Muted)
            for (i in 0 until installed.length()) {
                val app = installed.optJSONObject(i) ?: continue
                val pkg = app.optString("package")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = pkg in blocked, onCheckedChange = { on -> blocked = if (on) blocked + pkg else blocked - pkg })
                    Text(app.optString("label", pkg), modifier = Modifier.weight(1f))
                }
            }
        }
        PremiumPrimaryButton(if (busy) "Saving…" else "Save rules", !busy) {
            val re = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")
            val bedSet = bedStart.isNotBlank() || bedEnd.isNotBlank()
            if (bedSet && (!re.matches(bedStart) || !re.matches(bedEnd))) { message = "Invalid bedtime. Use 24-hour time like 21:30 and 07:00."; return@PremiumPrimaryButton }
            val minutes = limit.toIntOrNull()
            if (minutes != null && minutes > 1440) { message = "Invalid limit. The most is 1440 minutes (24 hours)."; return@PremiumPrimaryButton }
            busy = true
            scope.launch {
                try {
                    val body = JSONObject().put("strict_mode", strict)
                        .put("daily_limit_minutes", minutes ?: JSONObject.NULL)
                        .put("bedtime_start", if (bedSet) bedStart else JSONObject.NULL)
                        .put("bedtime_end", if (bedSet) bedEnd else JSONObject.NULL)
                        .put("blocked_packages", JSONArray(blocked.sorted()))
                        .put("location_enabled", locationOn)
                    bg { FamilyApi.saveGuardianPolicy(linkId, body) }
                    message = "Rules saved. Your child's phone updates within a minute."
                    load()
                } catch (e: Exception) { message = e.message ?: "Could not save rules" }
                finally { busy = false }
            }
        }
    }

    PremiumCard {
        PremiumSectionHeader("REMOTE ACTIONS", "Your child's phone")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("lock" to "Lock", "ring" to "Ring", "sync_now" to "Refresh").forEach { (type, text) ->
                OutlinedButton(enabled = savedStrict, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp), onClick = {
                    scope.launch {
                        message = try { bg { FamilyApi.sendGuardianCommand(linkId, type) }; "$text sent. Your child's phone runs it within a minute." }
                        catch (e: Exception) { e.message ?: "Could not send $text" }
                    }
                }) { Text(text, maxLines = 1) }
            }
        }
        if (!savedStrict) Text("Turn on strict mode and save the rules to use these.", style = MaterialTheme.typography.bodySmall, color = Premium.Muted)
        val commands = o?.optJSONArray("commands") ?: JSONArray()
        for (i in 0 until minOf(commands.length(), 3)) {
            val c = commands.optJSONObject(i) ?: continue
            val result = c.optString("result").takeIf { it.isNotBlank() && it != "null" }
            RuleLine(Fmt.command(c.optString("type")) + " · " + Fmt.time(c.optString("created_at")).substringAfter(", "),
                Fmt.label(c.optString("status")) + (result?.let { " · $it" } ?: ""))
        }
    }

    PremiumCard {
        PremiumSectionHeader("ACTIVITY", if (today == null) "Screen time" else Fmt.day(today.optString("report_date")) + ": " + Fmt.minutes(today.optInt("total_minutes")))
        if (today == null) Text("No activity report yet. Make sure strict mode is on and your child finished the setup checklist.", color = Premium.Muted)
        else {
            val apps = today.optJSONArray("apps") ?: JSONArray()
            for (i in 0 until minOf(apps.length(), 15)) {
                val a = apps.optJSONObject(i) ?: continue
                RuleLine(a.optString("label", a.optString("package")), Fmt.minutes(a.optInt("minutes")))
            }
        }
        if (usage.length() > 1) {
            Spacer(Modifier.height(6.dp))
            Text("Earlier this week", style = MaterialTheme.typography.titleSmall)
            for (i in 1 until usage.length()) {
                val d = usage.optJSONObject(i) ?: continue
                RuleLine(Fmt.day(d.optString("report_date")), Fmt.minutes(d.optInt("total_minutes")))
            }
        }
    }

    PremiumCard {
        PremiumSectionHeader("LOCATION & PROTECTION", "Phone status")
        val loc = state?.optJSONObject("location")
        if (loc != null) {
            RuleLine("Last location", Fmt.time(state?.optString("location_at")))
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                val uri = Uri.parse("geo:${loc.optDouble("latitude")},${loc.optDouble("longitude")}?q=${loc.optDouble("latitude")},${loc.optDouble("longitude")}(Child)")
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
            }) { Text("Open in maps") }
        } else Text(if (locationOn) "No location reported yet." else "Location sharing is off.", color = Premium.Muted)
        val prot = state?.optJSONObject("protection")
        if (prot != null) {
            listOf("service_running" to "Protection service", "usage_access" to "Usage access", "overlay" to "App blocking", "device_admin" to "Remote lock",
                "device_owner" to "Uninstall protection", "location" to "Location permission", "notifications" to "Notifications").forEach { (k, n) ->
                RuleLine(n, if (prot.optBoolean(k)) "On" else "Off")
            }
            Text("Last report " + Fmt.time(state?.optString("updated_at")), style = MaterialTheme.typography.bodySmall, color = Premium.Muted)
        }
    }

    val requests = o?.optJSONArray("time_requests") ?: JSONArray()
    val tamper = o?.optJSONArray("tamper_events") ?: JSONArray()
    if (requests.length() > 0 || tamper.length() > 0) PremiumCard {
        PremiumSectionHeader("REQUESTS & ALERTS", "Needs your attention")
        for (i in 0 until requests.length()) {
            val r = requests.optJSONObject(i) ?: continue
            val pending = r.optString("status") == "pending"
            RuleLine("Asked for ${r.optInt("minutes")} more min · " + Fmt.day(r.optString("for_date")), if (pending) "Waiting" else Fmt.label(r.optString("status")))
            if (pending) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(true, false).forEach { approve ->
                    val action: @Composable () -> Unit = { Text(if (approve) "Approve" else "Decline") }
                    val onAnswer: () -> Unit = {
                        scope.launch {
                            message = try { bg { FamilyApi.decideTimeRequest(r.optString("id"), approve) }; load(); if (approve) "Extra time approved." else "Request declined." }
                            catch (e: Exception) { e.message ?: "Could not answer request" }
                        }
                    }
                    if (approve) Button(onClick = onAnswer, modifier = Modifier.weight(1f)) { action() }
                    else OutlinedButton(onClick = onAnswer, modifier = Modifier.weight(1f)) { action() }
                }
            }
        }
        for (i in 0 until minOf(tamper.length(), 10)) {
            val t = tamper.optJSONObject(i) ?: continue
            Text("⚠ " + Fmt.tamper(t.optString("event")) + " · " + Fmt.time(t.optString("created_at")), color = Premium.Bad, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (message.isNotBlank()) Text(message, color = Premium.Blue)
}
