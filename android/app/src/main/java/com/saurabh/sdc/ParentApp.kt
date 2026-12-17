package com.saurabh.sdc

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

// =====================================================================
// SDC Parent: splash -> intro -> sign in -> tile dashboard -> detail screens.
// =====================================================================

@Composable
fun ParentFamilyApp() {
    var splash by rememberSaveable { mutableStateOf(true) }
    var welcomed by remember { mutableStateOf(Store.welcomed) }
    var authenticated by remember { mutableStateOf(!Store.access.isNullOrBlank()) }
    val screen = when { splash -> "splash"; !welcomed -> "intro"; !authenticated -> "auth"; else -> "home" }
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(screen, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) }, label = "parent-app") { s ->
            when (s) {
                "splash" -> SplashScreen("SDC Parent", "Family safety, made simple.") { splash = false }
                "intro" -> IntroScreen("SDC Parent", parentIntro) { Store.welcomed = true; welcomed = true }
                "auth" -> AuthScreen("SDC Parent", "parent") { authenticated = true }
                else -> ParentConsole(onLogout = { FamilyApi.logout(); authenticated = false })
            }
        }
        StatusBanner(Banner.text) { Banner.text = "" }
    }
}

private val parentIntro = listOf(
    IntroPage(SdcIcons.Shield, Glass.Cyan, "Family safety, done right", "Set healthy screen-time rules and look after your child's phone from one secure place."),
    IntroPage(SdcIcons.Chart, Glass.Indigo, "See what matters", "Daily screen time, the apps used most, location and phone health, updated through the day."),
    IntroPage(Icons.Rounded.Lock, Glass.Violet, "Act in a tap", "Lock the phone, make it ring, set bedtime and answer extra-time requests from anywhere.")
)

/** Everything the parent console shows for the selected child, plus the rules being edited. */
internal class ParentData {
    var links by mutableStateOf(JSONArray())
    var notifications by mutableStateOf(JSONArray())
    var selected by mutableStateOf("")
    var devices by mutableStateOf(JSONArray())
    var permissions by mutableStateOf(JSONArray())
    var consents by mutableStateOf(JSONArray())
    var reports by mutableStateOf(JSONArray())
    var checkins by mutableStateOf(JSONArray())
    var overview by mutableStateOf<JSONObject?>(null)
    var loaded by mutableStateOf(false)
    var invite by mutableStateOf<JSONObject?>(null)
    var cameraSessions by mutableStateOf(JSONArray())

    // Rules being edited; saved together.
    var strict by mutableStateOf(false)
    var limit by mutableStateOf("")
    var bedStart by mutableStateOf("")
    var bedEnd by mutableStateOf("")
    var locationOn by mutableStateOf(true)
    var blocked by mutableStateOf(setOf<String>())
    var saving by mutableStateOf(false)
    private var draftFor = ""

    val policy: JSONObject? get() = overview?.optJSONObject("policy")
    val savedStrict: Boolean get() = policy?.optBoolean("strict_mode") == true
    val savedLimit: Int? get() = policy?.let { if (it.isNull("daily_limit_minutes")) null else it.optInt("daily_limit_minutes") }
    val savedBedtime: String get() {
        val s = policy?.optString("bedtime_start").orEmpty(); val e = policy?.optString("bedtime_end").orEmpty()
        return if (s.isBlank() || s == "null" || e.isBlank() || e == "null") "" else "$s–$e"
    }
    val state: JSONObject? get() = overview?.optJSONArray("devices")?.optJSONObject(0)
    val usage: JSONArray get() = overview?.optJSONArray("usage") ?: JSONArray()
    val today: JSONObject? get() = usage.optJSONObject(0)?.takeIf { it.optString("report_date") == Guardian.today() } ?: usage.optJSONObject(0)
    val device: JSONObject? get() = devices.optJSONObject(0)
    val cameraSession: JSONObject? get() {
        val id = device?.optString("id").orEmpty()
        if (id.isBlank()) return null
        return (0 until cameraSessions.length()).mapNotNull { cameraSessions.optJSONObject(it) }
            .firstOrNull { it.optString("device_id") == id && it.optString("status") in listOf("requested", "approved", "active") }
    }
    val requests: JSONArray get() = overview?.optJSONArray("time_requests") ?: JSONArray()
    val tamper: JSONArray get() = overview?.optJSONArray("tamper_events") ?: JSONArray()
    val commands: JSONArray get() = overview?.optJSONArray("commands") ?: JSONArray()
    val pending: Int get() = (0 until requests.length()).count { requests.optJSONObject(it)?.optString("status") == "pending" }
    val unread: Int get() = (0 until notifications.length()).count { notifications.optJSONObject(it)?.isNull("read_at") == true }
    val childIndex: Int get() = (0 until links.length()).indexOfFirst { links.optJSONObject(it)?.optString("id") == selected }

    suspend fun loadLinks() {
        val result = onIo { FamilyApi.links() }
        links = result.optJSONArray("parent_links") ?: JSONArray()
        notifications = runCatching { onIo { FamilyApi.notifications() } }.getOrDefault(notifications)
        val ids = (0 until links.length()).map { links.optJSONObject(it)?.optString("id").orEmpty() }
        if (selected !in ids) select(ids.firstOrNull().orEmpty())
        loaded = true
        if (selected.isNotBlank()) loadChild()
    }

    fun select(id: String) {
        selected = id; overview = null; devices = JSONArray(); permissions = JSONArray(); consents = JSONArray()
        reports = JSONArray(); checkins = JSONArray(); draftFor = ""
    }

