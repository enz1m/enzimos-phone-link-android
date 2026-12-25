package dev.enzim.remote

import dev.enzim.remote.signaling.*
import org.junit.Assert.*
import org.junit.Test

class ProtocolTest {

    // device_id validation

    // session_id validation

    // token validation

    // dimension validation

    // scale validation

    // refresh_hz validation

    // Message serialization

    // Message deserialization (host messages)

    @Test
    fun `parse error redacts raw content`() {
        // session_created has required fields (sessionId, width, height) with
        // no defaults. If the JSON omits them, parsing fails. The raw content
        // must not leak into the Unknown.raw field because it could contain
        // sensitive data from adjacent messages or partial tokens.
        val json = """{"type":"session_created","v":1,"device_token":"SUPER_SECRET"}"""
        val msg = parseHostMessage(json)
        assertTrue(msg is HostMessage.Unknown)
        val unknown = msg as HostMessage.Unknown
        assertEquals("parse_error", unknown.type)
        assertFalse(
            "raw field must not contain original JSON",
            unknown.raw.contains("SUPER_SECRET"),
        )
        assertEquals("<parse_error>", unknown.raw)
    }

    // Client → Host: previously untested message serialization

    @Test
    fun `closing an app stays understandable to older computers`() {
        assertFalse(encodeClientMessage(SessionStopMessage(sessionId = "notes")).contains("force"))
        assertTrue(encodeClientMessage(SessionStopMessage(sessionId = "notes", force = true)).contains("\"force\":true"))
    }

    // Host → Client: previously untested message deserialization

    // Cross-protocol JSON fixtures — verify Kotlin can parse JSON as Rust
    // would serialize it (matching exact field names and types)

    // Capabilities serialization
}
