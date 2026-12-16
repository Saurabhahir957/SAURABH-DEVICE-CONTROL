package com.saurabh.sdc

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// =====================================================================
// SDC glass design system: one dark "aurora" background with frosted
// glass cards, tiles and buttons on top. Used by both apps.
// =====================================================================

object Glass {
    val Bg0 = Color(0xFF050914)
    val Bg1 = Color(0xFF0A1430)
    val Bg2 = Color(0xFF0E1C44)
    val Text = Color(0xFFF4F7FF)
    val Muted = Color(0xFFAAB6CE)
    val Faint = Color(0xFF7886A3)
    val Edge = Color.White.copy(alpha = 0.14f)
    val Line = Color.White.copy(alpha = 0.08f)
    val Cyan = Color(0xFF38BDF8)
    val Indigo = Color(0xFF6366F1)
    val Violet = Color(0xFFA78BFA)
    val Teal = Color(0xFF2DD4BF)
    val Good = Color(0xFF34D399)
    val Warn = Color(0xFFFBBF24)
    val Bad = Color(0xFFF87171)
    val Pink = Color(0xFFF472B6)
    val Dialog = Color(0xFF131D3B)
    val Accent = Brush.linearGradient(listOf(Cyan, Indigo))
}

/** Small spaced capitals used above titles. */
val EyebrowStyle = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)

private val GlassTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp, lineHeight = 40.sp),
    headlineLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp, lineHeight = 36.sp),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold, lineHeight = 25.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)
)

/** App-wide toast-style message shown at the bottom of every screen. */
object Banner {
    var text by mutableStateOf("")
    fun show(message: String) { text = message }
}

@Composable
fun PremiumTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Glass.Cyan, onPrimary = Glass.Bg0,
            secondary = Glass.Violet, onSecondary = Glass.Bg0,
            background = Glass.Bg0, onBackground = Glass.Text,
            surface = Glass.Dialog, onSurface = Glass.Text,
            surfaceVariant = Color(0xFF1A2547), onSurfaceVariant = Glass.Muted,
            outline = Glass.Edge, error = Glass.Bad
        ),
        typography = GlassTypography,
        shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp))
    ) {
        CompositionLocalProvider(LocalContentColor provides Glass.Text) {
            Box(Modifier.fillMaxSize()) {
                AuroraBackground()
                Box(Modifier.fillMaxSize().safeDrawingPadding()) { content() }
            }
        }
    }
}

/** Deep navy gradient with soft coloured light behind the glass. */
@Composable
fun AuroraBackground() {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Glass.Bg0, Glass.Bg1, Glass.Bg2)))
        val w = size.width
        fun glow(color: Color, alpha: Float, x: Float, y: Float, r: Float) {
            val c = Offset(x, y)
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), center = c, radius = r), radius = r, center = c)
        }
        glow(Glass.Cyan, 0.22f, w * 0.05f, w * 0.15f, w * 0.85f)
        glow(Glass.Indigo, 0.24f, w * 0.95f, w * 0.55f, w * 0.9f)
        glow(Glass.Violet, 0.14f, w * 0.25f, w * 1.6f, w * 0.9f)
        glow(Glass.Teal, 0.10f, w * 0.9f, w * 2.4f, w * 0.8f)
    }
}

