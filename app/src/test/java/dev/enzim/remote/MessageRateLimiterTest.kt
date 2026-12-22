package dev.enzim.remote

import dev.enzim.remote.input.MessageRateLimiter
import org.junit.Assert.*
import org.junit.Test

class MessageRateLimiterTest {

    @Test
    fun `critical messages pass even at zero tokens`() {
        val limiter = MessageRateLimiter(maxTokens = 0, refillPerSecond = 0)
        assertTrue(limiter.tryAcquire(MessageRateLimiter.Priority.CRITICAL))
    }
}
