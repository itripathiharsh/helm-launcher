package com.helm.launcher

import android.graphics.Bitmap
import android.graphics.Color
import android.media.session.PlaybackState
import com.helm.launcher.system.NowPlaying
import com.helm.launcher.system.goesOn
import com.helm.launcher.system.look
import com.helm.launcher.system.steady
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A player that keeps saying where it is must not make the screen draw everything again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SongStateTest {
    private fun state(pos: Long, at: Long, kind: Int = PlaybackState.STATE_PLAYING, item: Long = 1, button: String? = null) = PlaybackState.Builder()
        .setState(kind, pos, 1f, at).setActiveQueueItemId(item).apply { if (button != null) addCustomAction(button, button, 7) }.build()

    @Test fun playingOnIsNothingNew() {
        val told = state(10_000, 50_000)
        assertTrue(state(10_500, 50_500).goesOn(told))
        assertTrue("also much later", state(70_300, 110_000).goesOn(told))
        assertFalse("a jump in the song", state(40_000, 51_000).goesOn(told))
        assertFalse("paused", state(11_000, 51_000, PlaybackState.STATE_PAUSED).goesOn(told))
        assertFalse("another song", state(11_000, 51_000, item = 2).goesOn(told))
        assertFalse("a new button", state(11_000, 51_000, button = "like").goesOn(told))
        assertFalse(state(11_000, 51_000).goesOn(null))
        assertFalse("without a time it can't be told", state(11_000, 0).goesOn(state(10_000, 0)))
    }

    @Test fun theSameSongStaysTheSame() {
        val a = NowPlaying(connected = true, pkg = "p", title = "Dreams", playing = true, durationMs = 200_000, positionMs = 10_000, positionAt = 50_000)
        assertEquals(a, a.copy(positionMs = 10_700, positionAt = 50_500).steady(a))
        val jump = a.copy(positionMs = 90_000, positionAt = 50_500)
        assertEquals(jump, jump.steady(a))
        val next = a.copy(title = "Other", positionMs = 10_700, positionAt = 50_500)
        assertEquals(next, next.steady(a))
        val paused = a.copy(playing = false, positionMs = 10_500, positionAt = 50_500)
        assertEquals(paused, paused.steady(a))
    }

    @Test fun aCoverIsKnownByItsPicture() {
        fun cover(c: Int) = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(c) }
        assertEquals(cover(Color.RED).look(), cover(Color.RED).look())
        assertNotEquals(cover(Color.RED).look(), cover(Color.BLUE).look())
    }
}
