package com.saurabh.sdc

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Premium {
    val Ink = Color(0xFF101827)
    val Deep = Color(0xFF172B46)
    val Glass = Color(0xFFFFFFFF)
    val Edge = Color(0xFFDCE4ED)
    val Blue = Color(0xFF159FD5)
    val Violet = Color(0xFF2679B8)
    val Text = Color(0xFF111827)
    val Muted = Color(0xFF526174)
    val Good = Color(0xFF138A62)
    val Bad = Color(0xFFB42332)
    val Warn = Color(0xFF9A5B00)
}

/** Small spaced capitals used above section titles. */
val EyebrowStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)

private val PremiumTypography = Typography(
    headlineLarge = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.0).sp, lineHeight = 39.sp),
    headlineMedium = TextStyle(fontSize = 29.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp, lineHeight = 35.sp),
    headlineSmall = TextStyle(fontSize = 25.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, lineHeight = 31.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp)
)

@Composable
fun PremiumTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Premium.Deep,
            onPrimary = Color.White,
            secondary = Premium.Blue,
            onSecondary = Color.White,
            background = Color.White,
            onBackground = Premium.Text,
            surface = Color.White,
            onSurface = Premium.Text,
            surfaceVariant = Color(0xFFF1F5F9),
            onSurfaceVariant = Premium.Muted,
            outline = Premium.Edge,
            error = Premium.Bad
        ),
        typography = PremiumTypography,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(24.dp)
        )
    ) {
        Box(Modifier.fillMaxSize().background(Color.White)) { content() }
    }
}

@Composable
fun PremiumCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, Premium.Edge, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
fun PremiumEyebrow(text: String) {
    Text(text.uppercase(), style = EyebrowStyle, color = Premium.Blue)
}

@Composable
fun PremiumBrandMark() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).background(Premium.Blue, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text("S", fontSize = 25.sp, fontWeight = FontWeight.Black, color = Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("SAURABH", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, color = Premium.Text)
            Text("DEVICE CONTROL", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.7.sp, color = Premium.Muted)
        }
    }
}

@Composable
fun PremiumPrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Premium.Deep,
            contentColor = Color.White,
            disabledContainerColor = Color(0xFFB9C4D0),
            disabledContentColor = Color(0xFF526174)
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 1.dp, pressedElevation = 0.dp)
    ) {
        Text(text, fontWeight = FontWeight.Bold, letterSpacing = 0.15.sp, maxLines = 1)
    }
}

@Composable
fun PremiumSectionHeader(eyebrow: String, title: String, subtitle: String = "", modifier: Modifier = Modifier.fillMaxWidth()) {
    Column(
        modifier.padding(top = 7.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(eyebrow.uppercase(), color = Premium.Blue, style = MaterialTheme.typography.labelMedium)
        Text(title, color = Premium.Text, style = MaterialTheme.typography.titleLarge)
        if (subtitle.isNotBlank()) {
            Text(subtitle, color = Premium.Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun PremiumDashboardHeader(
    role: String,
    headline: String,
    subtitle: String,
    firstLabel: String,
    firstValue: String,
    secondLabel: String,
    secondValue: String
) {
    AnimatedVisibility(
        visible = true,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it / 7 })
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Premium.Deep),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().background(
                    Brush.linearGradient(listOf(Color(0xFF101827), Color(0xFF172B46), Color(0xFF203B5B)))
                ).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).background(Premium.Blue, CircleShape), contentAlignment = Alignment.Center) {
                            Text("S", fontSize = 23.sp, fontWeight = FontWeight.Black, color = Color.White)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("SAURABH", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.8.sp, color = Color.White)
                            Text("DEVICE CONTROL", fontSize = 9.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, color = Color(0xFFD4DFEA))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.12f)) {
                        Text("  SECURE SPACE  ", Modifier.padding(vertical = 7.dp), color = Color(0xFF8DE5C3), style = MaterialTheme.typography.labelSmall)
                    }
                }
                Text(role.uppercase(), color = Color(0xFF7BD7F8), style = EyebrowStyle)
                Text(headline, color = Color.White, style = MaterialTheme.typography.headlineSmall)
                Text(subtitle, color = Color(0xFFD4DFEA), style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PremiumMetricTile(firstLabel, firstValue, Modifier.weight(1f))
                    PremiumMetricTile(secondLabel, secondValue, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PremiumMetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.11f))
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Text(label, color = Color(0xFFD4DFEA), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun PremiumFeatureTile(
    title: String,
    subtitle: String,
    symbol: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = false,
    onClick: () -> Unit = {}
) {
    Card(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.aspectRatio(1f).border(1.dp, Premium.Edge, RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White, disabledContainerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            Modifier.fillMaxSize().padding(13.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(Modifier.size(42.dp).background(Color(0xFFEAF6FC), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                Text(symbol, color = Premium.Deep, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = Premium.Text, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, color = Premium.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Status message pinned to the bottom of the screen so feedback is visible wherever the user tapped. */
@Composable
fun BoxScope.StatusBanner(message: String, onDismiss: () -> Unit) {
    if (message.isBlank()) return
    val error = Fmt.isError(message)
    androidx.compose.runtime.LaunchedEffect(message) { kotlinx.coroutines.delay(6_000); onDismiss() }
    Surface(
        onClick = onDismiss,
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(14.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (error) Color(0xFFFDECEE) else Premium.Deep,
        shadowElevation = 4.dp
    ) {
        Text(message, Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            color = if (error) Premium.Bad else Color.White, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Asks before an action that can't be undone from this screen. */
@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(confirm, color = Premium.Bad) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