    suspend fun loadChild() {
        val id = selected.ifBlank { return }
        val result = onIo { FamilyApi.devices(id) }
        devices = result.optJSONArray("devices") ?: JSONArray()
        permissions = result.optJSONArray("permissions") ?: JSONArray()
        consents = result.optJSONArray("screen_time_consents") ?: JSONArray()
        reports = runCatching { onIo { FamilyApi.screenTime(id) } }.getOrDefault(JSONArray())
        checkins = runCatching { onIo { FamilyApi.checkins(id) } }.getOrDefault(JSONArray())
        cameraSessions = runCatching { onIo { FamilyApi.cameraSessions() } }.getOrDefault(cameraSessions)
        loadOverview()
    }

    suspend fun loadOverview() {
        val id = selected.ifBlank { return }
        val o = onIo { FamilyApi.guardianOverview(id) }
        overview = o
        if (draftFor != id) {
            val p = o.optJSONObject("policy")
            strict = p?.optBoolean("strict_mode") ?: false
            limit = if (p == null || p.isNull("daily_limit_minutes")) "" else p.optInt("daily_limit_minutes").toString()
            bedStart = p?.optString("bedtime_start")?.takeIf { it != "null" }.orEmpty()
            bedEnd = p?.optString("bedtime_end")?.takeIf { it != "null" }.orEmpty()
            locationOn = p?.optBoolean("location_enabled", true) ?: true
            val arr = p?.optJSONArray("blocked_packages") ?: JSONArray()
            blocked = (0 until arr.length()).map { arr.optString(it) }.toSet()
            draftFor = id
        }
    }

    /** Validates and saves every rule; returns a message for the banner. */
    suspend fun save(): String {
        val re = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")
        val bedSet = bedStart.isNotBlank() || bedEnd.isNotBlank()
        require(!bedSet || (re.matches(bedStart) && re.matches(bedEnd))) { "Invalid bedtime. Use 24-hour time like 21:30 and 07:00." }
        val minutes = limit.toIntOrNull()
        require(minutes == null || minutes in 1..1440) { "Invalid limit. Use 1 to 1440 minutes, or leave it empty for no limit." }
        saving = true
        try {
            val body = JSONObject().put("strict_mode", strict)
                .put("daily_limit_minutes", minutes ?: JSONObject.NULL)
                .put("bedtime_start", if (bedSet) bedStart else JSONObject.NULL)
                .put("bedtime_end", if (bedSet) bedEnd else JSONObject.NULL)
                .put("blocked_packages", JSONArray(blocked.sorted()))
                .put("location_enabled", locationOn)
            onIo { FamilyApi.saveGuardianPolicy(selected, body) }
            draftFor = ""
            loadOverview()
        } finally { saving = false }
        return "Saved. Your child's phone updates within a minute."
    }

    suspend fun command(type: String, name: String): String {
        onIo { FamilyApi.sendGuardianCommand(selected, type) }
        loadOverview()
        return "$name sent. Your child's phone runs it within a minute."
    }
}

@Composable
internal fun ParentConsole(startRoute: String = "home", onLogout: () -> Unit) {
    val data = remember { ParentData() }
    val act = rememberAct()
    var route by rememberSaveable(startRoute) { mutableStateOf(startRoute) }
    LaunchedEffect(Unit) { try { data.loadLinks() } catch (e: Exception) { data.loaded = true; Banner.show(e.message ?: "Could not load your family. Check your connection.") } }
    LaunchedEffect(data.selected) {
        var tick = 0
        while (data.selected.isNotBlank()) {
            delay(3_000); tick++
            runCatching {
                data.cameraSessions = onIo { FamilyApi.cameraSessions() }
                val active = data.cameraSession?.takeIf { it.optString("status") == "active" }
                if (active != null && route != "camera") route = "camera"
                if (active == null && route == "camera") route = "home"
            }
            if (tick % 10 == 0) runCatching { data.loadOverview() }
        }
    }
    BackHandler(enabled = route != "home") { route = "home" }
    val back = { route = "home" }
    val go: (String) -> Unit = { route = it }
    AnimatedContent(route, transitionSpec = {
        (fadeIn(tween(240)) + slideInHorizontally(tween(240)) { if (targetState == "home") -it / 12 else it / 12 }) togetherWith fadeOut(tween(150))
    }, label = "parent-route") { r ->
        when (r) {
            "rules" -> ParentRulesScreen(data, act, back)
            "bedtime" -> ParentBedtimeScreen(data, act, back)
            "apps" -> ParentAppsScreen(data, act, back)
            "activity" -> ParentActivityScreen(data, back)
            "location" -> ParentLocationScreen(data, act, back)
            "health" -> ParentHealthScreen(data, back)
            "requests" -> ParentRequestsScreen(data, act, back)
            "alerts" -> ParentAlertsScreen(data, back)
            "checkins" -> ParentCheckinsScreen(data, back)
            "notifications" -> ParentNotificationsScreen(data, act, back)
            "invite" -> ParentInviteScreen(data, act, back)
            "family" -> ParentFamilyScreen(data, act, back, go)
            "camera" -> data.cameraSession?.let { session -> CameraSessionScreen(session.optString("id"), false) { route = "home" } } ?: NoChild(back, "Camera session")
            "account" -> ParentAccountScreen(act, back, onLogout)
            else -> ParentHome(data, act, go)
        }
    }
}

// ---------------------------------------------------------------- home

