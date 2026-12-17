package cn.qinzhikeji.fireflyfrp.metrics

import java.util.Locale
import kotlin.math.roundToLong

/** 根据全部隧道的累计流量采样计算实时带宽和本次（服务启动以来）使用流量。 */
class MetricsTracker {
    private var baselineTotal: Long? = null
    private var lastTotal: Long = 0L
    private var lastSampleNs: Long = 0L
    private var smoothedBps: Double = 0.0

    var sessionUsedBytes: Long = 0L
        private set
    var bandwidthBps: Long = 0L
        private set

    fun reset() {
        baselineTotal = null
        lastTotal = 0L
        lastSampleNs = 0L
        smoothedBps = 0.0
        sessionUsedBytes = 0L
        bandwidthBps = 0L
    }

    fun sample(totalBytes: Long, nowNs: Long = System.nanoTime()) {
        val base = baselineTotal
        if (base == null) {
            baselineTotal = totalBytes
            lastTotal = totalBytes
            lastSampleNs = nowNs
            sessionUsedBytes = 0L
            bandwidthBps = 0L
            return
        }
        if (totalBytes < lastTotal) {
            // 服务端计数回绕/重置
            baselineTotal = (totalBytes - sessionUsedBytes).coerceAtLeast(0L)
        }
        val dt = (nowNs - lastSampleNs) / 1_000_000_000.0
        val delta = (totalBytes - lastTotal).coerceAtLeast(0L)
        if (dt > 0.05) {
            val raw = delta / dt
            smoothedBps = if (smoothedBps == 0.0) raw else smoothedBps * 0.5 + raw * 0.5
            bandwidthBps = smoothedBps.roundToLong().coerceAtLeast(0L)
        }
        lastTotal = totalBytes
        lastSampleNs = nowNs
        sessionUsedBytes = (totalBytes - (baselineTotal ?: totalBytes)).coerceAtLeast(0L)
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes <= 0) return "0 B"
            val units = arrayOf("B", "KB", "MB", "GB", "TB", "PB")
            var value = bytes.toDouble()
            var unit = 0
            while (value >= 1024 && unit < units.size - 1) {
                value /= 1024
                unit++
            }
            return if (unit == 0) "$bytes B" else String.format(Locale.US, "%.2f %s", value, units[unit])
        }

        fun formatRate(bytesPerSecond: Long): String {
            if (bytesPerSecond <= 0) return "0 B/s"
            val units = arrayOf("B/s", "KB/s", "MB/s", "GB/s")
            var value = bytesPerSecond.toDouble()
            var unit = 0
            while (value >= 1024 && unit < units.size - 1) {
                value /= 1024
                unit++
            }
            return if (unit == 0) "$bytesPerSecond B/s" else String.format(Locale.US, "%.1f %s", value, units[unit])
        }

        /** 灵动岛 shortCriticalText 用，尽量简短。 */
        fun formatRateShort(bytesPerSecond: Long): String {
            if (bytesPerSecond <= 0) return "0B/s"
            val units = arrayOf("B/s", "KB/s", "MB/s", "GB/s")
            var value = bytesPerSecond.toDouble()
            var unit = 0
            while (value >= 1024 && unit < units.size - 1) {
                value /= 1024
                unit++
            }
            return if (unit == 0) "$bytesPerSecond B/s" else String.format(Locale.US, "%.1f%s", value, units[unit])
        }
    }
}
