package dev.enzim.remote.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import android.os.Looper

@RunWith(RobolectricTestRunner::class)
class GamepadTest {
    @Test fun buttonsAreSentReliablyAndSticksCoalesced() {
        val sent = mutableListOf<Pair<String, Boolean>>()
        val hub = GamepadHub { json, critical -> sent += json to critical; true }
        hub.update("pad", GamepadState(buttons = GamepadButtons.B))
        assertEquals(1, sent.size)
        assertTrue(sent[0].second)
        hub.update("pad", GamepadState(buttons = GamepadButtons.B, lx = 0.2f))
        hub.update("pad", GamepadState(buttons = GamepadButtons.B, lx = 0.4f))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20))
        // Only the latest stick position is sent, best effort.
        assertEquals(2, sent.size)
        assertTrue(sent[1].first.contains("\"lx\":0.400"))
        assertEquals(false, sent[1].second)
    }

    @Test fun droppedStickUpdatesAreRetried() {
        var accept = false
        val sent = mutableListOf<String>()
        val hub = GamepadHub { json, critical -> if (critical || accept) { sent += json; true } else false }
        hub.update("pad", GamepadState(lx = 1f))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20))
        assertTrue(sent.isEmpty())
        accept = true
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20))
        assertEquals(1, sent.size)
    }
}