@Composable
private fun ParentHome(d: ParentData, act: Act, go: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandMark(42.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(greeting(), style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
                Text("Dashboard", style = MaterialTheme.typography.titleLarge, color = Glass.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            CircleIconButton(Icons.Rounded.Notifications, "Notifications", d.unread) { go("notifications") }
            Spacer(Modifier.width(8.dp))
            CircleIconButton(Icons.Rounded.Person, "Account") { go("account") }
        }

        if (d.links.length() > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in 0 until d.links.length()) {
                val id = d.links.optJSONObject(i)?.optString("id").orEmpty()
                ChoiceChip("Child ${i + 1}", id == d.selected, Modifier.width(96.dp)) { d.select(id); act { d.loadChild() } }
            }
        }

        when {
            !d.loaded -> GlassCard(strong = true) {
                Text("Loading your family…", style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)), color = Glass.Cyan, trackColor = Color.White.copy(alpha = 0.08f))
            }
            d.links.length() == 0 -> GlassCard(strong = true) {
                IconBadge(SdcIcons.Family, Glass.Cyan, 52.dp)
                Text("Link your child's phone", style = MaterialTheme.typography.headlineSmall)
                Text("Create a one-time QR code here, then scan it in SDC Child Guardian on your child's phone.", color = Glass.Muted)
                PrimaryButton("Add a child") { go("invite") }
            }
            else -> ChildHero(d)
        }

        if (d.selected.isNotBlank()) {
            SectionTitle("Quick actions")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction("Lock", Icons.Rounded.Lock, Glass.Cyan, Modifier.weight(1f), d.savedStrict) { act { Banner.show(d.command("lock", "Lock")) } }
                QuickAction("Ring", SdcIcons.Ring, Glass.Violet, Modifier.weight(1f), d.savedStrict) { act { Banner.show(d.command("ring", "Ring")) } }
                QuickAction("Sync", Icons.Rounded.Refresh, Glass.Teal, Modifier.weight(1f), d.savedStrict) { act { Banner.show(d.command("sync_now", "Sync")) } }
                QuickAction("Locate", Icons.Rounded.LocationOn, Glass.Good, Modifier.weight(1f)) { go("location") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction("Camera request", Icons.Rounded.Videocam, Glass.Bad, Modifier.weight(1f), d.device != null) {
                    act {
                        val deviceId = d.device?.optString("id").orEmpty()
                        require(deviceId.isNotBlank()) { "Register your child's phone first." }
                        onIo { FamilyApi.requestCameraSession(deviceId) }
                        d.cameraSessions = onIo { FamilyApi.cameraSessions() }
                        Banner.show("Camera request sent. Your child must accept it on their phone.")
                    }
                }
                Spacer(Modifier.weight(1f))
            }
            d.cameraSession?.let { session ->
                GlassCard(strong = true, tint = Glass.Bad) {
                    Text("Camera sharing", style = MaterialTheme.typography.titleMedium)
                    Text(when (session.optString("status")) {
                        "requested" -> "Waiting for your child to accept or decline."
                        "approved" -> "Your child accepted. The server will verify Android camera permission before starting."
                        else -> "Camera session active."
                    }, style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
                    if (session.optString("status") == "approved") {
                        PrimaryButton("Start live camera") {
                            act {
                                onIo { FamilyApi.startCameraSession(session.optString("id")) }
                                d.cameraSessions = onIo { FamilyApi.cameraSessions() }
                                go("camera")
                            }
                        }
                    }
                }
            }
            if (d.overview != null && !d.savedStrict) Text("Turn on strict mode in Rules & limits to lock, ring or sync the phone.", style = MaterialTheme.typography.bodySmall, color = Glass.Faint)

            SectionTitle("Controls")
            val today = d.today
            val loc = d.state?.optJSONObject("location")
            val prot = d.state?.optJSONObject("protection")
            val protOn = prot?.let { p -> listOf("service_running", "usage_access", "overlay", "device_admin").all { p.optBoolean(it) } }
            val lastCheckin = d.checkins.optJSONObject(0)
            TileGrid(listOf(
                Tile("Rules & limits", if (d.overview == null) "Loading…" else if (!d.savedStrict) "Strict mode off" else d.savedLimit?.let { "Strict · " + Fmt.minutes(it) + " a day" } ?: "Strict · no limit",
                    SdcIcons.Shield, Glass.Cyan) { go("rules") },
                Tile("Bedtime", d.savedBedtime.ifBlank { "Not set" }, SdcIcons.Moon, Glass.Violet) { go("bedtime") },
                Tile("Blocked apps", d.blocked.size.let { if (it == 0) "No apps blocked" else "$it app" + (if (it > 1) "s" else "") + " blocked" }, SdcIcons.Block, Glass.Bad) { go("apps") },
                Tile("Activity", today?.let { Fmt.minutes(it.optInt("total_minutes")) + " · " + Fmt.day(it.optString("report_date")) } ?: "No report yet", SdcIcons.Chart, Glass.Indigo) { go("activity") },
                Tile("Location", if (loc != null) "Seen " + Fmt.time(d.state?.optString("location_at")).substringAfter(", ") else if (d.locationOn) "Waiting for the phone" else "Sharing off",
                    Icons.Rounded.LocationOn, Glass.Good) { go("location") },
                Tile("Phone health", d.device?.let { dev -> (if (dev.isNull("battery_pct")) "" else "Battery ${dev.optInt("battery_pct")}% · ") + (if (protOn == false) "Needs attention" else "Protected") } ?: "No phone yet",
                    SdcIcons.Phone, Glass.Teal, badge = if (protOn == false) "!" else null) { go("health") },
                Tile("Requests", if (d.pending > 0) "${d.pending} waiting for you" else "Nothing waiting", SdcIcons.Hourglass, Glass.Warn,
                    badge = if (d.pending > 0) d.pending.toString() else null) { go("requests") },
                Tile("Alerts", if (d.tamper.length() > 0) "${d.tamper.length()} settings change" + (if (d.tamper.length() > 1) "s" else "") else "All clear", Icons.Rounded.Warning, Glass.Pink,
                    badge = if (d.tamper.length() > 0) d.tamper.length().toString() else null) { go("alerts") },
                Tile("Check-ins", lastCheckin?.let { "Last " + Fmt.time(it.optString("created_at")) } ?: "None yet", Icons.Rounded.ThumbUp, Glass.Good) { go("checkins") },
                Tile("Notifications", if (d.unread > 0) "${d.unread} unread" else "All caught up", Icons.Rounded.Notifications, Glass.Violet,
                    badge = if (d.unread > 0) d.unread.toString() else null) { go("notifications") }
            ))
        }

        SectionTitle("Family")
        TileGrid(listOf(
            Tile("Add a child", "Create a QR invitation", SdcIcons.Qr, Glass.Cyan) { go("invite") },
            Tile("Manage family", d.links.length().let { "$it child" + (if (it == 1) "" else "ren") + " linked" }, SdcIcons.Family, Glass.Violet) { go("family") },
            Tile("Account", "Security and sign out", Icons.Rounded.Settings, Glass.Indigo) { go("account") },
            Tile("Refresh", "Get the latest data", Icons.Rounded.Refresh, Glass.Teal) { act { d.loadLinks(); Banner.show("Everything is up to date.") } }
        ))
        AppFooter("Your child's phone always shows that SDC is on and lists what you can see.")
    }
}

