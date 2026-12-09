package com.easyiptv.player

import android.content.Context
import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.ListenerSet
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@androidx.annotation.OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[28])
class PlaybackRetrySessionTest {
    private val ctx=ApplicationProvider.getApplicationContext<Context>()
    private val prefs=ctx.getSharedPreferences("retry-session",Context.MODE_PRIVATE)
    private fun open(name:String)=Playback.open(ctx,prefs,listOf(Playable(name,"http://127.0.0.1:9/$name.mp4",false)),0,null,false)
    @Test fun cleanLiveDisconnectConsumesTheSameBudgetAsErrors() {
        try {
            val p = Playback.open(ctx, prefs, listOf(Playable("Live", "http://127.0.0.1:9/live.ts", true)), 0, null, false)
            val retries = Playback.javaClass.getDeclaredField("retriesP").apply { isAccessible = true }
            val field = p.javaClass.getDeclaredField("listeners").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            val listeners = field.get(p) as ListenerSet<Player.Listener>
            retries.setInt(Playback, 5)
            fun ended() = listeners.sendEvent(Player.EVENT_PLAYBACK_STATE_CHANGED) {
                it.onPlaybackStateChanged(Player.STATE_ENDED)
            }
            ended()
            assertEquals("A clean disconnect must count as a recovery attempt", 6, retries.getInt(Playback))
            assertFalse(Playback.streamDeadC.value)
            ended()
            assertTrue("Repeated clean disconnects must offer Try Again", Playback.streamDeadC.value)
        } finally { Playback.releaseAll() }
    }

    @Test fun interruptedRawLiveReopensOnlyAfterPlaybackAdvanced() {
        prefs.edit().clear().putBoolean("live_smooth", true).commit()
        val uri = "http://127.0.0.1:9/live.ts"
        try {
            val player = Playback.open(ctx, prefs, listOf(Playable("Live", uri, true)), 0, null, false)
            val advanced = Playback.javaClass.getDeclaredField("directPlaybackAdvanced").apply { isAccessible = true }
            advanced.setBoolean(Playback, true)
            val recover = Playback.javaClass.getDeclaredMethod("recoverSmoothLive",
                androidx.media3.exoplayer.ExoPlayer::class.java, Boolean::class.javaPrimitiveType).apply { isAccessible = true }
            recover.invoke(Playback, player, false)
            assertFalse(Playback.streamDeadC.value)
            assertFalse(advanced.getBoolean(Playback))
            assertEquals(uri, player.currentMediaItem?.localConfiguration?.uri.toString())
            assertTrue(player.playWhenReady)
        } finally { Playback.releaseAll() }
    }

    @Test fun alternatePlaylistOnlyAppliesToThisXtreamAccountsOwnLiveIds() {
        val url = "https://example.org/live/user/pass/42.ts"
        prefs.edit().clear().putString("playlists",
            """[{"type":"xtream","host":"https://example.org","user":"user","pass":"pass"}]""").commit()
        assertEquals("https://example.org/live/user/pass/42.m3u8", alternativeLivePlaylist(prefs, url))
        assertNull(alternativeLivePlaylist(prefs, url + "?token=abc"))
        assertNull(alternativeLivePlaylist(prefs, url.replace("user", "other")))
        prefs.edit().putBoolean("live_smooth", true).commit()
        assertNull(alternativeLivePlaylist(prefs, url))
    }

    @Test fun smoothDoesNotReopenAFiniteFeedAfterPlayback() {
        prefs.edit().putBoolean("live_smooth", true).commit()
        try {
            val p = Playback.open(ctx, prefs, listOf(Playable("Live", "http://127.0.0.1:9/live.ts", true)), 0, null, false)
            val field = p.javaClass.getDeclaredField("listeners").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            val listeners = field.get(p) as ListenerSet<Player.Listener>
            listeners.sendEvent(Player.EVENT_PLAYBACK_STATE_CHANGED) { it.onPlaybackStateChanged(Player.STATE_READY) }
            listeners.sendEvent(Player.EVENT_PLAYBACK_STATE_CHANGED) { it.onPlaybackStateChanged(Player.STATE_ENDED) }
            assertTrue("Smooth must offer Try again when the source cannot prove it can advance", Playback.streamDeadC.value)
        } finally { Playback.releaseAll() }
    }

