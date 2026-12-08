package com.mkmodz.vpn.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.mkmodz.vpn.MainActivity
import com.mkmodz.vpn.R
import com.mkmodz.vpn.data.ConnStatus
import com.mkmodz.vpn.util.formatSpeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class VpnForegroundService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISCONNECT) {
            VpnController.disconnect()
            stopSelf()
            return START_NOT_STICKY
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "VPN status", NotificationManager.IMPORTANCE_LOW)
        )
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, ID, build(), type)
        scope.launch {
            VpnController.state.collect {
                getSystemService(NotificationManager::class.java).notify(ID, build())
            }
        }
        return START_NOT_STICKY
    }

    private fun build(): Notification {
        val s = VpnController.state.value
        val text = when (s.status) {
            ConnStatus.Connected -> "Connected to ${s.server?.name ?: "server"} · ↓ ${formatSpeed(s.rxSpeed)}"
            ConnStatus.Connecting -> "Connecting…"
            ConnStatus.Reconnecting -> "Reconnecting…"
            ConnStatus.Failed -> "Connection failed"
            ConnStatus.Disconnected -> "Disconnected"
        }
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 0, Intent(this, VpnForegroundService::class.java).setAction(ACTION_DISCONNECT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_vpn).setContentTitle("MKMODZ VPN").setContentText(text)
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open)
            .addAction(0, "Disconnect", stop).build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_DISCONNECT = "com.mkmodz.vpn.DISCONNECT"
        private const val CHANNEL = "vpn_status"
        private const val ID = 1
    }
}
