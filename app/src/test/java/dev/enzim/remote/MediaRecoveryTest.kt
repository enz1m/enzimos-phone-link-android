package dev.enzim.remote

import org.junit.Assert.*
import org.junit.Test

class MediaRecoveryTest {
    @Test fun successfulConnectionOrManualRetryStartsNewBudget() {
        val recovery = MediaRecovery()
        repeat(8) { recovery.nextDelayMs() }
        recovery.reset()
        assertEquals(1000L, recovery.nextDelayMs())
    }
}
