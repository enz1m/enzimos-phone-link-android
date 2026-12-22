package dev.enzim.remote

import android.app.Application
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import android.view.MotionEvent
import dev.enzim.remote.video.VideoCornerMask
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28])
@LooperMode(LooperMode.Mode.PAUSED)
class StreamChromeTest {
    private fun context(fontScale: Float = 1f): ContextThemeWrapper {
        val app = RuntimeEnvironment.getApplication()
        val config = Configuration(app.resources.configuration).apply { this.fontScale = fontScale }
        return ContextThemeWrapper(app.createConfigurationContext(config), R.style.Theme_Enzremote_Stream)
    }

    @Test fun maskOnlyConsumesTouchesInTheInvisibleTopCorners() {
        val mask = VideoCornerMask(context()).apply { layout(0, 0, 200, 400) }
        val corner = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 1f, 1f, 0)
        val center = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 100f, 10f, 0)
        assertTrue(mask.onTouchEvent(corner))
        assertFalse(mask.onTouchEvent(center))
        assertTrue(VideoCornerMask.containsVideoPoint(1f, 399f, 200f, 400f, 20f))
        assertTrue(VideoCornerMask.containsVideoPoint(20f, 0f, 200f, 400f, 20f))
        assertFalse(VideoCornerMask.containsVideoPoint(199f, 1f, 200f, 400f, 20f))
        corner.recycle(); center.recycle()
    }
}