@Composable
private fun ChildHero(d: ParentData) {
    val dev = d.device
    val used = d.today?.optInt("total_minutes")
    val limit = d.savedLimit
    GlassCard(strong = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Child ${d.childIndex + 1}")
                Text(dev?.optString("name")?.ifBlank { null } ?: "Child's phone", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (dev == null) "No phone registered yet" else "Updated " + Fmt.time(dev.optString("last_seen_at")), style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
            }
            Spacer(Modifier.width(8.dp))
            if (d.overview != null) Pill(if (d.savedStrict) "Strict on" else "Strict off", if (d.savedStrict) Glass.Good else Glass.Warn)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(if (used != null && limit != null && limit > 0) used / limit.toFloat() else 0f, if (used != null && limit != null && used >= limit) Glass.Bad else Glass.Cyan) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(used?.let { shortMinutes(it) } ?: "—", style = MaterialTheme.typography.titleLarge)
                    Text(if (limit != null) "of " + shortMinutes(limit) else "today", style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniStat("Battery", dev?.takeUnless { it.isNull("battery_pct") }?.let { "${it.optInt("battery_pct")}%" } ?: "—", Glass.Good)
                MiniStat("Bedtime", d.savedBedtime.ifBlank { "Not set" })
                MiniStat("Blocked apps", d.blocked.size.toString())
            }
        }
    }
}

internal fun shortMinutes(m: Int): String = if (m < 60) "${m}m" else "${m / 60}h" + if (m % 60 > 0) " ${m % 60}m" else ""

@Composable
private fun SaveRulesButton(d: ParentData, act: Act) {
    PrimaryButton(if (d.saving) "Saving…" else "Save changes", !d.saving && d.selected.isNotBlank()) { act { Banner.show(d.save()) } }
}

@Composable
private fun NoChild(back: () -> Unit, title: String) = DetailScreen(title, onBack = back) {
    EmptyState(SdcIcons.Family, Glass.Cyan, "No child linked yet", "Link your child's phone from Add a child on the dashboard first.")
}

// ---------------------------------------------------------------- rules

@Composable
private fun ParentRulesScreen(d: ParentData, act: Act, back: () -> Unit) {
    if (d.selected.isBlank()) return NoChild(back, "Rules & limits")
    DetailScreen("Rules & limits", "Applied on your child's phone within a minute", back) {
        GlassCard(strong = true, tint = if (d.strict) Glass.Cyan else null) {
            SwitchRow("Strict mode", "Turns on app blocking, the daily limit, bedtime, activity reports and remote actions.", d.strict) { d.strict = it }
        }
        GlassCard {
            Text("Daily screen time", style = MaterialTheme.typography.titleMedium)
            Text("How long your child can use apps each day. Calls and emergency services always work.", style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("" to "No limit", "60" to "1 h", "120" to "2 h", "180" to "3 h").forEach { (v, label) ->
                    ChoiceChip(label, d.limit == v, Modifier.weight(1f)) { d.limit = v }
                }
            }
            GlassField(d.limit, { v -> d.limit = v.filter { it.isDigit() }.take(4) }, "Custom limit in minutes", placeholder = "No limit", number = true)
        }
        SaveRulesButton(d, act)
        AppFooter("Your child can always see these rules on their phone.")
    }
}

