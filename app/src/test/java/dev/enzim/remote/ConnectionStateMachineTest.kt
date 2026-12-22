package dev.enzim.remote

import org.junit.Assert.*
import org.junit.Test

class ConnectionStateMachineTest {

    private fun sm() = ConnectionStateMachine()

    @Test
    fun `callback can re-enter transition without deadlock`() {
        // Verify that the onStateChanged callback is invoked outside the lock
        // so that calling transition() from within the callback does not deadlock.
        val sm = ConnectionStateMachine()
        var callbackCount = 0
        sm.onStateChanged = { _, newState ->
            callbackCount++
            if (newState == ConnectionStateMachine.State.CONNECTING) {
                // Re-entrant: transition to AUTHENTICATING from within the callback.
                sm.transition(ConnectionStateMachine.Event.WEBSOCKET_OPEN)
            }
        }
        sm.transition(ConnectionStateMachine.Event.CONNECT)
        // The first transition (DISCONNECTED→CONNECTING) fires the callback
        // which triggers a second transition (CONNECTING→AUTHENTICATING).
        assertEquals(2, callbackCount)
        assertEquals(ConnectionStateMachine.State.AUTHENTICATING, sm.state)
    }
}
