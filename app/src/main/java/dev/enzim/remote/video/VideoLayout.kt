package dev.enzim.remote.video

import kotlin.math.abs

object VideoLayout {
    data class Size(val width: Int, val height: Int)

    fun fitWorkArea(videoWidth: Int, videoHeight: Int, contentHeight: Int, width: Int, height: Int, fillCanvas: Boolean): Size {
        require(videoWidth > 0 && videoHeight > 0 && contentHeight in 1..videoHeight && width > 0 && height > 0)
        val across = width.toDouble() / videoWidth
        val down = height.toDouble() / contentHeight
        // Aligned sizes can leave a few pixels of the surface uncovered.
        if (fillCanvas && abs(across / down - 1) <= 0.03) {
            return Size(width, ((videoHeight.toLong() * height + contentHeight - 1) / contentHeight).toInt())
        }
        val ratio = minOf(across, down)
        return Size((videoWidth * ratio).toInt().coerceAtLeast(1), (videoHeight * ratio).toInt().coerceAtLeast(1))
    }

    fun fit(videoWidth: Int, videoHeight: Int, width: Int, height: Int, cropBottom: Boolean): Size {
        require(videoWidth > 0 && videoHeight > 0 && width > 0 && height > 0)
        val ratio = if (cropBottom) width.toDouble() / videoWidth
            else minOf(width.toDouble() / videoWidth, height.toDouble() / videoHeight)
        return Size((videoWidth * ratio).toInt().coerceAtLeast(1), (videoHeight * ratio).toInt().coerceAtLeast(1))
    }
}
