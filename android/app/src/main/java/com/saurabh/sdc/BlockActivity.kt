package com.saurabh.sdc

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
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
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) { override fun handleOnBackPressed() = goHome() })
        val reason = intent.getStringExtra(EXTRA_REASON) ?: "blocked"
        val label = intent.getStringExtra(EXTRA_LABEL) ?: "This app"
        setContent { PremiumTheme { Surface(Modifier.fillMaxSize()) { BlockScreen(reason, label, ::goHome) } } }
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
    val (title, body) = when (reason) {
        "bedtime" -> "It's bedtime" to "Your parent set a bedtime. Apps are paused until it ends. Calls and emergency services still work."
        "limit" -> "Daily limit reached" to "You've used today's screen time set by your parent. Calls and emergency services still work."
        else -> "$label is blocked" to "Your parent has blocked this app. You can ask your parent if you think it should be allowed."
    }
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        PremiumBrandMark()
        Spacer(Modifier.height(24.dp))
        PremiumEyebrow("SDC CHILD GUARDIAN")
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, color = Premium.Text, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge, color = Premium.Muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        if (reason != "blocked") {
            Text("Ask for more time", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60).forEach { minutes ->
                    OutlinedButton(enabled = !busy, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp), onClick = {
                        val deviceId = Store.deviceId ?: return@OutlinedButton
                        busy = true
                        scope.launch {
                            message = try {
                                withContext(Dispatchers.IO) { FamilyApi.requestExtraTime(deviceId, Guardian.today(), minutes, "Asked from the $title screen") }
                                "Request sent. You'll get a notification when your parent answers."
                            } catch (e: Exception) { e.message ?: "Could not send the request" }
                            busy = false
                        }
                    }) { Text("+$minutes min", maxLines = 1) }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        PremiumPrimaryButton("Go to home screen", true, onHome)
        if (message.isNotBlank()) { Spacer(Modifier.height(12.dp)); Text(message, color = if (Fmt.isError(message)) Premium.Bad else Premium.Good, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
    }
}
