package com.easyiptv.player

/** Tracks distinct playing -> buffering transitions, including refills between watchdog ticks. */
internal class LiveRebufferMonitor {
    private var firstPlay = -1L
    private var playing = false
    private var older = -1L
    private var newer = -1L
    private var lastRefresh = -1L
    var refreshCount = 0
        private set

    fun clearObservation() {
        firstPlay = -1L
        playing = false
        older = -1L
        newer = -1L
    }

    fun playing(now: Long) {
        if (firstPlay < 0) firstPlay = now
        playing = true
    }

    fun buffering(now: Long): Boolean {
        if (!playing) return false
        playing = false
        if (now - firstPlay < 120_000L) return false
        if (lastRefresh >= 0 && now - lastRefresh < 600_000L) return false
        val repeated = older >= 0 && now - older <= 120_000L
        older = newer
        newer = now
        return repeated
    }

    fun refreshed(now: Long) {
        clearObservation()
        lastRefresh = now
        refreshCount++
    }
}
