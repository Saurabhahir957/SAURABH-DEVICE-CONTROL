package com.saurabh.sdc

import android.Manifest
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Process
import android.os.UserManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Parent rules as enforced on the child phone. Mirrors server/src/lib/guardian.js mergePolicies(). */
data class GuardianPolicy(
    val strict: Boolean,
    val dailyLimitMinutes: Int?,
    val extraMinutes: Int,
    val blocked: Set<String>,
    val bedtimes: List<Pair<String, String>>,
    val locationEnabled: Boolean
) {
    companion object {
        val NONE = GuardianPolicy(false, null, 0, emptySet(), emptyList(), false)
        fun from(json: JSONObject?): GuardianPolicy {
            if (json == null) return NONE
            val blocked = json.optJSONArray("blocked_packages") ?: JSONArray()
            val beds = json.optJSONArray("bedtimes") ?: JSONArray()
            return GuardianPolicy(
                strict = json.optBoolean("strict_mode", false),
                dailyLimitMinutes = if (json.isNull("daily_limit_minutes") || !json.has("daily_limit_minutes")) null else json.optInt("daily_limit_minutes"),
                extraMinutes = json.optInt("extra_minutes", 0),
                blocked = (0 until blocked.length()).map { blocked.optString(it) }.filter { it.isNotBlank() }.toSet(),
                bedtimes = (0 until beds.length()).mapNotNull { beds.optJSONObject(it) }.map { it.optString("start") to it.optString("end") },
                locationEnabled = json.optBoolean("location_enabled", false)
            )
        }
    }
}

data class AppUsage(val pkg: String, val label: String, val minutes: Int)

object Guardian {
    /** Apps that are never blocked so calls, emergency help and this app always work. */
    private val ALWAYS_ALLOWED = setOf(
        "com.android.phone", "com.android.dialer", "com.google.android.dialer", "com.android.emergency",
        "com.android.settings", "com.android.systemui", "com.android.server.telecom", "com.samsung.android.dialer"
    )

    fun admin(c: Context) = ComponentName(c, GuardianAdminReceiver::class.java)
    private fun dpm(c: Context) = c.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    fun cachedPolicy(): GuardianPolicy = runCatching { GuardianPolicy.from(JSONObject(Store.guardianPolicy ?: "{}")) }.getOrDefault(GuardianPolicy.NONE)
    fun isStrict(): Boolean = cachedPolicy().strict

    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    fun nowHHMM(): String = SimpleDateFormat("HH:mm", Locale.US).format(Date())

