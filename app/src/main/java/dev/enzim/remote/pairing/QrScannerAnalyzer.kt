package dev.enzim.remote.pairing

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.nio.ByteBuffer

/** Decodes QR codes on the analysis thread, one frame at a time. */
class QrScannerAnalyzer(
    /** Whether frames should currently be decoded. */
    private val isActive: () -> Boolean = { true },
    /** Called on the analysis thread with each decoded QR payload. */
    private val onDetected: (String) -> Unit,
) : ImageAnalysis.Analyzer {
    @Volatile
    private var isClosed = false

    override fun analyze(image: ImageProxy) = image.use {
        if (isClosed || !isActive()) return@use
        val luminance = image.planes[0]
        decode(luminance.buffer, luminance.rowStride, image.width, image.height)?.let(onDetected)
    }

    fun close() {
        isClosed = true
    }

    companion object {
        private val HINTS = mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.TRY_HARDER to true,
        )

        /** The QR payload in a plane of 8-bit luminance, in any orientation. */
        fun decode(luminance: ByteBuffer, rowStride: Int, width: Int, height: Int): String? {
            // The last row of a camera plane can end before its stride does.
            val data = ByteArray(rowStride * height)
            luminance.rewind()
            luminance.get(data, 0, minOf(data.size, luminance.remaining()))
            val source = PlanarYUVLuminanceSource(data, rowStride, height, 0, 0, width, height, false)
            return read(source) ?: read(source.invert())
        }

        private fun read(source: LuminanceSource): String? = try {
            QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), HINTS).text.ifEmpty { null }
        } catch (_: ReaderException) {
            null
        }
    }
}
