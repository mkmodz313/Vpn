package com.mkmodz.vpn.ui

import android.app.Activity
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mkmodz.vpn.R
import com.mkmodz.vpn.data.ConnStatus
import com.mkmodz.vpn.util.formatBytes
import com.mkmodz.vpn.util.formatDuration
import com.mkmodz.vpn.util.formatSpeed
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(vm: AppViewModel, onServers: () -> Unit, onSettings: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val v by vm.vpn.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) vm.connect()
    }
    fun toggle() {
        when (v.status) {
            ConnStatus.Connected, ConnStatus.Connecting, ConnStatus.Reconnecting -> vm.disconnect()
            else -> {
                val intent = VpnService.prepare(ctx)
                if (intent != null) launcher.launch(intent) else vm.connect()
            }
        }
    }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(v.status) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    val duration = if (v.status == ConnStatus.Connected && v.since > 0) now - v.since else 0L

    val (label, labelColor) = when (v.status) {
        ConnStatus.Disconnected -> "Disconnected" to TextSoft
        ConnStatus.Connecting -> "Connecting…" to Gold2
        ConnStatus.Connected -> "Connected" to Gold
        ConnStatus.Reconnecting -> "Reconnecting…" to Gold2
        ConnStatus.Failed -> "Connection Failed" to Danger
    }
    val shown = if (v.status == ConnStatus.Disconnected || v.status == ConnStatus.Failed) ui.selected else v.server ?: ui.selected

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ic_shield), null, Modifier.size(44.dp))
            Spacer(Modifier.size(8.dp))
            Column(Modifier.weight(1f)) {
                Text("MKMODZ", color = Gold, fontWeight = FontWeight.Black, fontSize = 20.sp, letterSpacing = 3.sp)
                Text("VPN", color = Gold2, fontSize = 12.sp, letterSpacing = 6.sp)
            }
            Icon(Icons.Default.Settings, "Settings", tint = Gold, modifier = Modifier.size(28.dp).clip(CircleShape).clickable { onSettings() })
        }

        ui.message?.let { Text(it, color = Danger, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp).clickable { vm.dismissMessage() }) }

        Spacer(Modifier.height(12.dp))
        ConnectButton(v.status) { toggle() }
        Text(label, color = labelColor, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (v.status == ConnStatus.Failed || v.status == ConnStatus.Reconnecting) v.error?.let {
            Text(it, color = TextSoft, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(16.dp))

        GlassCard(Modifier.fillMaxWidth(), onClick = onServers) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(shown?.flag ?: "\uD83C\uDF10", fontSize = 30.sp)
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(shown?.let { "${it.country.ifBlank { it.countryCode }} · ${it.city}" } ?: "No server selected", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(shown?.name ?: "Tap to choose a server", color = TextSoft, fontSize = 12.sp)
                }
                Text("Change ›", color = Gold, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat("Public IP", ui.publicIp ?: "…", Modifier.weight(1f))
            Stat("Duration", formatDuration(duration), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat("↓ Download", formatSpeed(v.rxSpeed), Modifier.weight(1f))
            Stat("↑ Upload", formatSpeed(v.txSpeed), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat("Total downloaded", formatBytes(v.rxTotal), Modifier.weight(1f))
            Stat("Total uploaded", formatBytes(v.txTotal), Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(title: String, value: String, modifier: Modifier) {
    GlassCard(modifier) {
        Text(title, color = TextSoft, fontSize = 12.sp)
        Text(value, color = Gold, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
    }
}

@Composable
fun ConnectButton(status: ConnStatus, onClick: () -> Unit) {
    val t = rememberInfiniteTransition(label = "pulse")
    val pulse by t.animateFloat(
        0.85f, 1.15f,
        infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "p"
    )
    val busy = status == ConnStatus.Connecting || status == ConnStatus.Reconnecting
    val color = when (status) { ConnStatus.Connected -> Gold; ConnStatus.Failed -> Danger; else -> Gold2 }
    Box(Modifier.size(230.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val half = size.minDimension / 2
            val s = if (busy) pulse else 1f
            drawCircle(
                Brush.radialGradient(listOf(color.copy(alpha = if (status == ConnStatus.Connected) 0.45f else 0.18f), Color.Transparent)),
                radius = half * s
            )
            drawCircle(Brush.linearGradient(listOf(Gold, Gold2)), radius = half * 0.62f, style = Stroke(6.dp.toPx()))
            drawCircle(Color(0xFF111111), radius = half * 0.58f)
            val c = center; val r = size.minDimension * 0.14f
            drawArc(color, -60f, 300f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
            drawLine(color, Offset(c.x, c.y - r * 1.25f), Offset(c.x, c.y - r * 0.1f), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}
