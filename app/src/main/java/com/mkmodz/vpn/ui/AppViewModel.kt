package com.mkmodz.vpn.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mkmodz.vpn.data.ApiClient
import com.mkmodz.vpn.data.ConnStatus
import com.mkmodz.vpn.data.ImportedWireGuardAdapter
import com.mkmodz.vpn.data.Prefs
import com.mkmodz.vpn.data.Server
import com.mkmodz.vpn.util.Net
import com.mkmodz.vpn.vpn.ConfigBuilder
import com.mkmodz.vpn.vpn.VpnController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Ui(
    val servers: List<Server> = emptyList(),
    val provider: List<Server> = emptyList(),
    val favorites: Set<String> = emptySet(),
    val recents: List<String> = emptyList(),
    val selectedId: String? = null,
    val pings: Map<String, Int?> = emptyMap(),
    val publicIp: String? = null,
    val loading: Boolean = false,
    val message: String? = null,
    val autoConnect: Boolean = false,
    val autoReconnect: Boolean = true,
    val notifications: Boolean = true,
    val dns: String = "",
    val backendUrl: String = "",
    val accessCode: String = "",
    val devicePublicKey: String = "",
) {
    val selected: Server? get() = (servers + provider).find { it.id == selectedId }
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    val vpn = VpnController.state
    private val _ui = MutableStateFlow(Ui())
    val ui: StateFlow<Ui> = _ui.asStateFlow()

    init {
        _ui.value = Ui(
            servers = prefs.cachedServers, provider = prefs.importedServers,
            favorites = prefs.favorites, recents = prefs.recents, selectedId = prefs.lastServerId,
            autoConnect = prefs.autoConnect, autoReconnect = prefs.autoReconnect,
            notifications = prefs.notifications, dns = prefs.dnsOverride,
            backendUrl = prefs.backendUrl, accessCode = prefs.accessCode,
        )
        viewModelScope.launch(Dispatchers.IO) {
            val pub = runCatching { prefs.devicePublicKey() }.getOrDefault("")
            _ui.update { it.copy(devicePublicKey = pub) }
        }
        // Refresh the real public IP whenever the tunnel settles into Connected / Disconnected.
        viewModelScope.launch {
            vpn.map { it.status }.distinctUntilChanged().collect { s ->
                if (s == ConnStatus.Connected || s == ConnStatus.Disconnected) {
                    _ui.update { it.copy(publicIp = null) }
                    delay(1500)
                    val ip = withContext(Dispatchers.IO) { Net.publicIp() }
                    _ui.update { it.copy(publicIp = ip ?: "Unavailable") }
                }
            }
        }
        refreshServers()
        if (prefs.autoConnect && VpnPermission.granted(app) && _ui.value.selected != null) connect()
    }

    fun dismissMessage() = _ui.update { it.copy(message = null) }

    fun refreshServers() {
        val p = prefs
        if (p.backendUrl.isBlank()) { pingAll(); return }
        _ui.update { it.copy(loading = true) }
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { ApiClient.fetchServers(p.backendUrl, p.accessCode) } }
            r.onSuccess { list -> p.cachedServers = list; _ui.update { it.copy(servers = list, loading = false) } }
                .onFailure { e -> _ui.update { it.copy(loading = false, message = e.message ?: "Could not load servers") } }
            pingAll()
        }
    }

    private fun pingAll() {
        val all = _ui.value.servers + _ui.value.provider
        viewModelScope.launch(Dispatchers.IO) {
            val res = all.map { s -> async { s.id to Net.ping(s.host) } }.awaitAll().toMap()
            _ui.update { it.copy(pings = res) }
        }
    }

    fun select(s: Server): Boolean {
        if (vpn.value.status != ConnStatus.Disconnected && vpn.value.status != ConnStatus.Failed) {
            _ui.update { it.copy(message = "Disconnect before switching server") }
            return false
        }
        if (!s.available) { _ui.update { it.copy(message = "${s.name} is not available") }; return false }
        prefs.lastServerId = s.id
        _ui.update { it.copy(selectedId = s.id) }
        return true
    }

    fun toggleFavorite(id: String) {
        val f = _ui.value.favorites.let { if (id in it) it - id else it + id }
        prefs.favorites = f
        _ui.update { it.copy(favorites = f) }
    }

    fun connect() {
        val s = _ui.value.selected
        if (s == null) { _ui.update { it.copy(message = "Choose a server first") }; return }
        if (s.importedConfig == null && (s.publicKey.isBlank() || s.clientAddress.isBlank())) {
            _ui.update { it.copy(message = "Server is missing its public key or client address") }; return
        }
        val cfg = ConfigBuilder.build(s, prefs.privateKey(), prefs.dnsOverride)
        VpnController.connect(s, cfg, prefs.autoReconnect, prefs.notifications)
        val r = (listOf(s.id) + prefs.recents.filter { it != s.id }).take(10)
        prefs.recents = r
        _ui.update { it.copy(recents = r) }
    }

    fun disconnect() = VpnController.disconnect()

    fun importConfig(name: String, cc: String, city: String, text: String) {
        runCatching { ImportedWireGuardAdapter.parse(name, cc, city, text.trim()) }
            .onSuccess { s ->
                val list = prefs.importedServers + s
                prefs.importedServers = list
                _ui.update { it.copy(provider = list, message = "Imported ${s.name}") }
                pingAll()
            }
            .onFailure { e -> _ui.update { it.copy(message = "Invalid config: ${e.message}") } }
    }

    fun removeImported(id: String) {
        val list = prefs.importedServers.filter { it.id != id }
        prefs.importedServers = list
        _ui.update { it.copy(provider = list) }
    }

    fun setAutoConnect(v: Boolean) { prefs.autoConnect = v; _ui.update { it.copy(autoConnect = v) } }
    fun setAutoReconnect(v: Boolean) { prefs.autoReconnect = v; _ui.update { it.copy(autoReconnect = v) } }
    fun setNotifications(v: Boolean) { prefs.notifications = v; _ui.update { it.copy(notifications = v) } }
    fun setDns(v: String) { prefs.dnsOverride = v; _ui.update { it.copy(dns = v.trim()) } }
    fun setBackend(url: String, code: String) {
        prefs.backendUrl = url; prefs.accessCode = code
        _ui.update { it.copy(backendUrl = url.trim(), accessCode = code.trim()) }
        refreshServers()
    }
}

object VpnPermission {
    fun granted(ctx: android.content.Context) = android.net.VpnService.prepare(ctx) == null
}