@Composable
private fun ParentBedtimeScreen(d: ParentData, act: Act, back: () -> Unit) {
    if (d.selected.isBlank()) return NoChild(back, "Bedtime")
    DetailScreen("Bedtime", "Apps pause during these hours", back) {
        GlassCard(strong = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(SdcIcons.Moon, Glass.Violet, 48.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(if (d.bedStart.isNotBlank() && d.bedEnd.isNotBlank()) "${d.bedStart} – ${d.bedEnd}" else "No bedtime", style = MaterialTheme.typography.headlineSmall)
                    Text("Calls and emergency services keep working.", style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
                }
            }
        }
        GlassCard {
            Text("Quick choices", style = MaterialTheme.typography.titleMedium)
            listOf(listOf("21:00" to "06:30", "21:30" to "07:00"), listOf("22:00" to "07:00", "" to "")).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (s, e) ->
                        ChoiceChip(if (s.isBlank()) "No bedtime" else "$s – $e", d.bedStart == s && d.bedEnd == e, Modifier.weight(1f)) { d.bedStart = s; d.bedEnd = e }
                    }
                }
            }
            Text("Or set your own (24-hour time)", style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassField(d.bedStart, { d.bedStart = it.take(5) }, "Starts", Modifier.weight(1f), placeholder = "21:30")
                GlassField(d.bedEnd, { d.bedEnd = it.take(5) }, "Ends", Modifier.weight(1f), placeholder = "07:00")
            }
        }
        SaveRulesButton(d, act)
    }
}

@Composable
private fun ParentAppsScreen(d: ParentData, act: Act, back: () -> Unit) {
    if (d.selected.isBlank()) return NoChild(back, "Blocked apps")
    var query by remember { mutableStateOf("") }
    val installed = d.state?.optJSONArray("installed_apps") ?: JSONArray()
    DetailScreen("Blocked apps", "${d.blocked.size} blocked on your child's phone", back) {
        if (installed.length() == 0) EmptyState(SdcIcons.Apps, Glass.Indigo, "App list not ready", "The list appears after your child's phone sends its first report with strict mode on.")
        else {
            if (installed.length() > 8) GlassField(query, { query = it }, "Search apps")
            GlassCard {
                var first = true
                for (i in 0 until installed.length()) {
                    val app = installed.optJSONObject(i) ?: continue
                    val pkg = app.optString("package"); val label = app.optString("label", pkg)
                    if (query.isNotBlank() && !label.contains(query, true)) continue
                    if (!first) Hairline(); first = false
                    val isBlocked = pkg in d.blocked
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Checkbox) { d.blocked = if (isBlocked) d.blocked - pkg else d.blocked + pkg }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(if (isBlocked) SdcIcons.Block else SdcIcons.Apps, if (isBlocked) Glass.Bad else Glass.Indigo, 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.titleSmall)
                            Text(if (isBlocked) "Blocked" else "Allowed", style = MaterialTheme.typography.bodySmall, color = if (isBlocked) Glass.Bad else Glass.Muted)
                        }
                        Checkbox(isBlocked, { on -> d.blocked = if (on) d.blocked + pkg else d.blocked - pkg },
                            colors = CheckboxDefaults.colors(checkedColor = Glass.Bad, uncheckedColor = Glass.Muted, checkmarkColor = Color.White))
                    }
                }
            }
        }
        val galleryPackages = (0 until installed.length()).mapNotNull { i ->
            installed.optJSONObject(i)?.let { app ->
                val pkg = app.optString("package")
                val label = app.optString("label", pkg)
                if (label.contains("gallery", true) || label.contains("photos", true) ||
                    pkg.contains("gallery", true) || pkg.contains("photos", true)) pkg else null
            }
        }.toSet()
        if (galleryPackages.isNotEmpty()) {
            SecondaryButton("Select Gallery & Photos apps") {
                d.blocked = d.blocked + galleryPackages
                Banner.show("${galleryPackages.size} Gallery/Photos app(s) selected. Tap Save rules to apply.")
            }
        }
        SaveRulesButton(d, act)
    }
}

// ---------------------------------------------------------------- activity & status

@Composable
private fun ParentActivityScreen(d: ParentData, back: () -> Unit) {
    if (d.selected.isBlank()) return NoChild(back, "Activity")
    val today = d.today
    DetailScreen("Activity", "Screen time reported by your child's phone", back) {
        if (today == null && d.reports.length() == 0) {
            EmptyState(SdcIcons.Chart, Glass.Indigo, "No activity yet", "Turn on strict mode and make sure your child finished the setup checklist on their phone.")
            return@DetailScreen
        }
        if (today != null) {
            val used = today.optInt("total_minutes"); val limit = d.savedLimit
            GlassCard(strong = true) {
                Eyebrow(Fmt.day(today.optString("report_date")))
                Text(Fmt.minutes(used), style = MaterialTheme.typography.displaySmall)
                if (limit != null) {
                    LinearProgressIndicator({ (used / limit.toFloat()).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        color = if (used >= limit) Glass.Bad else Glass.Cyan, trackColor = Color.White.copy(alpha = 0.08f))
                    Text(if (used >= limit) "Daily limit of ${Fmt.minutes(limit)} reached" else Fmt.minutes(limit - used) + " left of " + Fmt.minutes(limit),
                        style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
                } else Text("No daily limit set", style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
            }
            val apps = today.optJSONArray("apps") ?: JSONArray()
            if (apps.length() > 0) GlassCard {
                Text("Most used apps", style = MaterialTheme.typography.titleMedium)
                val max = (0 until apps.length()).maxOf { apps.optJSONObject(it)?.optInt("minutes") ?: 0 }.coerceAtLeast(1)
                for (i in 0 until minOf(apps.length(), 15)) {
                    val a = apps.optJSONObject(i) ?: continue
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row { Text(a.optString("label", a.optString("package")), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text(Fmt.minutes(a.optInt("minutes")), style = MaterialTheme.typography.bodyMedium, color = Glass.Muted) }
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.06f))) {
                            Box(Modifier.fillMaxWidth(a.optInt("minutes") / max.toFloat()).fillMaxHeight().clip(RoundedCornerShape(50)).background(Glass.Accent))
                        }
                    }
                }
            }
        }
        val days = if (d.usage.length() > 1) d.usage else d.reports
        if (days.length() > 0) GlassCard {
            Text("Recent days", style = MaterialTheme.typography.titleMedium)
            for (i in 0 until minOf(days.length(), 7)) {
                val day = days.optJSONObject(i) ?: continue
                if (i > 0) Hairline()
                InfoRow(Fmt.day(day.optString("report_date")), Fmt.minutes(day.optInt("total_minutes")))
            }
        }
    }
}

