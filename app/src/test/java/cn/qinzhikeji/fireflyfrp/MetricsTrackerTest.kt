package cn.qinzhikeji.fireflyfrp

import cn.qinzhikeji.fireflyfrp.metrics.MetricsTracker
import org.junit.Assert.assertEquals
import org.junit.Test

class MetricsTrackerTest {
    @Test
    fun firstSampleSetsBaseline() {
        val tracker = MetricsTracker()
        tracker.sample(1000, 1_000_000_000L)
        assertEquals(0L, tracker.sessionUsedBytes)
        assertEquals(0L, tracker.bandwidthBps)
    }

    @Test
    fun computesBandwidthAndSessionUsage() {
        val tracker = MetricsTracker()
        tracker.sample(1000, 1_000_000_000L)
        tracker.sample(3048, 2_000_000_000L)
        assertEquals(2048L, tracker.sessionUsedBytes)
        assertEquals(2048L, tracker.bandwidthBps)
        tracker.reset()
        assertEquals(0L, tracker.sessionUsedBytes)
    }

    @Test
    fun formatsBytesAndRates() {
        assertEquals("0 B", MetricsTracker.formatBytes(0))
        assertEquals("1.00 KB", MetricsTracker.formatBytes(1024))
        assertEquals("0 B/s", MetricsTracker.formatRate(0))
        assertEquals("1.5 KB/s", MetricsTracker.formatRate(1536))
    }
}
