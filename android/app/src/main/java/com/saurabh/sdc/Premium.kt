package com.saurabh.sdc
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
object Premium {
 val Ink=Color(0xFF050914); val Deep=Color(0xFF0A1226); val Glass=Color(0xCC111C38)
 val Edge=Color(0xFF2A3C6B); val Blue=Color(0xFF5B8CFF); val Violet=Color(0xFF8B6BFF)
 val Gold=Color(0xFFE9C46A); val Text=Color(0xFFF1F5FF); val Muted=Color(0xFF9FB0D6)
 val Good=Color(0xFF3DDC97); val Bad=Color(0xFFFF6B7D); val Warn=Color(0xFFFFC978)
}
private val PremiumTypography=Typography(
 headlineSmall=TextStyle(fontSize=26.sp,fontWeight=FontWeight.Bold,letterSpacing=(-0.4).sp,lineHeight=32.sp),
 titleLarge=TextStyle(fontSize=20.sp,fontWeight=FontWeight.SemiBold),
 titleMedium=TextStyle(fontSize=16.sp,fontWeight=FontWeight.SemiBold),
 labelLarge=TextStyle(fontSize=12.sp,fontWeight=FontWeight.Bold,letterSpacing=2.sp),
 bodyLarge=TextStyle(fontSize=15.sp,lineHeight=22.sp),bodyMedium=TextStyle(fontSize=14.sp,lineHeight=21.sp))
@Composable fun PremiumTheme(content:@Composable ()->Unit){
 MaterialTheme(colorScheme=darkColorScheme(primary=Premium.Blue,onPrimary=Color.White,background=Premium.Ink,
 surface=Premium.Deep,onBackground=Premium.Text,onSurface=Premium.Text,onSurfaceVariant=Premium.Muted,
 outline=Premium.Edge,error=Premium.Bad),typography=PremiumTypography){
  Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Premium.Ink,Color(0xFF0B1330),Color(0xFF140F33))))){content()}
 }
}
@Composable fun PremiumCard(content:@Composable ColumnScope.()->Unit){
 Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(22.dp),
 colors=CardDefaults.cardColors(containerColor=Premium.Glass)){Column(Modifier.padding(16.dp),content=content)}
}
@Composable fun PremiumEyebrow(text:String){Text(text,style=MaterialTheme.typography.labelLarge,color=Premium.Gold)}


@Composable
fun PremiumBrandMark() {
 Row(verticalAlignment=Alignment.CenterVertically) {
  Box(Modifier.size(54.dp).background(Brush.linearGradient(listOf(Premium.Blue,Premium.Violet)),CircleShape),contentAlignment=Alignment.Center) {
   Icon(Icons.Default.Shield,contentDescription="SDC shield",tint=Color.White,modifier=Modifier.size(30.dp))
  }
  Spacer(Modifier.width(12.dp))
  Column {
   Text("SAURABH",fontSize=15.sp,fontWeight=FontWeight.Bold,letterSpacing=2.sp,color=Premium.Text)
   Text("DEVICE CONTROL",fontSize=10.sp,fontWeight=FontWeight.SemiBold,letterSpacing=2.sp,color=Premium.Muted)
  }
 }
}

@Composable
fun PremiumPrimaryButton(text:String,enabled:Boolean=true,onClick:()->Unit) {
 Button(onClick=onClick,enabled=enabled,modifier=Modifier.fillMaxWidth().height(54.dp),
  shape=RoundedCornerShape(16.dp),
  colors=ButtonDefaults.buttonColors(containerColor=Premium.Blue,disabledContainerColor=Premium.Edge),
  elevation=ButtonDefaults.buttonElevation(defaultElevation=4.dp,pressedElevation=1.dp)) {
  Text(text,fontWeight=FontWeight.Bold,letterSpacing=0.2.sp)
 }
}
