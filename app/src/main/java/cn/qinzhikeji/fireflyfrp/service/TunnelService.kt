package cn.qinzhikeji.fireflyfrp.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import cn.qinzhikeji.fireflyfrp.engine.TunnelEngine
import cn.qinzhikeji.fireflyfrp.notify.TunnelNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** 前台服务：保证有隧道运行时进程存活，持续更新常驻通知 / 灵动岛。 */
class TunnelService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collector: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var stopping = false

    @Volatile
    private var restoring = false

    override fun onCreate() {
        super.onCreate()
        TunnelNotifications.ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == TunnelNotifications.ACTION_STOP_ALL) {
            scope.launch { TunnelEngine.stopAllTunnels() }
            return START_NOT_STICKY
        }
        val initialState = TunnelEngine.state.value
        try {
            startForeground(
                TunnelNotifications.NOTIFICATION_ID,
                TunnelNotifications.build(this, initialState),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        TunnelEngine.onServiceStarted()
        if (initialState.anyRunning) acquireWakeLock()

        if (collector == null) {
            collector = scope.launch {
                TunnelEngine.state.collect { state ->
                    TunnelNotifications.update(this@TunnelService, state)
                    if (state.anyRunning) acquireWakeLock() else releaseWakeLock()
                    if (!restoring && state.initialized && !state.anyRunning) {
                        stopSelfSafely()
                    }
                }
            }
        }
        if (intent == null) {
            // START_STICKY 进程重建：恢复会话并重启上次运行的隧道
            restoring = true
            scope.launch {
                try {
                    TunnelEngine.onServiceRestarted()
                } finally {
                    restoring = false
                    if (!TunnelEngine.state.value.anyRunning) stopSelfSafely()
                }
            }
        }
        return START_STICKY
    }

    private fun stopSelfSafely() {
        if (stopping) return
        stopping = true
        releaseWakeLock()
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        stopSelf()
    }

    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(POWER_SERVICE) as? PowerManager ?: return
            if (wakeLock == null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FireflyFrp:TunnelService").apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld != true) wakeLock?.acquire()
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        collector?.cancel()
        collector = null
        releaseWakeLock()
        wakeLock = null
        TunnelEngine.onServiceStopped()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, TunnelService::class.java))
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, TunnelService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
