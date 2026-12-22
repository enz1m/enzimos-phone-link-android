package dev.enzim.remote

import dev.enzim.remote.webrtc.SdpHelper
import org.junit.Assert.*
import org.junit.Test

class SdpHelperTest {

    private val SAMPLE_SDP = """
        v=0
        o=- 0 0 IN IP4 0.0.0.0
        s=-
        t=0 0
        m=video 9 UDP/TLS/RTP/SAVPF 96 97
        a=rtpmap:96 H264/90000
        a=rtpmap:97 VP8/90000
        a=ice-ufrag:secret123
        a=ice-pwd:verysecretpassword
        a=fingerprint:sha-256 AA:BB:CC:DD
        a=candidate:1 1 UDP 2130706431 192.168.1.100 12345 typ host
        m=application 9 UDP/DTLS/SCTP webrtc-datachannel
    """.trimIndent()

    @Test
    fun `redact removes addresses credentials and fingerprints`() {
        val redacted = SdpHelper.redact(SAMPLE_SDP)
        listOf("192.168.1.100", "secret123", "verysecretpassword", "AA:BB:CC:DD").forEach { assertFalse(redacted.contains(it)) }
        listOf("[REDACTED-IP]", "a=ice-ufrag:[REDACTED]", "a=ice-pwd:[REDACTED]", "a=fingerprint:[REDACTED]")
            .forEach { assertTrue(redacted.contains(it)) }
    }
}
