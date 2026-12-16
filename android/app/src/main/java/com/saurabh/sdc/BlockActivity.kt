package com.saurabh.sdc

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Full-screen notice shown on top of an app the parent's rules don't allow right now. */
class BlockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) { override fun handleOnBackPressed() = goHome() })
        val reason = intent.getStringExtra(EXTRA_REASON) ?: "blocked"
        val label = intent.getStringExtra(EXTRA_LABEL) ?: "This app"
        setContent { PremiumTheme { BlockScreen(reason, label, ::goHome) } }
    }
    override fun onResume() { super.onResume(); visible = true }
    override fun onPause() { super.onPause(); visible = false }
    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
    companion object {
        const val EXTRA_REASON = "reason"; const val EXTRA_PACKAGE = "package"; const val EXTRA_LABEL = "label"
        @Volatile var visible = false
    }
}

@Composable
internal fun BlockScreen(reason: String, label: String, onHome: () -> Unit) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var minutes by remember { mutableIntStateOf(30) }
    val (title, body) = when (reason) {
        "bedtime" -> "It's bedtime" to "Your parent set quiet hours. Apps are paused until bedtime ends."
        "limit" -> "Daily limit reached" to "You've used today's screen time set by your parent."
        else -> "$label is blocked" to "Your parent has blocked this app. You can talk to them if you think it should be allowed."
    }
    val icon = when (reason) { "bedtime" -> SdcIcons.Moon; "limit" -> SdcIcons.Hourglass; else -> SdcIcons.Block }
    val tint = when (reason) { "bedtime" -> Glass.Violet; "limit" -> Glass.Warn; else -> Glass.Bad }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(Modifier.size(190.dp).clip(CircleShape).background(Brush.radialGradient(listOf(tint.copy(alpha = 0.32f), Color.Transparent))))
            Box(Modifier.size(120.dp).glass(RoundedCornerShape(38.dp), strong = true), contentAlignment = Alignment.Center) { IconBadge(icon, tint, 70.dp) }
        }
        Eyebrow("SDC Child Guardian", tint)
        Text(title, style = MaterialTheme.typography.headlineMedium, color = Glass.Text, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyLarge, color = Glass.Muted, textAlign = TextAlign.Center)
        if (reason != "blocked") GlassCard {
            Text("Ask for more time", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(15, 30, 60).forEach { m -> ChoiceChip("+$m min", minutes == m, Modifier.weight(1f)) { minutes = m } }
            }
            SecondaryButton(if (busy) "Sending…" else "Send request to parent", !busy) {
                val deviceId = Store.deviceId ?: return@SecondaryButton
                busy = true
                scope.launch {
                    message = try {
                        withContext(Dispatchers.IO) { FamilyApi.requestExtraTime(deviceId, Guardian.today(), minutes, "Asked from the $title screen") }
                        "Request sent. You'll get a notification when your parent answers."
                    } catch (e: Exception) { e.message ?: "Could not send the request" }
                    busy = false
                }
            }
            if (message.isNotBlank()) Text(message, color = if (Fmt.isError(message)) Glass.Bad else Glass.Good, style = MaterialTheme.typography.bodySmall)
        }
        PrimaryButton("Go to home screen", onClick = onHome)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Call, null, tint = Glass.Faint, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text("Calls and emergency services always work.", style = MaterialTheme.typography.bodySmall, color = Glass.Faint)
        }
    }
}