/** Frosted glass surface: translucent fill and a light top edge. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(22.dp), strong: Boolean = false, tint: Color? = null): Modifier = this
    .clip(shape)
    .background(
        Brush.verticalGradient(
            if (tint != null) listOf(tint.copy(alpha = 0.22f), tint.copy(alpha = 0.08f))
            else listOf(Color.White.copy(alpha = if (strong) 0.13f else 0.085f), Color.White.copy(alpha = if (strong) 0.07f else 0.035f))
        )
    )
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.05f))), shape)

// ---------------------------------------------------------------- icons

private fun vector(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addPath(pathData = addPathNodes(path), fill = SolidColor(Color.White)).build()

/** Extra Material icons drawn from their standard 24dp paths. */
object SdcIcons {
    val Shield by lazy { vector("shield", "M12,1L3,5v6c0,5.55 3.84,10.74 9,12 5.16,-1.26 9,-6.45 9,-12V5l-9,-4z") }
    val Hourglass by lazy { vector("hourglass", "M6,2v6h0.01L6,8.01 10,12l-4,4 0.01,0.01H6V22h12v-5.99h-0.01L18,16l-4,-4 4,-3.99 -0.01,-0.01H18V2H6zM16,16.5V20H8v-3.5l4,-4 4,4zM12,11.5l-4,-4V4h8v3.5l-4,4z") }
    val Moon by lazy { vector("moon", "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9 9,-4.03 9,-9c0,-0.46 -0.04,-0.92 -0.1,-1.36 -0.98,1.37 -2.58,2.26 -4.4,2.26 -2.98,0 -5.4,-2.42 -5.4,-5.4 0,-1.81 0.89,-3.42 2.26,-4.4C12.92,3.04 12.46,3 12,3z") }
    val Block by lazy { vector("block", "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM4,12c0,-4.42 3.58,-8 8,-8 1.85,0 3.55,0.63 4.9,1.69L5.69,16.9C4.63,15.55 4,13.85 4,12zM12,20c-1.85,0 -3.55,-0.63 -4.9,-1.69L18.31,7.1C19.37,8.45 20,10.15 20,12c0,4.42 -3.58,8 -8,8z") }
    val Qr by lazy { vector("qr", "M3,11h8V3H3V11zM5,5h4v4H5V5zM3,21h8v-8H3V21zM5,15h4v4H5V15zM13,3v8h8V3H13zM19,9h-4V5h4V9zM19,19h2v2h-2zM13,13h2v2h-2zM15,15h2v2h-2zM13,17h2v2h-2zM15,19h2v2h-2zM17,17h2v2h-2zM17,13h2v2h-2zM19,15h2v2h-2z") }
    val Battery by lazy { vector("battery", "M15.67,4H14V2h-4v2H8.33C7.6,4 7,4.6 7,5.33v15.33C7,21.4 7.6,22 8.33,22h7.33c0.74,0 1.34,-0.6 1.34,-1.33V5.33C17,4.6 16.4,4 15.67,4z") }
    val Chart by lazy { vector("chart", "M5,9.2h3V19H5zM10.6,5h2.8v14h-2.8zM16.2,13H19v6h-2.8z") }
    val Apps by lazy { vector("apps", "M4,8h4V4H4v4zM10,20h4v-4h-4v4zM4,20h4v-4H4v4zM4,14h4v-4H4v4zM10,14h4v-4h-4v4zM16,4v4h4V4h-4zM10,8h4V4h-4v4zM16,14h4v-4h-4v4zM16,20h4v-4h-4v4z") }
    val Phone by lazy { vector("phone", "M17,1.01L7,1c-1.1,0 -2,0.9 -2,2v18c0,1.1 0.9,2 2,2h10c1.1,0 2,-0.9 2,-2V3c0,-1.1 -0.9,-1.99 -2,-1.99zM17,19H7V5h10v14z") }
    val Family by lazy { vector("family", "M16,11c1.66,0 2.99,-1.34 2.99,-3S17.66,5 16,5c-1.66,0 -3,1.34 -3,3s1.34,3 3,3zM8,11c1.66,0 2.99,-1.34 2.99,-3S9.66,5 8,5C6.34,5 5,6.34 5,8s1.34,3 3,3zM8,13c-2.33,0 -7,1.17 -7,3.5V19h14v-2.5c0,-2.33 -4.67,-3.5 -7,-3.5zM16,13c-0.29,0 -0.62,0.02 -0.97,0.05 1.16,0.84 1.97,1.97 1.97,3.45V19h6v-2.5c0,-2.33 -4.67,-3.5 -7,-3.5z") }
    val Eye by lazy { vector("eye", "M12,4.5C7,4.5 2.73,7.61 1,12c1.73,4.39 6,7.5 11,7.5s9.27,-3.11 11,-7.5c-1.73,-4.39 -6,-7.5 -11,-7.5zM12,17c-2.76,0 -5,-2.24 -5,-5s2.24,-5 5,-5 5,2.24 5,5 -2.24,5 -5,5zM12,9c-1.66,0 -3,1.34 -3,3s1.34,3 3,3 3,-1.34 3,-3 -1.34,-3 -3,-3z") }
    val Ring by lazy { vector("ring", "M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.89,2 2,2zM18,16v-5c0,-3.07 -1.64,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 -1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68C7.63,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2z") }
}

// ------------------------------------------------------------ building blocks

@Composable
fun BrandMark(size: Dp = 52.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(Glass.Accent)
            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(size * 0.3f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(SdcIcons.Shield, null, tint = Color.White, modifier = Modifier.size(size * 0.5f))
        Text("S", color = Glass.Indigo, fontWeight = FontWeight.Black, fontSize = (size.value * 0.22f).sp, modifier = Modifier.padding(top = size * 0.02f))
    }
}

/** Logo with the product name, e.g. "SDC Parent". */
@Composable
fun BrandHeader(product: String, caption: String = "Saurabh Device Control") {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BrandMark(44.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(product, style = MaterialTheme.typography.titleMedium, color = Glass.Text)
            Text(caption, style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
        }
    }
}

@Composable
fun Eyebrow(text: String, color: Color = Glass.Cyan) = Text(text.uppercase(), style = EyebrowStyle, color = color)