@Composable
private fun ParentLocationScreen(d: ParentData, act: Act, back: () -> Unit) {
    if (d.selected.isBlank()) return NoChild(back, "Location")
    val context = LocalContext.current
    val loc = d.state?.optJSONObject("location")
    DetailScreen("Location", "Where your child's phone was last seen", back) {
        GlassCard(strong = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.LocationOn, Glass.Good, 48.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (loc != null) "Last known location" else "No location yet", style = MaterialTheme.typography.titleMedium)
                    Text(if (loc != null) Fmt.time(d.state?.optString("location_at")) + (if (loc.has("accuracy")) " · within ${loc.optInt("accuracy")} m" else "")
                        else if (d.locationOn) "The phone sends its location every few minutes while strict mode is on." else "Location sharing is turned off.",
                        style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
                }
            }
            if (loc != null) PrimaryButton("Open in maps") {
                val lat = loc.optDouble("latitude"); val lng = loc.optDouble("longitude")
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lng?q=$lat,$lng(Child)"))) }
                    .onFailure { Banner.show("Could not open a maps app on this phone.") }
            }
        }
        GlassCard {
            SwitchRow("Share location", "Lets you see where the phone is. Your child is told this is on.", d.locationOn) { d.locationOn = it }
        }
        SaveRulesButton(d, act)
    }
}

@Composable
private fun ParentHealthScreen(d: ParentData, back: () -> Unit) {
    if (d.selected.isBlank()) return NoChild(back, "Phone health")
    val dev = d.device
    DetailScreen("Phone health", "Status sent by your child's phone", back) {
        if (dev == null) { EmptyState(SdcIcons.Phone, Glass.Teal, "No phone registered", "Ask your child to tap Register this phone in SDC Child Guardian."); return@DetailScreen }
        GlassCard(strong = true) {
            Text(dev.optString("name"), style = MaterialTheme.typography.titleLarge)
            Text(dev.optString("manufacturer").replaceFirstChar { it.uppercase() } + " " + dev.optString("model") + " · Android " + dev.optString("os_version"), style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatBox("Battery", if (dev.isNull("battery_pct")) "—" else "${dev.optInt("battery_pct")}%", SdcIcons.Battery, Glass.Good, Modifier.weight(1f))
                StatBox("Free storage", if (dev.isNull("storage_free_mb")) "—" else String.format(Locale.US, "%.1f GB", dev.optLong("storage_free_mb") / 1024.0), SdcIcons.Apps, Glass.Indigo, Modifier.weight(1f))
            }
            InfoRow("Last update", Fmt.time(dev.optString("last_seen_at")))
            InfoRow("Registration", if (dev.optBoolean("approved")) "Registered" else "Pending", if (dev.optBoolean("approved")) Glass.Good else Glass.Warn)
        }
        val prot = d.state?.optJSONObject("protection")
        if (prot != null) GlassCard {
            Text("Protection", style = MaterialTheme.typography.titleMedium)
            listOf("service_running" to "Protection service", "usage_access" to "Usage access", "overlay" to "App blocking", "device_admin" to "Remote lock",
                "device_owner" to "Uninstall protection", "location" to "Location permission", "notifications" to "Notifications").forEachIndexed { i, (k, n) ->
                if (i > 0) Hairline()
                StatusLine(n, prot.optBoolean(k))
            }
            Text("Last report " + Fmt.time(d.state?.optString("updated_at")), style = MaterialTheme.typography.bodySmall, color = Glass.Faint)
        }
        if (d.permissions.length() > 0 || d.consents.length() > 0) GlassCard {
            Text("Sharing permissions", style = MaterialTheme.typography.titleMedium)
            for (i in 0 until d.permissions.length()) {
                val p = d.permissions.optJSONObject(i) ?: continue
                StatusLine(Fmt.label(p.optString("permission")), p.optString("status") == "granted")
            }
            for (i in 0 until d.consents.length()) StatusLine("Daily total sharing", d.consents.optJSONObject(i)?.optString("status") == "granted")
        }
    }
}

@Composable
internal fun StatBox(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Column(modifier.glass(RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        IconBadge(icon, tint, 34.dp)
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
    }
}

@Composable
internal fun StatusLine(name: String, on: Boolean, onText: String = "On", offText: String = "Off") {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (on) Glass.Good else Glass.Warn))
        Spacer(Modifier.width(12.dp))
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(if (on) onText else offText, style = MaterialTheme.typography.labelMedium, color = if (on) Glass.Good else Glass.Warn)
    }
}

// ---------------------------------------------------------------- requests, alerts, check-ins, notifications

