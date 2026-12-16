package com.saurabh.sdc
import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
/** Tokens and device id live in Android Keystore-backed encrypted preferences. */
object Store {
    private lateinit var p: SharedPreferences
    fun init(c: Context) {
        val k = MasterKey.Builder(c).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        p = EncryptedSharedPreferences.create(c, "sdc_secure", k, EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV, EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    }
    /** Used by screenshot tests, where the Android Keystore is not available. */
    internal fun initWith(prefs: SharedPreferences) { p = prefs }
    private fun s(k: String) = p.getString(k, null)
    private fun put(k: String, v: String?) = p.edit().apply { if (v == null) remove(k) else putString(k, v) }.apply()
    var ownerToken: String? get() = s("owner_token"); set(v) = put("owner_token", v)
    var access: String? get() = s("at"); set(v) = put("at", v)
    var refresh: String? get() = s("rt"); set(v) = put("rt", v)
    var deviceId: String? get() = s("dev"); set(v) = put("dev", v)
    var jobId: String? get() = s("job"); set(v) = put("job", v)
    var reported: String? get() = s("rep"); set(v) = put("rep", v)
    var dailyScreenTimeSync: Boolean get() = p.getBoolean("daily_screen_time_sync", false); set(v) { p.edit().putBoolean("daily_screen_time_sync", v).apply() }
    var uploaded: Set<String> get() = p.getStringSet("up", emptySet())!!; set(v) = p.edit().putStringSet("up", v).apply()
    var guardianPolicy: String? get() = s("guardian_policy"); set(v) = put("guardian_policy", v)
    var guardianProtection: String? get() = s("guardian_protection"); set(v) = put("guardian_protection", v)
    var guardianInstalledAt: Long get() = p.getLong("guardian_installed_at", 0L); set(v) { p.edit().putLong("guardian_installed_at", v).apply() }
    var email: String? get() = s("email"); set(v) = put("email", v)
    var welcomed: Boolean get() = p.getBoolean("welcomed", false); set(v) { p.edit().putBoolean("welcomed", v).apply() }
    fun clearAll() { p.edit().clear().apply() }
}
