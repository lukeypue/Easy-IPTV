package com.easyiptv.player

/** Checks requested foreground live playback, including BUFFERING with isPlaying=false.
 * Position or forward-buffer growth earns time; an intentional pause is ineligible. */
internal class LiveProgressMonitor {
    private var session=Long.MIN_VALUE
    private var position=-1L
    private var peakBuffer=-1L
    private var progressAt=-1L
    private var lastRecovery=Long.MIN_VALUE
    private var recoveries=0
    private var healthySince=-1L

    @JvmOverloads
    fun sample(nowMs: Long, generation: Long, eligible: Boolean, positionMs: Long, bufferMs: Long,
               stalledAfterMs: Long = 20_000L): Boolean {
        if(session!=generation) {
            session=generation; recoveries=0; lastRecovery=Long.MIN_VALUE
            progressAt=-1L; position=-1L; peakBuffer=-1L; healthySince=-1L
        }
        if(!eligible) { progressAt=-1L; position=-1L; peakBuffer=-1L; healthySince=-1L; return false }
        val advancing=positionMs>position && position>=0
        // Small estimates can oscillate around an empty reserve. While the clock
        // is stopped, only a new high-water mark indicates forward loading.
        if (positionMs != position) peakBuffer = -1L
        if(progressAt<0 || advancing || bufferMs>peakBuffer || positionMs<position) {
            progressAt=nowMs
            if(advancing) {
                if(healthySince<0) healthySince=nowMs
                if(nowMs-healthySince>=60_000) recoveries=0
            } else healthySince=-1L
        } else healthySince=-1L
        position=positionMs; peakBuffer=maxOf(peakBuffer, bufferMs)
        if(nowMs-progressAt<stalledAfterMs || recoveries>=2 ||
            (lastRecovery!=Long.MIN_VALUE && nowMs-lastRecovery<30_000)) return false
        recoveries++; lastRecovery=nowMs; progressAt=nowMs
        return true
    }
}
