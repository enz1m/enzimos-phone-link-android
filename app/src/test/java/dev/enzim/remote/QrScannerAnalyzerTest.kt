package dev.enzim.remote

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import dev.enzim.remote.pairing.QrScannerAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer

class QrScannerAnalyzerTest {
    @Test
    fun `reads a sideways code from a padded camera plane`() {
        val payload = """{"v":2,"name":"Büro","addrs":["192.0.2.10","2001:db8::10"],"token":"${"a1".repeat(32)}"}"""
        val code = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 480, 480, mapOf(com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8"))
        val stride = 704
        val plane = ByteArray(stride * 480 - 64) { 0xe0.toByte() }
        for (y in 0 until 480) for (x in 0 until 480) if (code[479 - y, x]) plane[y * stride + x + 80] = 0x20
        assertEquals(payload, QrScannerAnalyzer.decode(ByteBuffer.wrap(plane), stride, 640, 480))
    }
}
