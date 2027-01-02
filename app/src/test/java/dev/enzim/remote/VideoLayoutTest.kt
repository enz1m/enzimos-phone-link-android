package dev.enzim.remote

import dev.enzim.remote.video.VideoLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoLayoutTest {
    @Test fun fillUsesTheWholeSurfaceAfterEncoderAlignment() {
        val canvas = AppViewport.forSurface(1080, 2108, 3.0)
        assertEquals(2106, canvas.height)
        fun fit(fill: Boolean) = VideoLayout.fitWorkArea(canvas.width, canvas.height,
            canvas.height, 1080, 2108, fill)
        assertEquals(VideoLayout.Size(1080, 2108), fit(true))
        assertEquals(VideoLayout.Size(1080, 2106), fit(false))
    }

    @Test fun appReachesTheLowerEdgeWhenItsHeightIsRoundedDown() {
        val canvas = AppViewport.forSurface(1080, 1902, 2.8125)
        val app = ContentResize(canvas).withinSurface(canvas, 1080, 1902)!!
        assertTrue(app.height < canvas.height)
        val video = VideoLayout.fitWorkArea(canvas.width, canvas.height, app.height, 1080, 1902, true)
        assertTrue(video.height.toLong() * app.height / canvas.height >= 1902)
    }
}
