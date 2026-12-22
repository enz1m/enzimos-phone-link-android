package dev.enzim.remote

import dev.enzim.remote.webrtc.ReceiverStatsTracker
import org.junit.Assert.*
import org.junit.Test

class ReceiverStatsTrackerTest {
    private fun sample(time: Long, received: Long, lost: Long = 0, id: String = "video") =
        ReceiverStatsTracker.Sample(id, time, received, lost, received, received * 1000, received * .002, received * .005, received)

    @Test fun reconnectAndCounterResetsNeedNewBaseline() {
        val tracker = ReceiverStatsTracker()
        tracker.update(sample(1000, 100))
        assertNull(tracker.update(sample(2000, 5)))
        assertNull(tracker.update(sample(3000, 20, id = "new-video")))
        tracker.reset()
        assertNull(tracker.update(sample(4000, 30)))
    }
}
