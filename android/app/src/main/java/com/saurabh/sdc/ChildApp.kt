package com.saurabh.sdc

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// =====================================================================
// SDC Child Guardian: splash -> intro -> sign in -> tile home -> detail screens.
// Everything the parent can see or do is listed openly in this app.
// =====================================================================

@Composable
fun ChildFamilyApp() {
    val context = LocalContext.current
    var splash by rememberSaveable { mutableStateOf(true) }
    var welcomed by remember { mutableStateOf(Store.welcomed) }
    var authenticated by remember { mutableStateOf(!Store.access.isNullOrBlank()) }
    val screen = when { splash -> "splash"; !welcomed -> "intro"; !authenticated -> "auth"; else -> "home" }
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(screen, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) }, label = "child-app") { s ->
            when (s) {
                "splash" -> SplashScreen("SDC Child Guardian", "Safe, open and always on your side.") { splash = false }
                "intro" -> IntroScreen("SDC Child Guardian", childIntro) { Store.welcomed = true; welcomed = true }
                "auth" -> AuthScreen("SDC Child Guardian", "child") { authenticated = true }
                else -> ChildConsole(onLogout = {
                    DailyScreenTimeSync.disable(context); DeviceStatusSync.disable(context)
                    context.stopService(Intent(context, GuardianService::class.java))
                    FamilyApi.logout(); authenticated = false
                })
            }
        }
        StatusBanner(Banner.text) { Banner.text = "" }
    }
}

private val childIntro = listOf(
    IntroPage(SdcIcons.Shield, Glass.Cyan, "Your phone, safely set up", "SDC applies your family's rules and keeps you connected with your parent."),
    IntroPage(SdcIcons.Eye, Glass.Teal, "Nothing is hidden", "This app always shows what your parent can see. Messages, photos, calls and typing are never collected."),
    IntroPage(Icons.Rounded.ThumbUp, Glass.Good, "Help in one tap", "Tell your parent you're okay, or send a help alert whenever you need to.")
)

internal class ChildData {
    var links by mutableStateOf(JSONArray())
    var loaded by mutableStateOf(false)
    var cameraSessions by mutableStateOf(JSONArray())
    var deviceId by mutableStateOf(Store.deviceId ?: "")
    var policy by mutableStateOf(Guardian.cachedPolicy())
    var consent by mutableStateOf(false)
    var autoShare by mutableStateOf(Store.dailyScreenTimeSync)
    var inviteCode by mutableStateOf("")
    var busy by mutableStateOf(false)
    val pendingCameraSession: JSONObject? get() = (0 until cameraSessions.length()).mapNotNull { cameraSessions.optJSONObject(it) }.firstOrNull { it.optString("status") == "requested" && it.optString("kind") == "camera" }
    val activeCameraSession: JSONObject? get() = (0 until cameraSessions.length()).mapNotNull { cameraSessions.optJSONObject(it) }.firstOrNull { it.optString("status") == "active" && it.optString("kind") == "camera" }

    var usage by mutableStateOf(false)
    var overlay by mutableStateOf(false)
    var admin by mutableStateOf(false)
    var owner by mutableStateOf(false)
    var location by mutableStateOf(false)
    var bgLocation by mutableStateOf(false)
    var notif by mutableStateOf(false)
    var todayMinutes by mutableStateOf<Int?>(null)

    val activeLinks: Int get() = (0 until links.length()).count { links.optJSONObject(it)?.optString("status") == "active" }
    val strict: Boolean get() = policy.strict
    val ready: Boolean get() = activeLinks > 0 && deviceId.isNotBlank()

    /** Setup steps the child phone needs, in order. */
    val steps: List<Pair<String, Boolean>> get() = listOfNotNull(
        "Usage access" to usage, "Display over other apps" to overlay, "Notifications" to notif,
        "Location" to location, if (location && Build.VERSION.SDK_INT >= 29) "Location all the time" to bgLocation else null, "Device admin" to admin
    )
    val stepsDone: Int get() = steps.count { it.second }