@Composable
fun SectionTitle(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Glass.Text, modifier = Modifier.weight(1f))
        if (action != null) Text(action, color = Glass.Cyan, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 8.dp, vertical = 6.dp))
    }
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, strong: Boolean = false, tint: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().glass(strong = strong, tint = tint).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
fun IconBadge(icon: ImageVector, tint: Color, size: Dp = 40.dp) {
    val shape = RoundedCornerShape(size * 0.32f)
    Box(
        Modifier.size(size).clip(shape)
            .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.42f), tint.copy(alpha = 0.14f))))
            .border(1.dp, tint.copy(alpha = 0.45f), shape),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.52f)) }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text, color = color, style = MaterialTheme.typography.labelMedium, maxLines = 1,
        modifier = modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

/** One function of the app, shown as a glass tile in the home grid. */
data class Tile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
    val badge: String? = null,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

@Composable
fun GlassTile(tile: Tile, modifier: Modifier = Modifier) {
    Column(
        modifier.height(136.dp).glass()
            .clickable(enabled = tile.enabled, role = Role.Button, onClick = tile.onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            IconBadge(tile.icon, if (tile.enabled) tile.tint else Glass.Faint)
            Spacer(Modifier.weight(1f))
            if (tile.badge != null) Pill(tile.badge, tile.tint)
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(tile.title, style = MaterialTheme.typography.titleSmall, color = if (tile.enabled) Glass.Text else Glass.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(tile.subtitle, style = MaterialTheme.typography.bodySmall, color = Glass.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun TileGrid(tiles: List<Tile>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { GlassTile(it, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Compact glass button with an icon above its label, for quick actions. */
@Composable
fun QuickAction(label: String, icon: ImageVector, tint: Color, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        modifier.height(88.dp).glass(RoundedCornerShape(20.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        IconBadge(icon, if (enabled) tint else Glass.Faint, 36.dp)
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (enabled) Glass.Text else Glass.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Tappable row inside a card that opens another screen. */
@Composable
fun NavRow(title: String, subtitle: String, icon: ImageVector, tint: Color, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, tint, 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Glass.Text)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
        }
        Icon(Icons.Rounded.KeyboardArrowRight, null, tint = Glass.Faint)
    }
}

// ---------------------------------------------------------------- buttons

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.height(54.dp).clip(shape)
            .background(if (enabled) Glass.Accent else SolidColor(Color.White.copy(alpha = 0.07f)))
            .border(1.dp, Color.White.copy(alpha = if (enabled) 0.3f else 0.1f), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (enabled) Color.White else Glass.Faint, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp), maxLines = 1) }
}

@Composable
fun SecondaryButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier.fillMaxWidth(), color: Color = Glass.Text, onClick: () -> Unit) {
    Box(
        modifier.height(50.dp).glass(RoundedCornerShape(16.dp), tint = if (color == Glass.Bad) Glass.Bad else null)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (enabled) color else Glass.Faint, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 8.dp)) }
}

@Composable
fun LinkButton(text: String, color: Color = Glass.Cyan, onClick: () -> Unit) {
    Text(text, color = color, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp))
}

@Composable
fun CircleIconButton(icon: ImageVector, description: String, badge: Int = 0, onClick: () -> Unit) {
    Box {
        Box(Modifier.size(44.dp).glass(CircleShape).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, description, tint = Glass.Text, modifier = Modifier.size(22.dp))
        }
        if (badge > 0) Box(Modifier.align(Alignment.TopEnd).size(18.dp).clip(CircleShape).background(Glass.Bad), contentAlignment = Alignment.Center) {
            Text(badge.coerceAtMost(9).toString(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ---------------------------------------------------------------- rows & inputs

@Composable
fun InfoRow(label: String, value: String, valueColor: Color = Glass.Muted) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Glass.Text)
        Spacer(Modifier.width(12.dp))
        Text(value, modifier = Modifier.widthIn(max = 180.dp), style = MaterialTheme.typography.bodyMedium, color = valueColor, textAlign = TextAlign.End)
    }
}

/** Kept for older call sites: a label and its value on one line. */
@Composable
internal fun RuleLine(name: String, value: String) = InfoRow(name, value)

@Composable
fun Hairline() = Box(Modifier.fillMaxWidth().height(1.dp).background(Glass.Line))

@Composable
fun SwitchRow(title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Glass.Text)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, enabled = enabled, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White, checkedTrackColor = Glass.Cyan, checkedBorderColor = Glass.Cyan,
                uncheckedThumbColor = Glass.Muted, uncheckedTrackColor = Color.White.copy(alpha = 0.08f), uncheckedBorderColor = Glass.Edge
            )
        )
    }
}

