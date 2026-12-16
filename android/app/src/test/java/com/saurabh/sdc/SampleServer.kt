package com.saurabh.sdc

import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest

/** Local server with realistic sample data so every screen renders filled in. */
object SampleServer {
    private const val LINK = "3f6c2a10-8b1d-4e2f-9a77-1c2d3e4f5a6b"
    const val DEVICE = "9b2e4d61-7c3a-4f58-b0e1-2a3b4c5d6e7f"
    val strictPolicy = """{"strict_mode":true,"daily_limit_minutes":120,"extra_minutes":30,
        "blocked_packages":["com.instagram.android","com.zhiliaoapp.musically"],
        "bedtimes":[{"start":"21:30","end":"07:00"}],"location_enabled":true}"""

    private val routes: Map<String, String> = mapOf(
        "/family/links" to """{"parent_links":[{"id":"$LINK","child_user_id":"c0ffee12-3456-7890-abcd-ef0123456789","status":"active","accepted_at":"2026-12-10T09:30:00.000Z"}],
            "child_links":[{"id":"$LINK","parent_user_id":"abcd1234-5678-90ab-cdef-1234567890ab","status":"active","accepted_at":"2026-12-10T09:30:00.000Z"}]}""",
        "/me/notifications" to """[{"id":"n1","title":"Extra time requested","body":"Your child asked for 30 more minutes today.","created_at":"2026-12-16T10:05:00.000Z","read_at":null},
            {"id":"n2","title":"Family link active","body":"Your child accepted the invitation.","created_at":"2026-12-10T09:30:00.000Z","read_at":"2026-12-10T10:00:00.000Z"}]""",
        "/family/links/$LINK/devices" to """{"devices":[{"id":"$DEVICE","name":"Samsung Galaxy A15","manufacturer":"samsung","model":"SM-A155F","os_version":"14","battery_pct":76,"storage_free_mb":23110,"last_seen_at":"2026-12-16T10:20:00.000Z","approved":true}],
            "permissions":[{"permission":"usage_access","status":"granted","updated_at":"2026-12-12T08:00:00.000Z"},{"permission":"location","status":"granted","updated_at":"2026-12-12T08:00:00.000Z"}],
            "screen_time_consents":[{"device_id":"$DEVICE","status":"granted","updated_at":"2026-12-12T08:00:00.000Z"}]}""",
        "/family/links/$LINK/screen-time" to """[{"report_date":"2026-12-16","total_minutes":94},{"report_date":"2026-12-15","total_minutes":131}]""",
        "/family/links/$LINK/check-ins" to """[{"message":"I am okay","created_at":"2026-12-16T08:12:00.000Z"}]""",
        "/guardian/links/$LINK/overview" to """{"policy":{"strict_mode":true,"daily_limit_minutes":120,"bedtime_start":"21:30","bedtime_end":"07:00","location_enabled":true,"blocked_packages":["com.instagram.android"]},
            "usage":[{"report_date":"2026-12-16","total_minutes":94,"apps":[{"package":"com.google.android.youtube","label":"YouTube","minutes":41},{"package":"com.whatsapp","label":"WhatsApp","minutes":22},{"package":"com.android.chrome","label":"Chrome","minutes":18},{"package":"com.supercell.clashroyale","label":"Clash Royale","minutes":13}]},
                     {"report_date":"2026-12-15","total_minutes":131,"apps":[]},{"report_date":"2026-12-14","total_minutes":76,"apps":[]}],
            "devices":[{"device_id":"$DEVICE","installed_apps":[{"package":"com.google.android.youtube","label":"YouTube"},{"package":"com.instagram.android","label":"Instagram"},{"package":"com.whatsapp","label":"WhatsApp"},{"package":"com.supercell.clashroyale","label":"Clash Royale"}],
                "location":{"latitude":18.5204,"longitude":73.8567,"accuracy":20},"location_at":"2026-12-16T10:18:00.000Z",
                "protection":{"service_running":true,"usage_access":true,"overlay":true,"device_admin":true,"device_owner":false,"location":true,"notifications":true},"updated_at":"2026-12-16T10:18:00.000Z"}],
            "tamper_events":[{"id":"t1","event":"usage_access_turned_off","created_at":"2026-12-15T19:42:00.000Z"}],
            "time_requests":[{"id":"r1","minutes":30,"for_date":"2026-12-16","status":"pending","created_at":"2026-12-16T10:05:00.000Z"}],
            "commands":[{"id":"c1","type":"lock","status":"done","result":"Locked","created_at":"2026-12-16T09:00:00.000Z"}]}""",
        "/guardian/my-policy" to """{"policy":$strictPolicy,"commands":[],"time_requests":[],"linked_parents":1}""",
        "/family/invites" to """{"token":"sdc_inv_7Hq2LmX9pR4tV8wK3nB6cY1zA5dF0gJ2sE4uQ","expires_at":"2026-12-16T10:40:00.000Z"}""",
        "/family/screen-time-consent" to """{"status":"granted"}"""
    )

    /** When true, the account has no family links yet (first-run state). */
    @Volatile var unlinked = false

    fun start(): MockWebServer = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty().substringBefore('?')
                val body = if (unlinked && path == "/family/links") """{"parent_links":[],"child_links":[]}""" else routes[path] ?: "{}"
                return MockResponse().setHeader("Content-Type", "application/json").setBody(body)
            }
        }
        start()
        Env.apiUrl = url("/").toString().trimEnd('/')
    }
}
