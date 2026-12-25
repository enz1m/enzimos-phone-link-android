package dev.enzim.remote

import org.junit.Assert.*
import org.junit.Test

class SessionErrorRecoveryTest {
    private fun action(reason: String, established: Boolean = true, desktop: Boolean = true,
                       response: String = "active") = SessionErrorRecovery.action(
        "active", response, reason, established, desktop)

    @Test fun aLostSharedSourceRequiresANewHomeSelection() {
        listOf("session not found", "No such file or directory (os error 2)")
            .forEach { assertEquals(SessionErrorRecovery.Action.END_DESKTOP, action(it)) }
    }

    @Test fun thePrivateSessionFallbackIsRetained() {
        assertEquals(SessionErrorRecovery.Action.RECREATE_PRIVATE, action("SESSION NOT FOUND", desktop = false))
    }

    @Test fun anAppClosedOnTheComputerStaysClosed() {
        assertEquals(SessionErrorRecovery.Action.CLOSED,
            action("stopped sessions cannot be resumed; create a session with a new id", desktop = false))
    }

    @Test fun conflictsResumeRatherThanCreate() {
        for (desktop in listOf(false, true)) {
            assertEquals(SessionErrorRecovery.Action.RESUME, action("Session already exists", desktop = desktop))
        }
    }
}
