package com.easyiptv.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveRebufferMonitorTest {
    private val monitor = LiveRebufferMonitor()

    @Test fun briefRefillsAfterAnHourEscapeClockWatchdogButTriggerRefresh() {
        val progress = LiveProgressMonitor()
        monitor.playing(0)
        var position = 0L
        val interruptions = listOf(3_600_000L, 3_632_000L, 3_680_000L)
        for (now in 0L..interruptions.last() step 2_000L) {
            val stalled = now in interruptions
            if (stalled) {
                assertEquals(now == interruptions.last(), monitor.buffering(now))
            } else {
                if (now - 2_000L in interruptions) monitor.playing(now)
                position += 2_000L
            }
            assertFalse(progress.sample(now, 1L, true, position, if (stalled) 0L else 8000L, 4000L))
        }
    }

    @Test fun noScheduledRefreshOnHealthyChannel() {
        monitor.playing(0)
        assertFalse(monitor.buffering(7_200_000))
        assertEquals(0, monitor.refreshCount)
    }

    @Test fun startupAndDuplicateBufferingEventsDoNotCount() {
        for (t in 0L..110_000L step 10_000L) {
            monitor.playing(t)
            assertFalse(monitor.buffering(t + 500))
        }
        monitor.playing(115_000)
        repeat(10) { assertFalse(monitor.buffering(130_000L + it)) }
    }

    @Test fun slidingWindowExpiresOldInterruptions() {
        monitor.playing(0)
        for (t in listOf(150_000L, 250_000L, 271_000L)) {
            assertFalse(monitor.buffering(t))
            monitor.playing(t + 500)
        }
        assertTrue(monitor.buffering(280_000))
    }

    @Test fun pauseOrSourceChangeDiscardsHistory() {
        monitor.playing(0)
        assertFalse(monitor.buffering(180_000))
        monitor.playing(181_000)
        assertFalse(monitor.buffering(190_000))
        monitor.clearObservation()
        monitor.playing(192_000)
        assertFalse(monitor.buffering(200_000))
    }

    @Test fun internalRetriesPreserveCooldownAndRequireThreeNewStalls() {
        monitor.refreshed(200_000)
        monitor.clearObservation()
        monitor.playing(201_000)
        for (t in 400_000L..820_000L step 10_000L) {
            assertEquals(t == 820_000L, monitor.buffering(t))
            monitor.playing(t + 500)
        }
        assertEquals(1, monitor.refreshCount)
    }
}