    // ---------- Protection status ----------
    fun isDeviceOwner(c: Context) = dpm(c).isDeviceOwnerApp(c.packageName)
    fun isAdminActive(c: Context) = dpm(c).isAdminActive(admin(c))
    fun hasUsageAccess(c: Context): Boolean {
        val ops = c.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED
    }
    fun hasOverlay(c: Context) = Settings.canDrawOverlays(c)
    fun hasLocation(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun hasBackgroundLocation(c: Context) = Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun hasNotifications(c: Context) = NotificationManagerCompat.from(c).areNotificationsEnabled()

    fun protection(c: Context, serviceRunning: Boolean): JSONObject = JSONObject()
        .put("device_owner", isDeviceOwner(c)).put("device_admin", isAdminActive(c))
        .put("usage_access", hasUsageAccess(c)).put("overlay", hasOverlay(c))
        .put("notifications", hasNotifications(c)).put("location", hasLocation(c))
        .put("service_running", serviceRunning)

    // ---------- Usage ----------
    private fun startOfDay(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun homePackage(c: Context): String? = runCatching {
        c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    }.getOrNull()

    fun label(c: Context, pkg: String): String = runCatching {
        c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    /** Per-app foreground minutes since local midnight, computed from usage events. */
    fun todayUsage(c: Context): List<AppUsage> {
        if (!hasUsageAccess(c)) return emptyList()
        val usm = c.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(startOfDay(), now) ?: return emptyList()
        val openSince = HashMap<String, Long>(); val total = HashMap<String, Long>()
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> openSince[e.packageName] = e.timeStamp
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> openSince.remove(e.packageName)?.let { start ->
                    total[e.packageName] = (total[e.packageName] ?: 0L) + (e.timeStamp - start)
                }
            }
        }
        openSince.forEach { (pkg, start) -> total[pkg] = (total[pkg] ?: 0L) + (now - start) }
        val skip = setOfNotNull(c.packageName, homePackage(c), "com.android.systemui")
        return total.filterKeys { it !in skip }.map { (pkg, ms) -> AppUsage(pkg, label(c, pkg), (ms / 60_000L).toInt().coerceIn(0, 1440)) }
            .filter { it.minutes > 0 }.sortedByDescending { it.minutes }
    }

    /** Package currently in front, from the last activity-resumed event. */
    fun foregroundPackage(c: Context): String? {
        if (!hasUsageAccess(c)) return null
        val usm = c.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 60 * 60_000L, now) ?: return null
        var last: String? = null; val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) last = e.packageName
        }
        return last
    }

    fun installedApps(c: Context): JSONArray {
        val pm = c.packageManager
        val list = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }.distinct().filter { it != c.packageName }.sorted()
        val out = JSONArray()
        list.take(500).forEach { pkg -> out.put(JSONObject().put("package", pkg).put("label", label(c, pkg).take(80))) }
        return out
    }

    // ---------- Location ----------
    @Suppress("MissingPermission")
    fun lastLocation(c: Context): Location? {
        if (!hasLocation(c)) return null
        val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return runCatching {
            lm.getProviders(true).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        }.getOrNull()
    }

    // ---------- Rules ----------
    private fun inWindow(start: String, end: String, now: String): Boolean {
        val re = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")
        if (!re.matches(start) || !re.matches(end) || !re.matches(now) || start == end) return false
        return if (start < end) now >= start && now < end else now >= start || now < end
    }
    fun inBedtime(p: GuardianPolicy, now: String = nowHHMM()) = p.bedtimes.any { (s, e) -> inWindow(s, e, now) }
    fun limitReached(p: GuardianPolicy, usedMinutes: Int) = p.dailyLimitMinutes != null && usedMinutes >= p.dailyLimitMinutes

    /** Returns why [pkg] must be blocked now, or null if it may be used. */
    fun blockReason(c: Context, p: GuardianPolicy, pkg: String, usedMinutes: Int): String? {
        if (!p.strict) return null
        if (pkg == c.packageName || pkg in ALWAYS_ALLOWED || pkg == homePackage(c)) return null
        if (pkg in p.blocked) return "blocked"
        if (inBedtime(p)) return "bedtime"
        if (limitReached(p, usedMinutes)) return "limit"
        return null
    }

    // ---------- Device owner hardening ----------
    private val RESTRICTIONS = listOf(
        UserManager.DISALLOW_FACTORY_RESET, UserManager.DISALLOW_SAFE_BOOT, UserManager.DISALLOW_ADD_USER,
        UserManager.DISALLOW_CONFIG_DATE_TIME, UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES, UserManager.DISALLOW_APPS_CONTROL
    )

    /**
     * When SDC is the device owner (set up on a freshly reset phone), strict mode also blocks
     * uninstalling SDC, factory reset, safe mode, new users, clock changes, sideloading and
     * force-stopping apps, and suspends blocked apps at the system level. Turning strict mode
     * off removes every restriction.
     */
    fun applyDeviceOwner(c: Context, p: GuardianPolicy) {
        if (!isDeviceOwner(c)) return
        val d = dpm(c); val a = admin(c)
        runCatching { d.setUninstallBlocked(a, c.packageName, p.strict) }
        RESTRICTIONS.forEach { r -> runCatching { if (p.strict) d.addUserRestriction(a, r) else d.clearUserRestriction(a, r) } }
        runCatching {
            val installed = installedApps(c).let { arr -> (0 until arr.length()).map { arr.getJSONObject(it).getString("package") } }
            val toSuspend = if (p.strict) p.blocked.filter { it in installed && it !in ALWAYS_ALLOWED }.toTypedArray() else emptyArray()
            val toRelease = installed.filter { it !in toSuspend }.toTypedArray()
            if (toRelease.isNotEmpty()) d.setPackagesSuspended(a, toRelease, false)
            if (toSuspend.isNotEmpty()) d.setPackagesSuspended(a, toSuspend, true)
        }
    }

    /** Lets the child release device-owner control once no parent has strict mode on. */
    fun releaseDeviceOwner(c: Context): Boolean {
        if (isStrict() || !isDeviceOwner(c)) return false
        applyDeviceOwner(c, GuardianPolicy.NONE)
        @Suppress("DEPRECATION")
        runCatching { dpm(c).clearDeviceOwnerApp(c.packageName) }
        return !isDeviceOwner(c)
    }

    fun lockNow(c: Context): Boolean = if (isAdminActive(c)) runCatching { dpm(c).lockNow(); true }.getOrDefault(false) else false

    fun deviceAdminIntent(c: Context): Intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin(c))
        .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Lets your parent lock this phone remotely and warns your parent if SDC protection is turned off.")
}
