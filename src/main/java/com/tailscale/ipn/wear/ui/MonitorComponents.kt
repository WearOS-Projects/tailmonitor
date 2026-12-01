// UI structure originally adapted from Tailware; see THIRD_PARTY_NOTICES.md.
package com.tailscale.ipn.wear.ui

import androidx.compose.foundation.*
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import com.tailscale.ipn.wear.MonitorDevice

internal object TailwarePalette {
  val Ice = Color(0xFFEAF4F5)
  val Muted = Color(0xFF9BADBC)
  val Signal = Color(0xFF90D8BD)
  val Warning = Color(0xFFFFC38A)
  val Base = Color(0xFF080D14)
  val Panel = Color(0xFF14212D)
}

@Composable internal fun TailwareListScreen(title: String, content: ScalingLazyListScope.() -> Unit) {
  val state = rememberScalingLazyListState(initialCenterItemIndex = 0)
  Scaffold(modifier = Modifier.background(TailwarePalette.Base), timeText = { TimeText() }, positionIndicator = { PositionIndicator(scalingLazyListState = state) }) {
    ScalingLazyColumn(
      modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0C1115), TailwarePalette.Base, TailwarePalette.Base))),
      state = state, horizontalAlignment = Alignment.CenterHorizontally,
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 36.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item { Text(title, fontSize = 13.sp, letterSpacing = 1.3.sp, fontWeight = FontWeight.Medium, color = TailwarePalette.Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 4.dp)) }
      content()
    }
  }
}

@Composable internal fun TailwareChip(label: String, onClick: () -> Unit, secondary: String? = null,
    enabled: Boolean = true, accent: Boolean = false, danger: Boolean = false) {
  val shape = RoundedCornerShape(24.dp)
  Column(Modifier.fillMaxWidth().clip(shape)
    .background(if (accent) Color(0xFF16382F) else TailwarePalette.Panel)
    .border(.6.dp, if (accent) Color(0xFF2E6554) else Color(0xFF263542), shape)
    .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    .padding(horizontal = 17.dp, vertical = 13.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(label, color = if (!enabled) TailwarePalette.Muted else if (danger) Color(0xFFFFADAB) else if (accent) TailwarePalette.Signal else TailwarePalette.Ice,
      fontWeight = FontWeight.Medium, fontSize = 14.sp, textAlign = TextAlign.Center)
    if (secondary != null) Text(secondary, fontSize = 11.sp, color = TailwarePalette.Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 3.dp))
  }
}

@Composable internal fun TailwareInfo(label: String, value: String, mono: Boolean = false, valueColor: Color = TailwarePalette.Ice) {
  Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF101A24)).padding(horizontal = 14.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(label.uppercase(), fontSize = 9.sp, letterSpacing = 1.2.sp, color = TailwarePalette.Muted, textAlign = TextAlign.Center)
    Spacer(Modifier.height(5.dp))
    Text(value, color = valueColor, textAlign = TextAlign.Center, fontSize = 13.sp, fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default)
  }
}

@Composable internal fun StatusHero(online: Int, total: Int, subtitle: String, loaded: Boolean) {
  val count = animateIntAsState(online, tween(380), label = "online devices")
  Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Text("Your tailnet", fontSize = 15.sp, color = TailwarePalette.Muted)
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.Bottom) {
      Text(if (loaded) "${count.value}" else "—", fontSize = 66.sp, lineHeight = 70.sp,
        fontWeight = FontWeight.Medium, color = TailwarePalette.Ice)
      if (loaded) Text(" / $total", fontSize = 20.sp, color = TailwarePalette.Muted,
        modifier = Modifier.padding(start = 4.dp, bottom = 13.dp))
    }
    Text(if (loaded) "online now" else "ready when you are", fontSize = 15.sp,
      color = TailwarePalette.Signal)
    Spacer(Modifier.height(8.dp))
    Text(subtitle, fontSize = 11.sp, color = TailwarePalette.Muted, textAlign = TextAlign.Center,
      maxLines = 2, overflow = TextOverflow.Ellipsis)
  }
}

@Composable internal fun DeviceCard(device: MonitorDevice, onClick: () -> Unit) {
  val color = when (device.online) { true -> TailwarePalette.Signal; false -> Color(0xFF78838C); null -> TailwarePalette.Warning }
  Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
    .clickable(role = Role.Button, onClick = onClick)
    .padding(horizontal = 15.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(9.dp).clip(CircleShape).background(color))
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
      Text(device.hostname.ifBlank { device.name }, fontWeight = FontWeight.Medium, fontSize = 16.sp,
        color = TailwarePalette.Ice, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text("${statusLabel(device.online)} · ${device.os}", color = TailwarePalette.Muted, fontSize = 11.sp,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Text("›", color = TailwarePalette.Muted, fontSize = 19.sp)
  }
}
