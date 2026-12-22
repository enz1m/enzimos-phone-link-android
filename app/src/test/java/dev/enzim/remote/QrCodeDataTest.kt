package dev.enzim.remote

import dev.enzim.remote.pairing.QrCodeData
import org.junit.Assert.*
import org.junit.Test

class QrCodeDataTest {

    @Test
    fun `token too long rejected`() {
        val data = QrCodeData("host", 9470, "a".repeat(513))
        assertNotNull(data.validate())
    }

    @Test
    fun `parse JSON without token returns null`() {
        val json = """{"host":"10.0.0.1"}"""
        assertNull(QrCodeData.parse(json))
    }
}