    fun checkPermissions(c: Context) {
        usage = Guardian.hasUsageAccess(c); overlay = Guardian.hasOverlay(c); admin = Guardian.isAdminActive(c); owner = Guardian.isDeviceOwner(c)
        location = Guardian.hasLocation(c); bgLocation = Guardian.hasBackgroundLocation(c); notif = Guardian.hasNotifications(c)
        todayMinutes = if (usage) runCatching { UsageAccess.todayMinutes(c) }.getOrNull() else null
    }

    suspend fun refresh(c: Context) {
        links = onIo { FamilyApi.links() }.optJSONArray("child_links") ?: JSONArray()
        cameraSessions = runCatching { onIo { FamilyApi.cameraSessions() } }.getOrDefault(cameraSessions)
        autoShare = Store.dailyScreenTimeSync
        loaded = true
        if (deviceId.isNotBlank()) {
            consent = runCatching { onIo { FamilyApi.screenTimeConsent(deviceId).optString("status") == "granted" } }.getOrDefault(consent)
            if (activeLinks > 0) {
                val result = onIo { FamilyApi.myGuardianPolicy(deviceId, Guardian.today()) }
                Store.guardianPolicy = (result.optJSONObject("policy") ?: JSONObject()).toString()
                policy = Guardian.cachedPolicy()
                GuardianService.start(c)
            }
        }
    }

    suspend fun register(c: Context) {
        busy = true
        try {
            val info = onIo { Perms.deviceInfo(c) }
            val registered = onIo { FamilyApi.registerDevice(Build.MANUFACTURER + " " + Build.MODEL, info) }
            deviceId = registered.optString("id"); Store.deviceId = deviceId
            onIo { FamilyApi.heartbeat(deviceId, Perms.deviceInfo(c)) }
            DeviceStatusSync.enable(c)
            GuardianService.start(c, syncNow = true)
            Banner.show("This phone is registered.")
            refresh(c)
        } finally { busy = false }
    }

    suspend fun connect(c: Context) {
        val code = normalizeInvitationCode(inviteCode)
        require(code.length in 40..60) { "Invalid invitation code. Paste the full one-time code or scan your parent's QR again." }
        busy = true
        try {
            val accepted = onIo { FamilyApi.acceptInvite(code) }
            inviteCode = ""
            Banner.show(if (accepted.optString("status") == "active") "Connected to your parent." else "Invitation accepted. Updating your family link…")
            refresh(c)
        } catch (e: Api.ApiError) {
            throw IllegalStateException(when (e.code) {
                400 -> e.message ?: "Use a separate child account to accept this invitation."
                401 -> "Your session expired. Sign out and sign in to the child account again."
                410 -> "This invitation has expired or was already used. Ask your parent for a new QR code."
                else -> "Connection failed (" + e.code + "): " + (e.message ?: "Please try again.")
            })
        } finally { busy = false }
    }
}

