package com.mkmodz.vpn.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.mkmodz.vpn.data.Server

@Composable
fun ServersScreen(vm: AppViewModel, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(0) }
    var showImport by remember { mutableStateOf(false) }
    val tabs = listOf("Recommended", "All Countries", "Favorites", "Recent", "Provider")

    val base = when (tab) { 4 -> ui.provider; 2, 3 -> ui.servers + ui.provider; else -> ui.servers }
    val filtered = base.filter { s -> query.isBlank() || listOf(s.name, s.country, s.city).any { it.contains(query, true) } }
    val list: List<Server> = when (tab) {
        0 -> filtered.filter { it.available }.sortedBy { ui.pings[it.id] ?: Int.MAX_VALUE }
        2 -> filtered.filter { it.id in ui.favorites }
        3 -> ui.recents.mapNotNull { id -> filtered.find { it.id == id } }
        else -> filtered.sortedWith(compareBy({ it.country }, { it.city }))
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.ArrowBack, "Back", tint = Gold, modifier = Modifier.size(28.dp).clip(CircleShape).clickable { onBack() })
            Text("Servers", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp).weight(1f))
            Icon(Icons.Default.Refresh, "Refresh", tint = Gold, modifier = Modifier.size(28.dp).clip(CircleShape).clickable { vm.refreshServers() })
        }
        ui.message?.let { Text(it, color = Danger, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp).clickable { vm.dismissMessage() }) }
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true, label = { Text("Search country, city or server") },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEachIndexed { i, t ->
                FilterChip(
                    selected = tab == i, onClick = { tab = i }, label = { Text(t) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = Bg),
                )
            }
        }
        if (tab == 4) {
            TextButton(onClick = { showImport = true }) { Text("+ Import WireGuard config", color = Gold) }
        }
        if (list.isEmpty()) {
            Text(
                when {
                    ui.loading -> "Loading…"
                    tab == 4 -> "No provider configs imported yet."
                    ui.backendUrl.isBlank() -> "No servers yet. Set your backend URL and access code in Settings, or import a WireGuard config under Provider."
                    else -> "No servers to show."
                },
                color = TextSoft, modifier = Modifier.padding(top = 24.dp),
            )
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
            items(list, key = { it.id }) { s ->
                GlassCard(Modifier.fillMaxWidth(), onClick = { if (vm.select(s)) onBack() }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.flag, fontSize = 28.sp)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(s.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("${s.country.ifBlank { s.countryCode }} · ${s.city}", color = TextSoft, fontSize = 12.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(Modifier.size(8.dp).clip(CircleShape).background(if (s.available) Color(0xFF4CAF50) else Danger))
                                Text(
                                    (if (s.available) "Available" else s.status.replaceFirstChar { it.uppercase() }) +
                                        (ui.selectedId?.let { if (it == s.id) " · Selected" else "" } ?: ""),
                                    color = TextSoft, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                        }
                        Text(ui.pings[s.id]?.let { "$it ms" } ?: "— ms", color = Gold2, fontSize = 13.sp)
                        Icon(
                            Icons.Default.Star, "Favorite",
                            tint = if (s.id in ui.favorites) Gold else Color(0xFF444444),
                            modifier = Modifier.padding(start = 10.dp).size(26.dp).clip(CircleShape).clickable { vm.toggleFavorite(s.id) },
                        )
                    }
                    if (s.source == "provider") {
                        TextButton(onClick = { vm.removeImported(s.id) }) { Text("Remove", color = Danger, fontSize = 12.sp) }
                    }
                }
            }
        }
    }
    if (showImport) ImportDialog(onDismiss = { showImport = false }) { n, c, ci, t -> vm.importConfig(n, c, ci, t); showImport = false }
}

@Composable
private fun ImportDialog(onDismiss: () -> Unit, onImport: (String, String, String, String) -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf("") }
    var cc by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { text = it.readText() } }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onImport(name, cc, city, text) }) { Text("Import", color = Gold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text("Import WireGuard config") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(cc, { cc = it.take(2) }, label = { Text("Country code (e.g. DE)") }, singleLine = true)
                OutlinedTextField(city, { city = it }, label = { Text("City") }, singleLine = true)
                OutlinedTextField(text, { text = it }, label = { Text("Paste .conf contents") }, minLines = 3, maxLines = 5)
                TextButton(onClick = { picker.launch(arrayOf("*/*")) }) { Text("Open .conf file…", color = Gold) }
            }
        },
    )
}