@Composable
private fun ParentRequestsScreen(d: ParentData, act: Act, back: () -> Unit) {
    if (d.selected.isBlank()) return NoChild(back, "Requests")
    DetailScreen("Requests", "Extra time your child asked for", back) {
        if (d.requests.length() == 0) EmptyState(SdcIcons.Hourglass, Glass.Warn, "Nothing waiting", "When your child asks for more time from the block screen, it appears here.")
        for (i in 0 until d.requests.length()) {
            val r = d.requests.optJSONObject(i) ?: continue
            val pending = r.optString("status") == "pending"
            GlassCard(tint = if (pending) Glass.Warn else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(SdcIcons.Hourglass, Glass.Warn, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${r.optInt("minutes")} more minutes", style = MaterialTheme.typography.titleMedium)
                        Text("For " + Fmt.day(r.optString("for_date")).lowercase(Locale.ENGLISH).replaceFirstChar { it.uppercase() } + " · asked " + Fmt.time(r.optString("created_at")).substringAfter(", "),
                            style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
                    }
                    Pill(if (pending) "Waiting" else Fmt.label(r.optString("status")), if (pending) Glass.Warn else if (r.optString("status") == "approved") Glass.Good else Glass.Muted)
                }
                if (pending) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("Decline", modifier = Modifier.weight(1f)) { act { onIo { FamilyApi.decideTimeRequest(r.optString("id"), false) }; d.loadOverview(); Banner.show("Request declined.") } }
                    PrimaryButton("Approve", modifier = Modifier.weight(1f)) { act { onIo { FamilyApi.decideTimeRequest(r.optString("id"), true) }; d.loadOverview(); Banner.show("Extra time approved.") } }
                }
            }
        }
    }
}

@Composable
private fun ParentAlertsScreen(d: ParentData, back: () -> Unit) {
    if (d.selected.isBlank()) return NoChild(back, "Alerts")
    DetailScreen("Alerts", "Changes to protection on your child's phone", back) {
        if (d.tamper.length() == 0) EmptyState(Icons.Rounded.CheckCircle, Glass.Good, "All clear", "Nobody has switched off any protection setting on your child's phone.")
        else GlassCard {
            for (i in 0 until minOf(d.tamper.length(), 20)) {
                val t = d.tamper.optJSONObject(i) ?: continue
                if (i > 0) Hairline()
                ListRow(Icons.Rounded.Warning, Glass.Pink, Fmt.tamper(t.optString("event")), Fmt.time(t.optString("created_at")))
            }
        }
        if (d.commands.length() > 0) {
            SectionTitle("Remote action history")
            GlassCard {
                for (i in 0 until minOf(d.commands.length(), 10)) {
                    val c = d.commands.optJSONObject(i) ?: continue
                    if (i > 0) Hairline()
                    val result = c.optString("result").takeIf { it.isNotBlank() && it != "null" }
                    val done = c.optString("status") == "done"
                    ListRow(if (c.optString("type") == "lock") Icons.Rounded.Lock else if (c.optString("type") == "ring") SdcIcons.Ring else Icons.Rounded.Refresh, Glass.Cyan,
                        Fmt.command(c.optString("type")), Fmt.time(c.optString("created_at")), result ?: Fmt.label(c.optString("status")), if (done) Glass.Good else Glass.Muted)
                }
            }
        }
    }
}

@Composable
private fun ParentCheckinsScreen(d: ParentData, back: () -> Unit) {
    if (d.selected.isBlank()) return NoChild(back, "Check-ins")
    DetailScreen("Check-ins", "Messages your child sent with one tap", back) {
        if (d.checkins.length() == 0) EmptyState(Icons.Rounded.ThumbUp, Glass.Good, "No check-ins yet", "Your child can tap I'm okay or Need help in their app. You'll get a notification.")
        else GlassCard {
            for (i in 0 until d.checkins.length()) {
                val item = d.checkins.optJSONObject(i) ?: continue
                val sos = item.optString("message").startsWith("SOS", true)
                if (i > 0) Hairline()
                ListRow(if (sos) Icons.Rounded.Warning else Icons.Rounded.ThumbUp, if (sos) Glass.Bad else Glass.Good,
                    if (sos) "Help requested" else item.optString("message").replaceFirstChar { it.uppercase() }, Fmt.time(item.optString("created_at")))
            }
        }
    }
}

@Composable
private fun ParentNotificationsScreen(d: ParentData, act: Act, back: () -> Unit) {
    DetailScreen("Notifications", if (d.unread > 0) "${d.unread} unread" else "All caught up", back) {
        if (d.notifications.length() == 0) EmptyState(Icons.Rounded.Notifications, Glass.Violet, "No notifications", "Requests, check-ins and alerts from your child appear here.")
        for (i in 0 until d.notifications.length()) {
            val n = d.notifications.optJSONObject(i) ?: continue
            val unread = n.isNull("read_at")
            GlassCard(tint = if (unread) Glass.Violet else null) {
                Row(verticalAlignment = Alignment.Top) {
                    IconBadge(Icons.Rounded.Notifications, if (unread) Glass.Violet else Glass.Faint, 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(n.optString("title"), style = MaterialTheme.typography.titleSmall)
                        Text(n.optString("body"), style = MaterialTheme.typography.bodyMedium, color = Glass.Muted)
                        Text(Fmt.time(n.optString("created_at")), style = MaterialTheme.typography.bodySmall, color = Glass.Faint)
                    }
                }
                if (unread) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    LinkButton("Mark as read") { act { onIo { FamilyApi.markNotificationRead(n.optString("id")) }; d.notifications = onIo { FamilyApi.notifications() } } }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- family

@Composable
private fun ParentInviteScreen(d: ParentData, act: Act, back: () -> Unit) {
    val context = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    val invite = d.invite
    DetailScreen("Add a child", "Link a new phone with a one-time QR code", back) {
        if (invite == null) {
            GlassCard(strong = true) {
                IconBadge(SdcIcons.Qr, Glass.Cyan, 52.dp)
                Text("How it works", style = MaterialTheme.typography.titleLarge)
                listOf(
                    "Install SDC Child Guardian on your child's phone.",
                    "Sign in there with your child's own account.",
                    "Tap Scan parent's QR code and point it at this screen."
                ).forEachIndexed { i, step -> StepRow(i + 1, step) }
            }
            PrimaryButton(if (busy) "Creating…" else "Create QR invitation", !busy) {
                busy = true
                act { try { d.invite = onIo { FamilyApi.createInvite() } } finally { busy = false } }
            }
        } else {
            val token = invite.optString("token")
            val qr = remember(token) { makeQr(token) }
            GlassCard(strong = true) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.clip(RoundedCornerShape(22.dp)).background(Color.White).padding(14.dp)) {
                        qr?.let { Image(it.asImageBitmap(), "One-time family invitation QR code", Modifier.size(200.dp)) }
                    }
                    Pill("Expires " + Fmt.time(invite.optString("expires_at")).substringAfter(", "), Glass.Warn)
                    Text("Scan this in SDC Child Guardian. It works once.", style = MaterialTheme.typography.bodyMedium, color = Glass.Muted, textAlign = TextAlign.Center)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Copy code", modifier = Modifier.weight(1f)) {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("SDC one-time invitation code", token))
                    Banner.show("Code copied. It expires in 10 minutes.")
                }
                SecondaryButton("Share code", modifier = Modifier.weight(1f)) {
                    val share = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "SDC family invitation code: $token") }
                    context.startActivity(Intent.createChooser(share, "Share family invitation"))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                LinkButton("Done, refresh my family") { d.invite = null; act { d.loadLinks() }; back() }
            }
        }
    }
}