    @Test fun smoothDoesNotRetuneAnEmptyFeedAtStartup() {
        prefs.edit().putBoolean("live_smooth", true).commit()
        try {
            val p = Playback.open(ctx, prefs, listOf(Playable("Live", "http://127.0.0.1:9/live.ts", true)), 0, null, false)
            val field = p.javaClass.getDeclaredField("listeners").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            val listeners = field.get(p) as ListenerSet<Player.Listener>
            listeners.sendEvent(Player.EVENT_PLAYBACK_STATE_CHANGED) { it.onPlaybackStateChanged(Player.STATE_ENDED) }
            assertTrue("A source that ended while tuning must not loop in Smooth", Playback.streamDeadC.value)
            Playback.suspendForBackground()
            Playback.resumeFromBackground()
            assertTrue("Returning to the app must keep Smooth waiting for Try again", Playback.streamDeadC.value)
        } finally { Playback.releaseAll() }
    }

    @Test fun browserCompatibilityRetryPreservesPause() {
        for(code in listOf(403,406)) try {
            val p=open("blocked$code")
            p.pause()
            val field=p.javaClass.getDeclaredField("listeners").apply {isAccessible=true}
            @Suppress("UNCHECKED_CAST")
            val listeners=field.get(p) as ListenerSet<Player.Listener>
            val denied=androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException(
                code,"Denied",null,emptyMap(),androidx.media3.datasource.DataSpec(android.net.Uri.parse("http://127.0.0.1:9/blocked.mp4")),byteArrayOf())
            listeners.sendEvent(Player.EVENT_PLAYER_ERROR) {
                it.onPlayerError(PlaybackException("fixture",denied,PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
            }
            assertFalse("Browser-UA recovery must preserve Pause for HTTP $code",p.playWhenReady)
        } finally {Playback.releaseAll()}
    }
    @Test fun newMovieGetsItsOwnRetryBudget() {
        try {
            open("A")
            val retries=Playback.javaClass.getDeclaredField("retriesP").apply {isAccessible=true}
            retries.setInt(Playback,6)
            open("B")
            assertEquals("Selecting a different movie must not inherit exhausted retries",0,retries.getInt(Playback))
        } finally {Playback.releaseAll()}
    }
    @Test fun retryMustRespectPauseWithinTheSameMovie() {
        try {
            val p=open("A")
            val retries=Playback.javaClass.getDeclaredField("retriesP").apply {isAccessible=true}
            retries.setInt(Playback,0)
            val field=p.javaClass.getDeclaredField("listeners").apply {isAccessible=true}
            @Suppress("UNCHECKED_CAST")
            val listeners=field.get(p) as ListenerSet<Player.Listener>
            listeners.sendEvent(Player.EVENT_PLAYER_ERROR) {
                it.onPlayerError(PlaybackException("fixture",null,PlaybackException.ERROR_CODE_IO_UNSPECIFIED))
            }
            assertEquals("Fixture must schedule a retry",1,retries.getInt(Playback))
            p.pause()
            shadowOf(Looper.getMainLooper()).idleFor(1500,TimeUnit.MILLISECONDS)
            assertFalse("Retry must respect an explicit Pause",p.playWhenReady)
        } finally {Playback.releaseAll()}
    }
    @Test fun oldMovieErrorCannotResumeTheNewMovieAfterTheViewerPausesIt() {
        try {
            val p=open("A")
            val retries=Playback.javaClass.getDeclaredField("retriesP").apply {isAccessible=true}
            retries.setInt(Playback,0)
            val field=p.javaClass.getDeclaredField("listeners").apply {isAccessible=true}
            @Suppress("UNCHECKED_CAST")
            val listeners=field.get(p) as ListenerSet<Player.Listener>
            listeners.sendEvent(Player.EVENT_PLAYER_ERROR) {
                it.onPlayerError(PlaybackException("fixture",null,PlaybackException.ERROR_CODE_IO_UNSPECIFIED))
            }
            assertEquals("Fixture must schedule a retry",1,retries.getInt(Playback))
            open("B").pause()
            p.stop()
            shadowOf(Looper.getMainLooper()).idleFor(1500,TimeUnit.MILLISECONDS)
            assertFalse("A stale error retry must not undo Pause on B",p.playWhenReady)
            assertEquals("A stale error must not prepare the stopped replacement",Player.STATE_IDLE,p.playbackState)
        } finally {Playback.releaseAll()}
    }
}
