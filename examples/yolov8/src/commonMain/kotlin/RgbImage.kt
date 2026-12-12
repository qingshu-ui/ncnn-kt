package io.github.qingshu.ncnn_examples.yolov8

import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/** The fill value Ultralytics uses for letterbox padding. */
const val LETTERBOX_FILL: Int = 114

/** An 8-bit RGB image with three bytes per pixel, stored row by row. */
class RgbImage(
    val width: Int,
    val height: Int,
    val rgb: ByteArray,
) {
    init {
        require(width > 0 && height > 0) { "image size must be positive, got ${width}x$height" }
        require(rgb.size == width * height * 3) {
            "expected ${width * height * 3} RGB bytes for ${width}x$height, got ${rgb.size}"
        }
    }
}

/**
 * A letterboxed copy of an image: it is scaled to fit the network input without changing its
 * aspect ratio and the remaining area is filled with [LETTERBOX_FILL] (or the requested colour).
 */
class Letterbox(
    val sourceWidth: Int,
    val sourceHeight: Int,
    val width: Int,
    val height: Int,
    val scale: Float,
    val padX: Int,
    val padY: Int,
    val rgb: ByteArray,
) {
    /** Converts an x coordinate from the letterboxed image back to the source image. */
    fun toSourceX(x: Float): Float = (x - padX) / scale

    /** Converts a y coordinate from the letterboxed image back to the source image. */
    fun toSourceY(y: Float): Float = (y - padY) / scale
}

/**
 * Scales [image] to fit [width] x [height] with bilinear interpolation, without changing its
 * aspect ratio, and fills the padding with [fill].
 */
fun letterbox(
    image: RgbImage,
    width: Int,
    height: Int,
    fill: Int = LETTERBOX_FILL,
): Letterbox {
    require(width > 0 && height > 0) { "target size must be positive, got ${width}x$height" }
    require(fill in 0..255) { "fill must be in 0..255, got $fill" }

    val scale = min(width.toFloat() / image.width, height.toFloat() / image.height)
    val scaledWidth = (image.width * scale).roundToInt().coerceIn(1, width)
    val scaledHeight = (image.height * scale).roundToInt().coerceIn(1, height)
    val padX = (width - scaledWidth) / 2
    val padY = (height - scaledHeight) / 2

    val output = ByteArray(width * height * 3) { fill.toByte() }
    val source = image.rgb
    val sourceWidth = image.width
    val sourceHeight = image.height
    for (targetY in 0 until scaledHeight) {
        val sourceY = (targetY + 0.5f) * sourceHeight / scaledHeight - 0.5f
        val floorY = floor(sourceY).toInt()
        val y0 = floorY.coerceIn(0, sourceHeight - 1)
        val y1 = (floorY + 1).coerceIn(0, sourceHeight - 1)
        val fractionY = sourceY - floorY
        for (targetX in 0 until scaledWidth) {
            val sourceX = (targetX + 0.5f) * sourceWidth / scaledWidth - 0.5f
            val floorX = floor(sourceX).toInt()
            val x0 = floorX.coerceIn(0, sourceWidth - 1)
            val x1 = (floorX + 1).coerceIn(0, sourceWidth - 1)
            val fractionX = sourceX - floorX

            val outputIndex = ((targetY + padY) * width + targetX + padX) * 3
            val topLeft = (y0 * sourceWidth + x0) * 3
            val topRight = (y0 * sourceWidth + x1) * 3
            val bottomLeft = (y1 * sourceWidth + x0) * 3
            val bottomRight = (y1 * sourceWidth + x1) * 3
            for (channel in 0..2) {
                val top = sample(source[topLeft + channel], source[topRight + channel], fractionX)
                val bottom = sample(source[bottomLeft + channel], source[bottomRight + channel], fractionX)
                output[outputIndex + channel] = lerp(top, bottom, fractionY).roundToInt().coerceIn(0, 255).toByte()
            }
        }
    }

    return Letterbox(
        sourceWidth = sourceWidth,
        sourceHeight = sourceHeight,
        width = width,
        height = height,
        scale = scale,
        padX = padX,
        padY = padY,
        rgb = output,
    )
}

private fun sample(from: Byte, to: Byte, fraction: Float): Float {
    val start = from.toInt() and 0xFF
    val end = to.toInt() and 0xFF
    return start + (end - start) * fraction
}

private fun lerp(from: Float, to: Float, fraction: Float): Float = from + (to - from) * fraction