@Composable
internal fun ChildConsole(startRoute: String = "home", onLogout: () -> Unit) {
    val context = LocalContext.current
    val data = remember { ChildData() }
    val act = rememberAct()
    var route by rememberSaveable(startRoute) { mutableStateOf(startRoute) }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        if (!result.contents.isNullOrBlank()) {
            data.inviteCode = normalizeInvitationCode(result.contents)
            if (data.inviteCode.length in 40..60) act { data.connect(context) }
            else Banner.show("This QR code isn't a valid SDC invitation. Ask your parent to create a new one.")
        } else Banner.show("Scan cancelled. You can paste the one-time code instead.")
        route = "family"
    }
    val scan = {
        scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt("Scan your parent's SDC invitation").setBeepEnabled(false).setOrientationLocked(false))
    }
    LaunchedEffect(Unit) {
        DeviceStatusSync.enable(context)
        data.checkPermissions(context)
        try { data.refresh(context) } catch (e: Exception) { data.loaded = true; Banner.show(e.message ?: "Could not load your family link. Check your connection.") }
    }
    LaunchedEffect(Unit) {
        var tick = 0
        while (true) {
            delay(3_000); tick++
            data.checkPermissions(context)
            runCatching { data.cameraSessions = onIo { FamilyApi.cameraSessions() } }
            if (data.activeCameraSession != null && route != "camera") route = "camera"
            else if (route == "camera" && data.activeCameraSession == null) route = "home"
            if (tick % 10 == 0) runCatching { data.refresh(context) }
        }
    }
    BackHandler(enabled = route != "home") { route = "home" }
    val back = { route = "home" }
    val go: (String) -> Unit = { route = it }
    AnimatedContent(route, transitionSpec = {
        (fadeIn(tween(240)) + slideInHorizontally(tween(240)) { if (targetState == "home") -it / 12 else it / 12 }) togetherWith fadeOut(tween(150))
    }, label = "child-route") { r ->
        when (r) {
            "rules" -> ChildRulesScreen(data, back)
            "setup" -> ChildSetupScreen(data, back)
            "shared" -> ChildSharedScreen(data, back)
            "family" -> ChildFamilyScreen(data, act, back, scan)
            "device" -> ChildDeviceScreen(data, act, back)
            "daily" -> ChildDailyScreen(data, act, back)
            "time" -> ChildTimeScreen(data, act, back)
            "account" -> ChildAccountScreen(data, act, back, onLogout)
            "cameraRequest" -> data.pendingCameraSession?.let { session -> ChildCameraRequestScreen(data, session) { route = "home" } } ?: ChildHome(data, act, go, scan)
            "camera" -> data.activeCameraSession?.let { session -> CameraSessionScreen(session.optString("id"), true) { route = "home" } } ?: ChildHome(data, act, go, scan)
            else -> ChildHome(data, act, go, scan)
        }
    }
}

// ---------------------------------------------------------------- camera consent

@Composable
private fun ChildCameraRequestScreen(d: ChildData, session: JSONObject, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val id = session.optString("id")
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scope.launch {
            try {
                onIo { FamilyApi.setCameraPermission(d.deviceId, granted) }
                if (!granted) {
                    onIo { FamilyApi.endCameraSession(id) }
                    Banner.show("Camera permission was not granted. The request was ended.")
                } else {
                    Banner.show("Camera permission granted. Waiting for your parent to start the session.")
                }
            } catch (e: Exception) {
                Banner.show(e.message ?: "Could not update camera permission.")
                runCatching { onIo { FamilyApi.endCameraSession(id) } }
            }
            onDone()
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Eyebrow("YOUR CHOICE", Glass.Warn)
        Text("Camera sharing request", style = MaterialTheme.typography.headlineSmall)
        Text("Your parent requested a temporary camera session. Nothing starts unless you accept and Android grants camera permission.", color = Glass.Muted)
        GlassCard(strong = true, tint = Glass.Warn) {
            Text("Requested by your linked parent", style = MaterialTheme.typography.titleMedium)
            Text("Camera preview only · Maximum 30 minutes · No recording or photo saving", color = Glass.Muted)
            Text("You must keep SDC open while sharing. Leaving the app or tapping Stop ends the session.", color = Glass.Muted)
        }
        PrimaryButton("Accept and continue") {
            scope.launch {
                try {
                    onIo { FamilyApi.decideCameraSession(id, true) }
                    permission.launch(Manifest.permission.CAMERA)
                } catch (e: Exception) { Banner.show(e.message ?: "Could not accept the request.") }
            }
        }
        SecondaryButton("Decline request") {
            scope.launch {
                runCatching { onIo { FamilyApi.decideCameraSession(id, false) } }
                onDone()
            }
        }
        Text("You can decline without giving a reason. Your camera permission can also be revoked in Android Settings.", style = MaterialTheme.typography.bodySmall, color = Glass.Faint)
    }
}

// ---------------------------------------------------------------- home

