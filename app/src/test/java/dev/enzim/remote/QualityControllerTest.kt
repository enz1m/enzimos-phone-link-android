package dev.enzim.remote

import dev.enzim.remote.video.QualityController
import org.junit.Assert.*
import org.junit.Test

class QualityControllerTest {

    private val sentMessages = mutableListOf<String>()

    private fun createController(
        maxBitrate: Int = 5000,
        minBitrate: Int = 200,
    ) = QualityController(
        maxBitrateKbps = maxBitrate,
        minBitrateKbps = minBitrate,
    ) { msg -> sentMessages.add(msg) }

    // Tier classification

    // Bitrate adjustments

    // Edge cases

    @Test
    fun `consecutive FAIR calls only reduce once`() {
        val controller = createController(maxBitrate = 4000)
        controller.update(packetLossRate = 0.03, rttMs = 50)
        val firstReduction = controller.getCurrentBitrateKbps()
        sentMessages.clear()
        // Second FAIR call should not reduce further (already at fair level)
        controller.update(packetLossRate = 0.03, rttMs = 50)
        assertEquals(firstReduction, controller.getCurrentBitrateKbps())
    }
}