@Composable
internal fun StepRow(number: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).glass(CircleShape, tint = Glass.Cyan), contentAlignment = Alignment.Center) {
            Text(number.toString(), style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Glass.Text)
    }
}

@Composable
private fun ParentFamilyScreen(d: ParentData, act: Act, back: () -> Unit, go: (String) -> Unit) {
    var confirmUnlink by remember { mutableStateOf("") }
    DetailScreen("Manage family", "Children linked to your account", back) {
        if (d.links.length() == 0) EmptyState(SdcIcons.Family, Glass.Violet, "No children linked", "Create a QR invitation to link your child's phone.")
        for (i in 0 until d.links.length()) {
            val link = d.links.optJSONObject(i) ?: continue
            val id = link.optString("id")
            GlassCard(tint = if (id == d.selected) Glass.Cyan else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Person, Glass.Violet, 42.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Child ${i + 1}", style = MaterialTheme.typography.titleMedium)
                        Text("Linked " + Fmt.time(link.optString("accepted_at")), style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
                    }
                    Pill(Fmt.label(link.optString("status")), if (link.optString("status") == "active") Glass.Good else Glass.Muted)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton(if (id == d.selected) "Viewing" else "View", id != d.selected, Modifier.weight(1f)) { d.select(id); act { d.loadChild() }; back() }
                    SecondaryButton("Unlink", modifier = Modifier.weight(1f), color = Glass.Bad) { confirmUnlink = id }
                }
            }
        }
        PrimaryButton("Add a child") { go("invite") }
    }
    if (confirmUnlink.isNotBlank()) ConfirmDialog(
        "Unlink this child?", "Their rules stop right away and you will no longer see their activity. You'll need a new QR code to link again.", "Unlink",
        onDismiss = { confirmUnlink = "" }
    ) {
        val id = confirmUnlink
        act { onIo { FamilyApi.revokeLink(id) }; d.loadLinks(); Banner.show("Child unlinked.") }
    }
}

@Composable
private fun ParentAccountScreen(act: Act, back: () -> Unit, onLogout: () -> Unit) {
    var showDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    DetailScreen("Account", "Security and privacy", back) {
        AccountCard("Parent account")
        GlassCard {
            NavRow("Recent sign-ins", "Check where this account was used", SdcIcons.Shield, Glass.Cyan) {
                act { val s = onIo { FamilyApi.security() }; Banner.show("Recent sign-ins on this account: " + (s.optJSONArray("logins")?.length() ?: 0)) }
            }
            Hairline()
            NavRow("Privacy promise", "Messages, photos, calls and typing are never collected", SdcIcons.Eye, Glass.Teal) {
                Banner.show("SDC never reads messages, typing, photos or calls. Camera sharing only runs after your child accepts, grants Android permission and keeps the app open.")
            }
        }
        SecondaryButton("Sign out") { onLogout() }
        SecondaryButton("Delete account and data", color = Glass.Bad) { showDelete = true }
        AppFooter("SDC Parent · version " + BuildConfig.VERSION_NAME)
    }
    if (showDelete) DeleteAccountDialog(deleting, { if (!deleting) showDelete = false }) {
        deleting = true
        act { try { onIo { FamilyApi.deleteAccount() }; onLogout() } finally { deleting = false; showDelete = false } }
    }
}

@Composable
internal fun AccountCard(role: String) {
    GlassCard(strong = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(54.dp).clip(CircleShape).background(Glass.Accent), contentAlignment = Alignment.Center) {
                Text(Store.email?.firstOrNull()?.uppercase() ?: "S", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(role, style = MaterialTheme.typography.titleMedium)
                Text(Store.email ?: "Signed in", style = MaterialTheme.typography.bodySmall, color = Glass.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Pill("Secure", Glass.Good)
        }
    }
}

internal fun makeQr(value: String): Bitmap? = runCatching {
    val matrix = MultiFormatWriter().encode(value, BarcodeFormat.QR_CODE, 520, 520)
    Bitmap.createBitmap(520, 520, Bitmap.Config.ARGB_8888).also { bitmap ->
        for (x in 0 until 520) for (y in 0 until 520) bitmap.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
    }
}.getOrNull()