@Composable
private fun ChildHome(d: ChildData, act: Act, go: (String) -> Unit, scan: () -> Unit) {
    val context = LocalContext.current
    var confirmHelp by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandMark(42.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(greeting(), style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
                Text("My phone", style = MaterialTheme.typography.titleLarge)
            }
            CircleIconButton(Icons.Rounded.Settings, "Account") { go("account") }
        }

        when {
            !d.loaded -> GlassCard(strong = true) {
                Text("Loading…", style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)), color = Glass.Cyan, trackColor = Color.White.copy(alpha = 0.08f))
            }
            d.activeLinks == 0 -> GlassCard(strong = true) {
                IconBadge(SdcIcons.Qr, Glass.Cyan, 52.dp)
                Text("Connect to your parent", style = MaterialTheme.typography.headlineSmall)
                Text("Ask your parent to open SDC Parent, tap Add a child and show you the QR code.", color = Glass.Muted)
                PrimaryButton("Scan parent's QR code", onClick = scan)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { LinkButton("Enter the code instead") { go("family") } }
            }
            d.deviceId.isBlank() -> GlassCard(strong = true) {
                IconBadge(SdcIcons.Phone, Glass.Indigo, 52.dp)
                Text("Finish setting up", style = MaterialTheme.typography.headlineSmall)
                Text("Register this phone so your family's rules can apply to it.", color = Glass.Muted)
                PrimaryButton(if (d.busy) "Registering…" else "Register this phone", !d.busy) { act { d.register(context) } }
            }
            else -> ChildHeroCard(d)
        }

        if (d.activeLinks > 0) {
            SectionTitle("Quick actions")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction("I'm okay", Icons.Rounded.ThumbUp, Glass.Good, Modifier.weight(1f)) {
                    act { onIo { FamilyApi.sendCheckin() }; Banner.show("Check-in sent to your parent.") }
                }
                QuickAction("Need help", Icons.Rounded.Warning, Glass.Bad, Modifier.weight(1f)) { confirmHelp = true }
                QuickAction("More time", SdcIcons.Hourglass, Glass.Warn, Modifier.weight(1f), d.ready && d.strict) { go("time") }
            }
        }

        SectionTitle("My phone")
        val p = d.policy
        TileGrid(listOfNotNull(
            d.pendingCameraSession?.let {
                Tile("Camera request", "Review and choose whether to share", SdcIcons.Eye, Glass.Warn) { go("cameraRequest") }
            },
            Tile("Parent rules", if (!d.strict) "Strict mode is off" else (p.dailyLimitMinutes?.let { Fmt.minutes(it) + " a day" } ?: "No daily limit") + " · ${p.blocked.size} blocked",
                SdcIcons.Shield, Glass.Cyan) { go("rules") },
            Tile("Setup checklist", "${d.stepsDone} of ${d.steps.size} done", Icons.Rounded.CheckCircle, if (d.stepsDone == d.steps.size) Glass.Good else Glass.Warn,
                badge = (d.steps.size - d.stepsDone).takeIf { it > 0 }?.toString()) { go("setup") },
            Tile("What's shared", "Screen time only", SdcIcons.Eye, Glass.Teal) { go("shared") },
            Tile("Family link", if (d.activeLinks > 0) "Connected to ${d.activeLinks} parent" + (if (d.activeLinks > 1) "s" else "") else "Not connected", SdcIcons.Family, Glass.Violet) { go("family") },
            Tile("This phone", if (d.deviceId.isBlank()) "Not registered" else "Registered", SdcIcons.Phone, Glass.Indigo) { go("device") },
            if (!d.strict) Tile("Daily total", if (d.consent) "Sharing allowed" else "Not shared", SdcIcons.Chart, Glass.Cyan) { go("daily") } else null,
            Tile("Account", if (d.strict) "Locked by strict mode" else "Sign out or delete", Icons.Rounded.Settings, Glass.Faint) { go("account") }
        ))
        AppFooter("SDC never reads your messages, typing, photos or calls. Camera is used only after you accept a request, grant Android permission and keep this screen open. Stop sharing at any time.")
    }
    if (confirmHelp) ConfirmDialog("Send a help alert?", "Your parent gets an alert right away asking them to contact you.", "Send alert", { confirmHelp = false }) {
        act { onIo { FamilyApi.sendCheckin("SOS: I need help. Please contact me.") }; Banner.show("Help alert sent to your parent.") }
    }
}

