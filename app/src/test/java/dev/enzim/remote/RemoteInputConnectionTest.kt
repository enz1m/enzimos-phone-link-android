package dev.enzim.remote

import android.app.Application
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import org.robolectric.RuntimeEnvironment
import dev.enzim.remote.input.ControlMessageSerializer
import dev.enzim.remote.input.RemoteInputConnection
import dev.enzim.remote.video.StreamSurfaceView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28, 35])
class RemoteInputConnectionTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val sent = mutableListOf<String>()
    private fun connection() = RemoteInputConnection(View(context), sent::add)
    private fun text(value: String) = ControlMessageSerializer.text(value)
    private fun key(code: Int, down: Boolean) = ControlMessageSerializer.key(code, down)

    @Test fun repeatedIdenticalTapsAreNotDeduplicated() {
        val c = connection()
        repeat(5) { c.commitText("a", 1) }
        assertEquals(List(5) { text("a") }, sent)
        assertEquals("", c.getTextBeforeCursor(100, 0).toString())
    }

    @Test fun compositionIsSentOnceAsItChanges() {
        val c = connection()
        listOf("h", "he", "hello").forEach { c.setComposingText(it, 1) }
        assertEquals("hello", c.getTextBeforeCursor(20, 0).toString())
        c.commitText("hello", 1)
        c.finishComposingText()
        assertEquals(listOf(text("h"), text("e"), text("llo")), sent)
    }

    @Test fun correctionReplacesOnlyTheChangedEnd() {
        val c = connection()
        c.setComposingText("hte", 1)
        c.commitText("he ", 1)
        assertEquals(listOf(text("hte"), key(14, true), key(14, false), key(14, true), key(14, false), text("e ")), sent)
    }

    @Test fun deletingBeforeTheUnfinishedWordKeepsTheWord() {
        val c = connection()
        c.setComposingText("ab", 1)
        sent.clear()
        c.deleteSurroundingText(1, 0)
        assertEquals(List(3) { listOf(key(14, true), key(14, false)) }.flatten() + text("ab"), sent)
    }

    @Test fun convertedTextIsSentOnlyWhenFinished() {
        val c = connection()
        listOf("\uff4b", "\u304b", "\u304b\uff4e").forEach { c.setComposingText(it, 1) }
        assertTrue(sent.isEmpty())
        c.commitText("\u6f22", 1)
        assertEquals(listOf(text("\u6f22")), sent)
    }

    @Test fun closeKeepsWhatWasTypedAndRejectsLateImeCalls() {
        val c = connection()
        c.setComposingText("draft", 1)
        c.closeConnection()
        assertFalse(c.commitText("stale", 1))
        assertFalse(c.setComposingText("stale", 1))
        assertFalse(c.finishComposingText())
        assertFalse(c.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A)))
        assertFalse(c.deleteSurroundingText(1, 0))
        assertEquals(listOf(text("draft")), sent)
    }

    @Test fun keyboardMayGoOnUsingAnEarlierConnection() {
        val view = StreamSurfaceView(context)
        view.onTextMessage = sent::add
        val first = view.onCreateInputConnection(EditorInfo())
        view.onCreateInputConnection(EditorInfo())
        first.commitText("word", 1)
        assertEquals(listOf(text("word")), sent)
    }
}
