package cn.qinzhikeji.fireflyfrp.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.annotation.RequiresApi
import cn.qinzhikeji.fireflyfrp.MainActivity
import cn.qinzhikeji.fireflyfrp.R
import cn.qinzhikeji.fireflyfrp.engine.AppState
import cn.qinzhikeji.fireflyfrp.metrics.MetricsTracker
import cn.qinzhikeji.fireflyfrp.service.TunnelService

/** 常驻前台通知与 Android 16+ 灵动岛（Live Updates / promoted ongoing）通知构建。 */
object TunnelNotifications {
    const val CHANNEL_ID = "tunnel_running"
    const val NOTIFICATION_ID = 1001
    const val ACTION_STOP_ALL = "cn.qinzhikeji.fireflyfrp.action.STOP_ALL"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "隧道运行状态",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "显示运行中的隧道、剩余流量、本次流量与实时带宽"
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun isLiveUpdatesSupported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 36) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.canPostPromotedNotifications()
    }

    fun build(context: Context, state: AppState): Notification {
        ensureChannel(context)
        val runningCount = state.tunnels.count { it.localRunning }
        val title = if (runningCount > 0) "$runningCount 条隧道运行中" else "隧道运行中"
        val text = "剩余 ${MetricsTracker.formatBytes(state.remainingBytes)} / 总计 ${
            MetricsTracker.formatBytes(state.quotaBytes)
        }，本次 ${MetricsTracker.formatBytes(state.sessionUsedBytes)}，实时 ${
            MetricsTracker.formatRate(state.bandwidthBps)
        }"

        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, TunnelService::class.java).setAction(ACTION_STOP_ALL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tunnel)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(contentIntent)
            .addAction(Notification.Action.Builder(null, "停止所有隧道", stopIntent).build())

        if (state.liveUpdatesSupported && state.dynamicIslandEnabled && Build.VERSION.SDK_INT >= 36) {
            applyLiveUpdates(builder, state, text)
        }
        return builder.build()
    }

    @RequiresApi(36)
    private fun applyLiveUpdates(
        builder: Notification.Builder,
        state: AppState,
        bigText: String,
    ) {
        val style = Notification.ProgressStyle()
        if (state.quotaBytes > 0) {
            val progress = ((state.usedBytes * 100) / state.quotaBytes).toInt().coerceIn(0, 100)
            style.setProgress(progress).setStyledByProgress(true)
        } else {
            style.setProgressIndeterminate(true).setStyledByProgress(false)
        }
        builder
            .setStyle(style)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(MetricsTracker.formatRateShort(state.bandwidthBps))
            .setContentText(bigText)
    }

    fun update(context: Context, state: AppState) {
        try {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.notify(NOTIFICATION_ID, build(context, state))
        } catch (_: Exception) {
            // 通知更新失败不影响隧道
        }
    }
}
