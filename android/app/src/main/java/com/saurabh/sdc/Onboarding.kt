package com.saurabh.sdc

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

internal suspend fun <T> onIo(block: () -> T): T = withContext(Dispatchers.IO) { block() }

/** Runs a server action and shows any error in the bottom banner. */
internal typealias Act = (suspend () -> Unit) -> Unit

@Composable
internal fun rememberAct(): Act {
    val scope = rememberCoroutineScope()
    return remember<Act>(scope) {
        { block ->
            scope.launch {
                try { block() } catch (e: Exception) { Banner.show(e.message ?: "Something went wrong. Please try again.") }
            }
        }
    }
}

internal fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}

// ---------------------------------------------------------------- intro

data class IntroPage(val icon: ImageVector, val tint: Color, val title: String, val body: String)

/** First-launch introduction: three short pages, then sign-in. */
@Composable
internal fun IntroScreen(product: String, pages: List<IntroPage>, onDone: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { BrandHeader(product) }
            LinkButton("Skip", Glass.Muted, onDone)
        }
        Spacer(Modifier.height(44.dp))
        AnimatedContent(page, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }, label = "intro-page") { i ->
            val p = pages[i]
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    Box(Modifier.size(230.dp).clip(CircleShape).background(Brush.radialGradient(listOf(p.tint.copy(alpha = 0.30f), Color.Transparent))))
                    Box(Modifier.size(140.dp).glass(RoundedCornerShape(44.dp), strong = true), contentAlignment = Alignment.Center) {
                        IconBadge(p.icon, p.tint, 78.dp)
                    }
                }
                Spacer(Modifier.height(32.dp))
                Text(p.title, style = MaterialTheme.typography.headlineMedium, color = Glass.Text, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Text(p.body, style = MaterialTheme.typography.bodyLarge, color = Glass.Muted, textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.height(36.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            pages.indices.forEach { i ->
                Box(Modifier.padding(horizontal = 4.dp).height(8.dp).width(if (i == page) 26.dp else 8.dp).clip(RoundedCornerShape(50))
                    .background(if (i == page) Glass.Cyan else Color.White.copy(alpha = 0.2f)))
            }
        }
        Spacer(Modifier.height(30.dp))
        val last = page == pages.lastIndex
        PrimaryButton(if (last) "Get started" else "Next") { if (last) onDone() else page++ }
    }
}

// ---------------------------------------------------------------- sign in

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.05f)).border(1.dp, Glass.Edge, shape).padding(4.dp)) {
        options.forEachIndexed { i, option ->
            Box(
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(11.dp))
                    .background(if (i == selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(i) },
                contentAlignment = Alignment.Center
            ) { Text(option, style = MaterialTheme.typography.labelLarge, color = if (i == selected) Glass.Text else Glass.Muted, maxLines = 1) }
        }
    }
}

@Composable
internal fun AuthScreen(product: String, audience: String, onAuthenticated: () -> Unit) {
    var email by remember { mutableStateOf(Store.email.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var registering by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        BrandHeader(product)
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Eyebrow(if (registering) "New account" else "Secure sign-in")
            Text(if (registering) "Create your account" else "Welcome back", style = MaterialTheme.typography.headlineLarge, color = Glass.Text)
            Text(
                if (registering) "Create the $audience account you'll use in $product." else "Sign in with your $audience account to continue.",
                style = MaterialTheme.typography.bodyLarge, color = Glass.Muted
            )
        }
        GlassCard(strong = true) {
            Segmented(listOf("Sign in", "Create account"), if (registering) 1 else 0) { registering = it == 1; message = "" }
            GlassField(email, { email = it.trim() }, "Email address", placeholder = "name@example.com")
            GlassField(password, { password = it }, "Password", password = true,
                supporting = if (registering) "At least 10 characters with uppercase, lowercase and a number." else "")
            if (message.isNotBlank()) Text(message, color = if (isError) Glass.Bad else Glass.Good, style = MaterialTheme.typography.bodySmall)
            PrimaryButton(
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
                            Store.email = email.trim()
                            onAuthenticated()
                        }
                    } catch (e: Exception) { isError = true; message = e.message ?: "Sign-in failed. Check your email and password." }
                    finally { busy = false }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(SdcIcons.Shield, null, tint = Glass.Faint, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text("Encrypted connection · Nothing is hidden from your family", style = MaterialTheme.typography.bodySmall, color = Glass.Faint)
        }
    }
}

// ---------------------------------------------------------------- shared pieces

@Composable
internal fun MiniStat(label: String, value: String, color: Color = Glass.Text) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
        Text(value, style = MaterialTheme.typography.titleSmall, color = color, maxLines = 1)
    }
}

@Composable
internal fun ChoiceChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(42.dp).glass(RoundedCornerShape(14.dp), tint = if (selected) Glass.Cyan else null)
            .clickable(role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, style = MaterialTheme.typography.labelMedium, color = if (selected) Glass.Text else Glass.Muted, maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp)) }
}

/** A row in a list card: icon, title, detail and an optional trailing status. */
@Composable
internal fun ListRow(icon: ImageVector, tint: Color, title: String, detail: String = "", status: String = "", statusColor: Color = Glass.Muted) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, tint, 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Glass.Text)
            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
        }
        if (status.isNotBlank()) { Spacer(Modifier.width(8.dp)); Text(status, style = MaterialTheme.typography.labelMedium, color = statusColor) }
    }
}

@Composable
internal fun EmptyState(icon: ImageVector, tint: Color, title: String, body: String) {
    GlassCard {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(icon, tint, 56.dp)
            Text(title, style = MaterialTheme.typography.titleMedium, color = Glass.Text, textAlign = TextAlign.Center)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Glass.Muted, textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun DeleteAccountDialog(busy: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    var confirmation by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Glass.Dialog, titleContentColor = Glass.Text, textContentColor = Glass.Muted,
        title = { Text("Delete your account?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("This permanently deletes the account and its SDC data. It can't be undone.")
                GlassField(confirmation, { confirmation = it }, "Type DELETE to confirm")
            }
        },
        confirmButton = { TextButton(enabled = confirmation == "DELETE" && !busy, onClick = onConfirm) { Text(if (busy) "Deleting…" else "Delete permanently", color = Glass.Bad) } },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel", color = Glass.Text) } }
    )
}

@Composable
internal fun AppFooter(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = Glass.Faint, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
}
