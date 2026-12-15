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
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
 val Ink=Color(0xFF101827); val Deep=Color(0xFF172B46); val Glass=Color(0xFF1B304D)
 val Edge=Color(0xFF294765); val Blue=Color(0xFF35BDF2); val Violet=Color(0xFF268CBF)
 val Gold=Color(0xFF35BDF2); val Text=Color(0xFFF1F5F9); val Muted=Color(0xFFA9BACB)
 val Good=Color(0xFF21C78A); val Bad=Color(0xFFFF6B7D); val Warn=Color(0xFFFFC978)
}
private val PremiumTypography=Typography(
 headlineSmall=TextStyle(fontSize=26.sp,fontWeight=FontWeight.Bold,letterSpacing=(-0.4).sp,lineHeight=32.sp),
 titleLarge=TextStyle(fontSize=20.sp,fontWeight=FontWeight.SemiBold),
 titleMedium=TextStyle(fontSize=16.sp,fontWeight=FontWeight.SemiBold),
 labelLarge=TextStyle(fontSize=12.sp,fontWeight=FontWeight.Bold,letterSpacing=2.sp),
 bodyLarge=TextStyle(fontSize=15.sp,lineHeight=22.sp),bodyMedium=TextStyle(fontSize=14.sp,lineHeight=21.sp))
@Composable fun PremiumTheme(content:@Composable ()->Unit){
 MaterialTheme(colorScheme=darkColorScheme(primary=Premium.Blue,onPrimary=Premium.Ink,background=Premium.Ink,
 surface=Premium.Deep,onBackground=Premium.Text,onSurface=Premium.Text,onSurfaceVariant=Premium.Muted,
 outline=Premium.Edge,error=Premium.Bad),typography=PremiumTypography,
 shapes=Shapes(small=RoundedCornerShape(12.dp),medium=RoundedCornerShape(20.dp),large=RoundedCornerShape(26.dp))){
  Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Premium.Ink,Color(0xFF132238),Color(0xFF101827))))){content()}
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
   Text("S",fontSize=25.sp,fontWeight=FontWeight.Black,color=Color.White)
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
  colors=ButtonDefaults.buttonColors(containerColor=Premium.Blue,contentColor=Premium.Ink,disabledContainerColor=Premium.Edge),
  elevation=ButtonDefaults.buttonElevation(defaultElevation=4.dp,pressedElevation=1.dp)) {
  Text(text,fontWeight=FontWeight.Bold,letterSpacing=0.2.sp)
 }
}


@Composable
fun PremiumDashboardHeader(role: String, headline: String, subtitle: String, firstLabel: String, firstValue: String, secondLabel: String, secondValue: String) {
 AnimatedVisibility(visible = true, enter = fadeIn() + slideInVertically(initialOffsetY = { it / 5 })) {
  Card(modifier=Modifier.fillMaxWidth(), shape=RoundedCornerShape(26.dp), colors=CardDefaults.cardColors(containerColor=Premium.Deep)) {
   Column(Modifier.padding(20.dp), verticalArrangement=androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
    Row(verticalAlignment=Alignment.CenterVertically) {
     PremiumBrandMark()
     Spacer(Modifier.weight(1f))
     Text("● READY", color=Premium.Good, fontSize=10.sp, fontWeight=FontWeight.Bold, letterSpacing=1.sp)
    }
    Text(role, color=Premium.Blue, fontSize=11.sp, fontWeight=FontWeight.Bold, letterSpacing=2.sp)
    Text(headline, color=Premium.Text, fontSize=25.sp, lineHeight=30.sp, fontWeight=FontWeight.Bold)
    Text(subtitle, color=Premium.Muted, fontSize=13.sp, lineHeight=19.sp)
    Row(horizontalArrangement=androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
     PremiumMetricTile(firstLabel, firstValue, Modifier.weight(1f))
     PremiumMetricTile(secondLabel, secondValue, Modifier.weight(1f))
    }
   }
  }
 }
}
@Composable
private fun PremiumMetricTile(label: String, value: String, modifier: Modifier = Modifier) {
 Card(modifier=modifier, shape=RoundedCornerShape(16.dp), colors=CardDefaults.cardColors(containerColor=Premium.Ink)) {
  Column(Modifier.padding(horizontal=12.dp, vertical=11.dp), verticalArrangement=androidx.compose.foundation.layout.Arrangement.spacedBy(3.dp)) {
   Text(value, color=Premium.Blue, fontSize=21.sp, fontWeight=FontWeight.Bold)
   Text(label, color=Premium.Muted, fontSize=10.sp, lineHeight=13.sp)
  }
 }
}