@Composable
fun glassFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Glass.Text, unfocusedTextColor = Glass.Text,
    focusedContainerColor = Color.White.copy(alpha = 0.06f), unfocusedContainerColor = Color.White.copy(alpha = 0.04f),
    focusedBorderColor = Glass.Cyan, unfocusedBorderColor = Glass.Edge,
    focusedLabelColor = Glass.Cyan, unfocusedLabelColor = Glass.Muted, cursorColor = Glass.Cyan,
    focusedPlaceholderColor = Glass.Faint, unfocusedPlaceholderColor = Glass.Faint,
    focusedSupportingTextColor = Glass.Muted, unfocusedSupportingTextColor = Glass.Muted
)

@Composable
fun GlassField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    placeholder: String = "",
    supporting: String = "",
    number: Boolean = false,
    password: Boolean = false
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value, onChange, modifier = modifier, singleLine = true, shape = RoundedCornerShape(16.dp),
        label = { Text(label) },
        placeholder = if (placeholder.isNotBlank()) ({ Text(placeholder) }) else null,
        supportingText = if (supporting.isNotBlank()) ({ Text(supporting) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else if (password) KeyboardType.Password else KeyboardType.Text),
        visualTransformation = if (password && !visible) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (password) ({ Text(if (visible) "Hide" else "Show", color = Glass.Cyan, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { visible = !visible }.padding(10.dp)) }) else null,
        colors = glassFieldColors()
    )
}

/** Circular progress ring with text in the middle. */
@Composable
fun ProgressRing(progress: Float, color: Color, size: Dp = 116.dp, stroke: Dp = 11.dp, content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = Stroke(stroke.toPx(), cap = StrokeCap.Round)
            val inset = stroke.toPx() / 2
            val arcSize = androidx.compose.ui.geometry.Size(this.size.width - inset * 2, this.size.height - inset * 2)
            drawArc(Color.White.copy(alpha = 0.08f), -90f, 360f, false, topLeft = Offset(inset, inset), size = arcSize, style = s)
            drawArc(Brush.sweepGradient(listOf(color, Glass.Indigo, color)), -90f, 360f * progress.coerceIn(0f, 1f), false, topLeft = Offset(inset, inset), size = arcSize, style = s)
        }
        content()
    }
}

// ---------------------------------------------------------------- screens

/** Standard detail screen: back button, title and scrolling content. */
@Composable
fun DetailScreen(title: String, subtitle: String = "", onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.Rounded.ArrowBack, "Back", onClick = onBack)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, color = Glass.Text)
                if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Glass.Muted)
            }
        }
        Spacer(Modifier.height(2.dp))
        content()
    }
}

/** Animated logo shown while the app starts. */
@Composable
fun SplashScreen(product: String, tagline: String, onDone: () -> Unit) {
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(1300); onDone() }
    val pulse by rememberInfiniteTransition(label = "splash").animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse), label = "pulse")
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.size(150.dp).scale(pulse).clip(CircleShape).background(Brush.radialGradient(listOf(Glass.Cyan.copy(alpha = 0.35f), Color.Transparent))))
                BrandMark(96.dp)
            }
            Spacer(Modifier.height(22.dp))
            Text(product, style = MaterialTheme.typography.headlineMedium, color = Glass.Text)
            Spacer(Modifier.height(6.dp))
            Text(tagline, style = MaterialTheme.typography.bodyMedium, color = Glass.Muted, textAlign = TextAlign.Center)
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            LinearProgressIndicator(Modifier.width(120.dp).clip(RoundedCornerShape(50)), color = Glass.Cyan, trackColor = Color.White.copy(alpha = 0.08f))
            Spacer(Modifier.height(12.dp))
            Text("Saurabh Device Control", style = MaterialTheme.typography.bodySmall, color = Glass.Faint)
        }
    }
}

/** Bottom message bar; tap to dismiss, hides itself after six seconds. */
@Composable
fun BoxScope.StatusBanner(message: String, onDismiss: () -> Unit) {
    if (message.isBlank()) return
    val error = Fmt.isError(message)
    LaunchedEffect(message) { kotlinx.coroutines.delay(6_000); onDismiss() }
    Row(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(14.dp)
            .clip(RoundedCornerShape(18.dp)).background(if (error) Color(0xFF3A1620) else Color(0xFF112A44))
            .border(1.dp, (if (error) Glass.Bad else Glass.Cyan).copy(alpha = 0.5f), RoundedCornerShape(18.dp))
            .clickable(onClick = onDismiss).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (error) Glass.Bad else Glass.Good))
        Spacer(Modifier.width(12.dp))
        Text(message, color = Glass.Text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Asks before an action that can't be undone from this screen. */
@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Glass.Dialog, titleContentColor = Glass.Text, textContentColor = Glass.Muted,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(confirm, color = Glass.Bad) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Glass.Text) } }
    )
}