@Composable
private fun ChildHeroCard(d: ChildData) {
    val p = d.policy
    val limit = if (d.strict) p.dailyLimitMinutes?.plus(p.extraMinutes) else null
    val used = d.todayMinutes
    GlassCard(strong = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow(if (d.strict) "Parent rules on" else "Rules off", if (d.strict) Glass.Cyan else Glass.Muted)
                Text(Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Connected to ${d.activeLinks} parent" + (if (d.activeLinks > 1) "s" else ""), style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
            }
            Spacer(Modifier.width(8.dp))
            Pill(if (d.strict) "Supervised" else "Open", if (d.strict) Glass.Cyan else Glass.Muted)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(if (used != null && limit != null && limit > 0) used / limit.toFloat() else 0f, if (used != null && limit != null && used >= limit) Glass.Bad else Glass.Cyan) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(used?.let { shortMinutes(it) } ?: "—", style = MaterialTheme.typography.titleLarge)
                    Text(if (limit != null) "of " + shortMinutes(limit) else "used today", style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniStat("Daily limit", if (!d.strict) "None" else p.dailyLimitMinutes?.let { shortMinutes(it) + if (p.extraMinutes > 0) " + ${p.extraMinutes}m extra" else "" } ?: "None")
                MiniStat("Bedtime", if (!d.strict) "None" else p.bedtimes.firstOrNull()?.let { "${it.first}–${it.second}" } ?: "None")
                MiniStat("Setup", "${d.stepsDone} of ${d.steps.size} done", if (d.stepsDone == d.steps.size) Glass.Good else Glass.Warn)
            }
        }
    }
}

// ---------------------------------------------------------------- detail screens

@Composable
private fun ChildRulesScreen(d: ChildData, back: () -> Unit) {
    val context = LocalContext.current
    val p = d.policy
    DetailScreen("Parent rules", "Rules your parent set for this phone", back) {
        GlassCard(strong = true, tint = if (d.strict) Glass.Cyan else null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(SdcIcons.Shield, Glass.Cyan, 48.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(if (d.strict) "Strict mode is on" else "Strict mode is off", style = MaterialTheme.typography.titleLarge)
                    Text(if (d.strict) "These rules are active on this phone now." else "Your parent hasn't turned on strict mode.", style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
                }
            }
        }
        if (!d.ready) { EmptyState(SdcIcons.Family, Glass.Violet, "Not connected yet", "Connect to your parent and register this phone to see their rules."); return@DetailScreen }
        if (d.strict) {
            GlassCard {
                InfoRow("Daily limit", p.dailyLimitMinutes?.let { Fmt.minutes(it) } ?: "No limit")
                Hairline()
                InfoRow("Extra time today", if (p.extraMinutes > 0) "+" + Fmt.minutes(p.extraMinutes) else "None")
                Hairline()
                InfoRow("Bedtime", p.bedtimes.joinToString { "${it.first}–${it.second}" }.ifBlank { "Not set" })
                Hairline()
                InfoRow("Location sharing", if (p.locationEnabled) "On" else "Off")
            }
            SectionTitle("Blocked apps")
            if (p.blocked.isEmpty()) GlassCard { Text("No apps are blocked.", color = Glass.Muted) }
            else GlassCard {
                p.blocked.sorted().forEachIndexed { i, pkg ->
                    if (i > 0) Hairline()
                    ListRow(SdcIcons.Block, Glass.Bad, Guardian.label(context, pkg), "Blocked by your parent")
                }
            }
            SectionTitle("Your parent can also")
            GlassCard {
                ListRow(Icons.Rounded.Lock, Glass.Cyan, "Lock this phone", "The screen locks; calls still work")
                Hairline()
                ListRow(SdcIcons.Ring, Glass.Violet, "Make it ring", "Helps find the phone when it's lost")
            }
        }
    }
}

