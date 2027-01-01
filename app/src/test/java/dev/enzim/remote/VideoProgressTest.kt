package dev.enzim.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoProgressTest {
    @Test fun resumingAnAppIsNotRecoveringVideoUntilAPictureWasShown() {
        val video = VideoProgress()
        assertEquals("Starting video…", video.status("Reconnecting…"))
        assertEquals("Starting video…", video.status("Fitting app to your screen…"))
        video.frameRendered()
        assertEquals("Reconnecting…", video.status("Reconnecting…"))
    }
}
