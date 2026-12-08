package com.mkmodz.vpn.vpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mkmodz.vpn.R
import com.mkmodz.vpn.data.ConnStatus
import com.mkmodz.vpn.data.Server
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.BufferedReader
import java.io.StringReader

/**
 * Owns the WireGuard tunnel (official wireguard-android GoBackend, which runs inside the
 * library's own VpnService) and exposes real connection state and byte counters.
 */
object VpnController {
    data class State(
        val status: ConnStatus = ConnStatus.Disconnected,
        val server: Server? = null,
        val since: Long = 0,
        val rxTotal: Long = 0,
        val txTotal: Long = 0,
        val rxSpeed: Long = 0,
        val txSpeed: Long = 0,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var ctx: Context? = null
    private var backend: GoBackend? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var monitor: Job? = null
    private var starter: Job? = null
    private var recovery: Job? = null

    @Volatile private var wanted = false
    private var configText = ""
    private var autoReconnect = true
    private var alerts = true

    private val tunnel = object : Tunnel {
        override fun getName() = "mkmodz0"
        override fun onStateChange(newState: Tunnel.State) {}
    }

    @Synchronized
    fun init(context: Context) {
        if (ctx != null) return
        ctx = context.applicationContext
        backend = GoBackend(ctx!!)
        val cm = ctx!!.getSystemService(ConnectivityManager::class.java)
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                // Network came back (Wi-Fi <-> mobile, airplane mode off): retry if we gave up.
                if (wanted && autoReconnect && _state.value.status == ConnStatus.Failed) recover("Network restored")
            }
        })
    }

    fun connect(server: Server, config: String, autoReconnect: Boolean, alerts: Boolean) {
        val s = _state.value.status
        if (s == ConnStatus.Connected || s == ConnStatus.Connecting || s == ConnStatus.Reconnecting) return
        recovery?.cancel()
        wanted = true
        configText = config
        this.autoReconnect = autoReconnect
        this.alerts = alerts
        _state.value = State(ConnStatus.Connecting, server)
        ctx?.let { ContextCompat.startForegroundService(it, Intent(it, VpnForegroundService::class.java)) }
        starter?.cancel()
        starter = scope.launch {
            if (bringUp()) startMonitor() else shutTunnel()
        }
    }

    fun disconnect() {
        wanted = false
        recovery?.cancel(); monitor?.cancel(); starter?.cancel()
        _state.value = State()
        scope.launch { shutTunnel() }
        ctx?.let { it.stopService(Intent(it, VpnForegroundService::class.java)) }
    }

    private suspend fun bringUp(): Boolean = mutex.withLock {
        try {
            val cfg = Config.parse(BufferedReader(StringReader(configText)))
            backend!!.setState(tunnel, Tunnel.State.UP, cfg)
            _state.update {
                it.copy(status = ConnStatus.Connected, since = System.currentTimeMillis(),
                    rxTotal = 0, txTotal = 0, rxSpeed = 0, txSpeed = 0, error = null)
            }
            true
        } catch (e: Exception) {
            _state.update { it.copy(status = ConnStatus.Failed, error = e.message ?: e.javaClass.simpleName) }
            false
        }
    }

    private suspend fun shutTunnel() = mutex.withLock {
        runCatching { backend?.setState(tunnel, Tunnel.State.DOWN, null) }
    }

    private fun startMonitor() {
        monitor?.cancel()
        monitor = scope.launch {
            var prevRx = 0L; var prevTx = 0L
            while (isActive) {
                delay(1000)
                val st = _state.value
                if (st.status != ConnStatus.Connected) continue
                val stats = runCatching { backend!!.getStatistics(tunnel) }.getOrNull() ?: continue
                val rx = stats.totalRx(); val tx = stats.totalTx()
                _state.update {
                    it.copy(rxTotal = rx, txTotal = tx,
                        rxSpeed = (rx - prevRx).coerceAtLeast(0), txSpeed = (tx - prevTx).coerceAtLeast(0))
                }
                prevRx = rx; prevTx = tx
                // Nothing ever came back from the server: handshake is failing.
                if (rx == 0L && System.currentTimeMillis() - st.since > 25_000) {
                    recover("No response from server")
                }
            }
        }
    }

    private fun recover(reason: String) {
        if (!wanted) return
        if (!autoReconnect) { fail(reason); return }
        if (recovery?.isActive == true) return
        recovery = scope.launch {
            _state.update { it.copy(status = ConnStatus.Reconnecting, error = reason, rxSpeed = 0, txSpeed = 0) }
            var attempt = 0
            while (wanted && attempt < 4) {
                attempt++
                shutTunnel()
                delay(2000L * attempt)
                if (!wanted) return@launch
                if (bringUp()) { startMonitor(); return@launch }
                _state.update { it.copy(status = ConnStatus.Reconnecting) }
            }
            if (wanted) fail(reason)
        }
    }

    private fun fail(reason: String) {
        monitor?.cancel()
        scope.launch { shutTunnel() }
        _state.update { it.copy(status = ConnStatus.Failed, error = reason, rxSpeed = 0, txSpeed = 0) }
        postAlert("Connection failed", reason)
    }

    private fun postAlert(title: String, text: String) {
        val c = ctx ?: return
        if (!alerts) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("alerts", "Connection alerts", NotificationManager.IMPORTANCE_HIGH)
        )
        nm.notify(2, NotificationCompat.Builder(c, "alerts")
            .setSmallIcon(R.drawable.ic_stat_vpn).setContentTitle(title).setContentText(text)
            .setAutoCancel(true).build())
    }
}
