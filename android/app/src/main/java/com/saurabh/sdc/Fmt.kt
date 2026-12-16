package com.saurabh.sdc

import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Turns raw server values (ISO timestamps, snake_case keys) into short, friendly text. */
object Fmt {
    private val clock = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val weekday = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

    private fun blank(v: String?) = v.isNullOrBlank() || v == "null"

    /** "Today, 3:50 PM", "Yesterday, 9:30 AM" or "10 Dec, 9:30 AM". */
    fun time(iso: String?): String {
        if (blank(iso)) return "Not yet"
        return runCatching {
            val t = OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault())
            val today = LocalDate.now(ZoneId.systemDefault())
            val d = when (t.toLocalDate()) { today -> "Today"; today.minusDays(1) -> "Yesterday"; else -> t.format(dayMonth) }
            "$d, " + t.format(clock).lowercase(Locale.ENGLISH)
        }.getOrDefault(iso!!)
    }

    /** "Today", "Yesterday" or "Mon, 14 Dec" for a yyyy-MM-dd date. */
    fun day(date: String?): String {
        if (blank(date)) return ""
        return runCatching {
            val d = LocalDate.parse(date!!.take(10)); val today = LocalDate.now(ZoneId.systemDefault())
            when (d) { today -> "Today"; today.minusDays(1) -> "Yesterday"; else -> d.format(weekday) }
        }.getOrDefault(date!!)
    }

    /** "41 min" or "1 h 34 min". */
    fun minutes(m: Int): String = if (m < 60) "$m min" else "${m / 60} h" + if (m % 60 > 0) " ${m % 60} min" else ""

    /** "usage_access" -> "Usage access". */
    fun label(key: String?): String = if (blank(key)) "" else key!!.replace('_', ' ').replaceFirstChar { it.uppercase() }

    /** Short, plain-language description of a tamper alert from the child phone. */
    fun tamper(event: String?): String = when (event) {
        "usage_access_turned_off" -> "Usage access was turned off"
        "display_over_apps_turned_off" -> "App blocking permission was turned off"
        "device_admin_turned_off" -> "Device admin was turned off"
        "notifications_turned_off" -> "Notifications were turned off"
        "location_turned_off" -> "Location was turned off"
        else -> label(event)
    }

    fun command(type: String?): String = when (type) { "lock" -> "Lock now"; "ring" -> "Ring"; "sync_now" -> "Refresh"; else -> label(type) }

    /** Decides whether a status message should be shown as an error. */
    fun isError(message: String): Boolean = listOf("fail", "invalid", "expired", "error", "could not", "unable", "not allowed", "denied")
        .any { message.contains(it, ignoreCase = true) }
}
