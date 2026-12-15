package com.saurabh.sdc

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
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
    val Glass = Color(0xFF1D3553)
    val Edge = Color(0xFF35516D)
    val Blue = Color(0xFF35BDF2)
    val Violet = Color(0xFF268CBF)
    val Text = Color(0xFFF1F5F9)
    val Muted = Color(0xFFA9BACB)
    val Good = Color(0xFF21C78A)
    val Bad = Color(0xFFFF6B7D)
    val Warn = Color(0xFFFFC978)
}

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
    labelLarge = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp),
    labelMedium = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
)

@Composable
fun PremiumTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Premium.Blue,
            onPrimary = Premium.Ink,
            secondary = Premium.Good,
            onSecondary = Premium.Ink,
            background = Premium.Ink,
            onBackground = Premium.Text,
            surface = Premium.Deep,
            onSurface = Premium.Text,
            onSurfaceVariant = Premium.Muted,
            outline = Premium.Edge,
            error = Premium.Bad
        ),
        typography = PremiumTypography,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(19.dp),
            large = RoundedCornerShape(26.dp)
        )
    ) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0D1726), Premium.Ink, Color(0xFF142A40))
                )
            )
        ) { content() }
    }
}

@Composable
fun PremiumCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(23.dp),
        colors = CardDefaults.cardColors(containerColor = Premium.Glass),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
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
    Text(text.uppercase(), style = MaterialTheme.typography.labelLarge, color = Premium.Blue)
}

@Composable
fun PremiumBrandMark() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(54.dp).background(
                Brush.linearGradient(listOf(Premium.Blue, Premium.Violet)),
                CircleShape
            ),
            contentAlignment = Alignment.Center
        ) {
            Text("S", fontSize = 26.sp, fontWeight = FontWeight.Black, color = Premium.Ink)
        }
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("SAURABH", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.2.sp, color = Premium.Text)
            Text("DEVICE CONTROL", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp, color = Premium.Muted)
        }
    }
}

@Composable
fun PremiumPrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Premium.Blue,
            contentColor = Premium.Ink,
            disabledContainerColor = Premium.Edge,
            disabledContentColor = Premium.Muted
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp, pressedElevation = 0.dp)
    ) {
        Text(text, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp)
    }
}

@Composable
fun PremiumSectionHeader(eyebrow: String, title: String, subtitle: String = "") {
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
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
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = Premium.Deep),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().background(
                    Brush.linearGradient(listOf(Color(0xFF1C3A59), Premium.Deep, Color(0xFF142A43)))
                ).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PremiumBrandMark()
                    Spacer(Modifier.weight(1f))
                    Surface(shape = CircleShape, color = Premium.Ink.copy(alpha = 0.7f)) {
                        Text(
                            "  SECURE SPACE  ",
                            Modifier.padding(vertical = 7.dp),
                            color = Premium.Good,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                Text(role.uppercase(), color = Premium.Blue, style = MaterialTheme.typography.labelLarge)
                Text(headline, color = Premium.Text, style = MaterialTheme.typography.headlineSmall)
                Text(subtitle, color = Premium.Muted, style = MaterialTheme.typography.bodyMedium)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
        shape = RoundedCornerShape(17.dp),
        colors = CardDefaults.cardColors(containerColor = Premium.Ink.copy(alpha = 0.82f))
    ) {
        Column(
            Modifier.padding(horizontal = 13.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(value, color = Premium.Blue, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Text(label, color = Premium.Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}
