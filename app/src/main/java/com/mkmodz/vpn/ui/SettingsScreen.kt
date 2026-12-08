package com.mkmodz.vpn.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

const val PRIVACY_TEXT = """MKMODZ VPN Privacy Policy

What stays on your device: your WireGuard private key (generated on this phone, encrypted with the Android Keystore), your settings, favorites, and any provider configs you import.

What we do not do: we do not log, inspect or store your VPN traffic, browsing history or DNS queries, and the app contains no analytics or advertising SDKs.

Network requests the app makes: (1) to the backend URL you configure, to download your server list, authenticated with the access code you enter; (2) to api.ipify.org over HTTPS to display your current public IP address; (3) the WireGuard tunnel itself to the server you select.

Servers: the operator of the server you connect to can see the tunnel's connection metadata. Use only servers you own or trust.

Contact the operator of your MKMODZ backend for questions about data on that server."""

@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var url by remember(ui.backendUrl) { mutableStateOf(ui.backendUrl) }
    var code by remember(ui.accessCode) { mutableStateOf(ui.accessCode) }
    var dns by remember(ui.dns) { mutableStateOf(ui.dns) }
    var dialog by remember { mutableStateOf<String?>(null) }
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "1.0.0" }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.ArrowBack, "Back", tint = Gold, modifier = Modifier.size(28.dp).clip(CircleShape).clickable { onBack() })
            Text("Settings", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
        }
        GlassCard(Modifier.fillMaxWidth()) {
            SwitchRow("Auto Connect", "Connect to the last server when the app opens", ui.autoConnect, vm::setAutoConnect)
            SwitchRow("Auto Reconnect", "Retry automatically after drops and network changes", ui.autoReconnect, vm::setAutoReconnect)
            SwitchRow("Connection Notifications", "Alert when a connection fails", ui.notifications, vm::setNotifications)
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Label("Kill Switch")
            Body("Android enforces a kill switch itself. Open VPN settings, tap the gear next to MKMODZ VPN, and enable \"Always-on VPN\" and \"Block connections without VPN\".")
            TextButton(onClick = { ctx.startActivity(Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { Text("Open Android VPN settings", color = Gold) }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Label("DNS")
            Body("Leave empty to use each server's DNS. Example: 1.1.1.1, 2606:4700:4700::1111. DNS is always sent through the tunnel.")
            OutlinedTextField(dns, { dns = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("Custom DNS") })
            TextButton(onClick = { vm.setDns(dns) }) { Text("Save DNS", color = Gold) }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Label("Backend (My Servers)")
            OutlinedTextField(url, { url = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("https://vpn-admin.example.com") })
            OutlinedTextField(code, { code = it }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Access code") })
            TextButton(onClick = { vm.setBackend(url, code) }) { Text("Save & refresh servers", color = Gold) }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Label("This device's WireGuard public key")
            Body("Give this key to your server admin so they add it as a peer. The private key never leaves this phone.")
            Text(ui.devicePublicKey.ifBlank { "…" }, color = Gold, fontSize = 12.sp)
            TextButton(onClick = {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("WireGuard public key", ui.devicePublicKey))
            }) { Text("Copy public key", color = Gold) }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Label("Protocol")
            Body("WireGuard (Curve25519, ChaCha20-Poly1305, BLAKE2s) over UDP via the official wireguard-android tunnel library. All IPv4 and IPv6 traffic is routed through the tunnel.")
        }
        Button(onClick = { dialog = "privacy" }, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Bg), modifier = Modifier.fillMaxWidth()) { Text("Privacy Policy") }
        Button(onClick = { dialog = "about" }, colors = ButtonDefaults.buttonColors(containerColor = Gold2, contentColor = Bg), modifier = Modifier.fillMaxWidth()) { Text("About MKMODZ VPN") }
        Text("Version $version", color = TextSoft, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
    dialog?.let { d ->
        AlertDialog(
            onDismissRequest = { dialog = null },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Close", color = Gold) } },
            title = { Text(if (d == "privacy") "Privacy Policy" else "About") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(if (d == "privacy") PRIVACY_TEXT else "MKMODZ VPN $version\nPackage com.mkmodz.vpn\nA WireGuard VPN client for servers you own or are authorized to use.", fontSize = 13.sp)
                }
            },
        )
    }
}

@Composable private fun Label(t: String) = Text(t, color = Gold, fontWeight = FontWeight.Bold)
@Composable private fun Body(t: String) = Text(t, color = TextSoft, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp))

@Composable
private fun SwitchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(sub, color = TextSoft, fontSize = 12.sp)
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Gold, checkedThumbColor = Bg))
    }
}