@Composable
private fun ChildSetupScreen(d: ChildData, back: () -> Unit) {
    val context = LocalContext.current
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { d.checkPermissions(context) }
    val actions: Map<String, () -> Unit> = mapOf(
        "Usage access" to { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
        "Display over other apps" to { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName))) },
        "Notifications" to {
            if (Build.VERSION.SDK_INT >= 33) permissions.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        },
        "Location" to { permissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
        "Location all the time" to { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))) },
        "Device admin" to { context.startActivity(Guardian.deviceAdminIntent(context)) }
    )
    val why = mapOf(
        "Usage access" to "Needed for the daily limit and activity",
        "Display over other apps" to "Needed to pause blocked apps",
        "Notifications" to "Shows that protection is on",
        "Location" to "Lets your parent find the phone",
        "Location all the time" to "Keeps location working in the background",
        "Device admin" to "Lets your parent lock the phone"
    )
    DetailScreen("Setup checklist", "Turn these on so your family's rules work", back) {
        GlassCard(strong = true) {
            Text("${d.stepsDone} of ${d.steps.size} done", style = MaterialTheme.typography.headlineSmall)
            LinearProgressIndicator({ if (d.steps.isEmpty()) 0f else d.stepsDone / d.steps.size.toFloat() }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                color = Glass.Good, trackColor = Color.White.copy(alpha = 0.08f))
        }
        GlassCard {
            d.steps.forEachIndexed { i, (name, done) ->
                if (i > 0) Hairline()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(if (done) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, if (done) Glass.Good else Glass.Warn, 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.titleSmall)
                        Text(why[name].orEmpty(), style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
                    }
                    Spacer(Modifier.width(8.dp))
                    if (done) Text("On", style = MaterialTheme.typography.labelMedium, color = Glass.Good)
                    else Text("Turn on", style = MaterialTheme.typography.labelMedium, color = Glass.Text, maxLines = 1,
                        modifier = Modifier.glass(RoundedCornerShape(50), tint = Glass.Cyan).clickable(role = Role.Button) { actions[name]?.invoke() }.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }
        GlassCard {
            StatusLine("Uninstall protection", d.owner, "On", "Needs a computer")
            Hairline()
            StatusLine("Protection service", GuardianService.running, "Running", "Starting…")
            if (d.owner && !d.strict) SecondaryButton("Release device owner control") {
                Banner.show(if (Guardian.releaseDeviceOwner(context)) "Device owner control released." else "Could not release device owner control.")
                d.checkPermissions(context)
            }
        }
    }
}

@Composable
private fun ChildSharedScreen(d: ChildData, back: () -> Unit) {
    val p = d.policy
    DetailScreen("What's shared", "The complete list, kept up to date", back) {
        GlassCard {
            val rows: List<Triple<ImageVector, String, String>> = listOf(
                Triple(SdcIcons.Battery, "Battery and storage", if (d.deviceId.isNotBlank()) "Shared" else "Not shared"),
                Triple(SdcIcons.Apps, "App usage and installed apps", if (d.strict) "Shared" else "Not shared"),
                Triple(Icons.Rounded.LocationOn, "Location", if (d.strict && p.locationEnabled) "Shared" else "Not shared"),
                Triple(SdcIcons.Chart, "Daily screen-time total", if (d.strict) "Shared" else if (d.autoShare) "Shared" else if (d.consent) "When you send it" else "Not shared"),
                Triple(Icons.Rounded.Email, "Messages, typing, photos, calls", "Never"),
                Triple(SdcIcons.Eye, "Camera, microphone, screen", "Never")
            )
            rows.forEachIndexed { i, (icon, name, status) ->
                if (i > 0) Hairline()
                val never = status == "Never" || status == "Not shared"
                ListRow(icon, if (never) Glass.Good else Glass.Cyan, name, status = status, statusColor = if (never) Glass.Good else Glass.Cyan)
            }
        }
        GlassCard(tint = Glass.Teal) {
            Text("You're always told", style = MaterialTheme.typography.titleMedium)
            Text("While SDC is on, this phone shows a notification saying so. If your parent changes a rule, it shows up here straight away.",
                style = MaterialTheme.typography.bodyMedium, color = Glass.Muted)
        }
    }
}

@Composable
private fun ChildFamilyScreen(d: ChildData, act: Act, back: () -> Unit, scan: () -> Unit) {
    val context = LocalContext.current
    var confirmEnd by remember { mutableStateOf("") }
    DetailScreen("Family link", if (d.activeLinks > 0) "Connected to ${d.activeLinks} parent" + (if (d.activeLinks > 1) "s" else "") else "Connect to your parent", back) {
        GlassCard(strong = true) {
            Text(if (d.activeLinks > 0) "Add another parent" else "Connect with a QR code", style = MaterialTheme.typography.titleMedium)
            Text("Your parent opens SDC Parent and taps Add a child to show a one-time QR code.", style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
            PrimaryButton("Scan parent's QR code", onClick = scan)
            GlassField(d.inviteCode, { d.inviteCode = it }, "Or paste the one-time code")
            SecondaryButton(if (d.busy) "Connecting…" else "Connect to parent", !d.busy && d.inviteCode.isNotBlank()) { act { d.connect(context) } }
            Text("Only accept a code from your own parent or guardian.", style = MaterialTheme.typography.bodySmall, color = Glass.Faint)
        }
        if (d.links.length() > 0) {
            SectionTitle("Your parents")
            for (i in 0 until d.links.length()) {
                val link = d.links.optJSONObject(i) ?: continue
                val id = link.optString("id")
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.Person, Glass.Violet, 42.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Parent ${i + 1}", style = MaterialTheme.typography.titleMedium)
                            Text("Linked " + Fmt.time(link.optString("accepted_at")), style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
                        }
                        Pill(Fmt.label(link.optString("status")), if (link.optString("status") == "active") Glass.Good else Glass.Muted)
                    }
                    if (link.optString("status") == "active") {
                        if (d.strict) Text("Ending this link is locked while strict mode is on. Ask your parent to turn it off first.", style = MaterialTheme.typography.bodySmall, color = Glass.Faint)
                        else SecondaryButton("End this link", color = Glass.Bad) { confirmEnd = id }
                    }
                }
            }
        }
    }
    if (confirmEnd.isNotBlank()) ConfirmDialog("End this family link?", "Your parent will be told, and their rules and sharing will stop on this phone.", "End link", { confirmEnd = "" }) {
        val id = confirmEnd
        act { onIo { FamilyApi.revokeLink(id) }; DailyScreenTimeSync.disable(context); d.autoShare = false; d.refresh(context); Banner.show("Family link ended.") }
    }
}

