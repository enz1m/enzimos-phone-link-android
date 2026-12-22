package dev.enzim.remote

import org.junit.Assert.*
import org.junit.Test

class ContentResizeTest {
    private val canvas = AppViewport.Size(1078, 2046, 2.75)
    private val keyboard = canvas.copy(height = 1144)

    @Test fun keyboardAndRestoreKeepTheSameCanvas() {
        val fit = ContentResize(canvas)
        fit.update(keyboard)
        assertTrue(fit.cropping)
        val shrink = fit.nextRequest()!!
        assertEquals(1144, shrink.height)
        assertTrue(fit.acknowledge(shrink.serial))
        fit.update(canvas)
        assertFalse(fit.cropping)
        assertEquals(2046, fit.nextRequest()!!.height)
        assertEquals(canvas, fit.canvas)
    }

    @Test fun coalescesRapidKeyboardChangesBehindOneRequest() {
        val fit = ContentResize(canvas)
        fit.update(keyboard)
        val first = fit.nextRequest()!!
        fit.update(canvas.copy(height = 1320))
        fit.update(canvas)
        assertNull(fit.nextRequest())
        assertFalse(fit.acknowledge(first.serial + 1))
        assertEquals(first, fit.pending)
        assertTrue(fit.acknowledge(first.serial))
        val last = fit.nextRequest()!!
        assertEquals(2046, last.height)
        assertTrue(fit.acknowledge(last.serial))
        assertNull(fit.nextRequest())
    }
}