@Composable
private fun ChildDeviceScreen(d: ChildData, act: Act, back: () -> Unit) {
    val context = LocalContext.current
    DetailScreen("This phone", "Registration and background sync", back) {
        GlassCard(strong = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(SdcIcons.Phone, Glass.Indigo, 48.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL, style = MaterialTheme.typography.titleMedium)
                    Text("Android " + Build.VERSION.RELEASE, style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
                }
                Pill(if (d.deviceId.isBlank()) "Not registered" else "Registered", if (d.deviceId.isBlank()) Glass.Warn else Glass.Good)
            }
            if (d.deviceId.isNotBlank()) InfoRow("Device ID", d.deviceId.take(8))
        }
        if (d.deviceId.isBlank()) {
            PrimaryButton(if (d.busy) "Registering…" else "Register this phone", !d.busy && d.activeLinks > 0) { act { d.register(context) } }
            if (d.activeLinks == 0) Text("Connect to a parent first.", style = MaterialTheme.typography.bodySmall, color = Glass.Faint)
        }
        GlassCard {
            ListRow(SdcIcons.Battery, Glass.Good, "Battery and storage", "Sent in the background about every 15 minutes. Android may delay this to save battery.")
        }
    }
}

@Composable
private fun ChildDailyScreen(d: ChildData, act: Act, back: () -> Unit) {
    val context = LocalContext.current
    DetailScreen("Daily total", "Optional: share one number of minutes a day", back) {
        GlassCard(strong = true) {
            Text(if (d.consent) "Sharing is allowed" else "Not shared", style = MaterialTheme.typography.titleLarge)
            Text("Only the total minutes for the day. No app names, websites, messages or photos.", style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
            if (d.deviceId.isBlank() || d.activeLinks == 0) Text("Connect to a parent and register this phone first.", style = MaterialTheme.typography.bodySmall, color = Glass.Warn)
            else if (d.consent) SecondaryButton("Stop sharing", !d.busy, color = Glass.Bad) {
                act { onIo { FamilyApi.setScreenTimeConsent(d.deviceId, false) }; DailyScreenTimeSync.disable(context); d.autoShare = false; d.consent = false; Banner.show("Daily total sharing stopped.") }
            } else PrimaryButton("Allow sharing", !d.busy) {
                act { onIo { FamilyApi.setScreenTimeConsent(d.deviceId, true) }; d.consent = true; Banner.show("Sharing allowed. You can turn on automatic updates below.") }
            }
        }
        if (d.consent) GlassCard {
            StatusLine("Usage access", d.usage)
            if (!d.usage) SecondaryButton("Turn on usage access") { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            Hairline()
            SwitchRow("Share automatically", "Updates about every 15 minutes.", d.autoShare, d.autoShare || d.usage) { on ->
                d.autoShare = on
                if (on) { DailyScreenTimeSync.enable(context); Banner.show("Automatic sharing is on.") } else { DailyScreenTimeSync.disable(context); Banner.show("Automatic sharing is off.") }
            }
            SecondaryButton("Send today's total now", d.usage && !d.busy) {
                act {
                    val minutes = onIo { UsageAccess.todayMinutes(context) }
                    onIo { FamilyApi.submitScreenTime(d.deviceId, SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()), minutes) }
                    Banner.show("Sent today's total: " + Fmt.minutes(minutes) + ".")
                }
            }
        }
    }
}

@Composable
private fun ChildTimeScreen(d: ChildData, act: Act, back: () -> Unit) {
    var minutes by remember { mutableIntStateOf(30) }
    var sending by remember { mutableStateOf(false) }
    DetailScreen("More time", "Ask your parent for extra screen time today", back) {
        GlassCard(strong = true) {
            IconBadge(SdcIcons.Hourglass, Glass.Warn, 52.dp)
            Text("How much more time?", style = MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(15, 30, 60).forEach { m -> ChoiceChip("+$m min", minutes == m, Modifier.weight(1f)) { minutes = m } }
            }
            Text("Your parent gets a notification and can approve or decline.", style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
        }
        PrimaryButton(if (sending) "Sending…" else "Send request", !sending && d.deviceId.isNotBlank()) {
            sending = true
            act {
                try { onIo { FamilyApi.requestExtraTime(d.deviceId, Guardian.today(), minutes, "Asked from the SDC Child Guardian app") }; Banner.show("Request sent. You'll get a notification when your parent answers."); back() }
                finally { sending = false }
            }
        }
    }
}

@Composable
private fun ChildAccountScreen(d: ChildData, act: Act, back: () -> Unit, onLogout: () -> Unit) {
    var showDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    DetailScreen("Account", "Your SDC account on this phone", back) {
        AccountCard("Child account")
        if (d.strict) GlassCard(tint = Glass.Warn) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Lock, Glass.Warn, 40.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Locked by strict mode", style = MaterialTheme.typography.titleMedium)
                    Text("Ask your parent to turn off strict mode before signing out or deleting this account.", style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
                }
            }
        }
        SecondaryButton("Sign out", !d.strict) { onLogout() }
        SecondaryButton("Delete account and data", !d.strict, color = Glass.Bad) { showDelete = true }
        AppFooter("SDC Child Guardian · version " + BuildConfig.VERSION_NAME)
    }
    if (showDelete) DeleteAccountDialog(deleting, { if (!deleting) showDelete = false }) {
        deleting = true
        act { try { onIo { FamilyApi.deleteAccount() }; onLogout() } finally { deleting = false; showDelete = false } }
    }
}
