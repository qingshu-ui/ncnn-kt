package io.github.qingshu.ncnn_examples.yolov8.native

import io.github.qingshu.ncnn_examples.yolov8.RgbImage
import kotlin.math.roundToInt

private val PALETTE = intArrayOf(
    0xE53935,
    0x43A047,
    0x1E88E5,
    0xFB8C00,
    0x8E24AA,
    0x00ACC1,
    0xE91E63,
    0x6D4C41,
)

internal fun classColor(classId: Int): Int = PALETTE[classId.mod(PALETTE.size)]

/** Draws a rectangle outline with [thickness] pixels. */
internal fun RgbImage.drawBox(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    color: Int,
    thickness: Int = 2,
) {
    val x1 = left.roundToInt().coerceIn(0, width - 1)
    val y1 = top.roundToInt().coerceIn(0, height - 1)
    val x2 = right.roundToInt().coerceIn(0, width - 1)
    val y2 = bottom.roundToInt().coerceIn(0, height - 1)
    if (x2 <= x1 || y2 <= y1) return

    fillRect(x1, y1, x2, (y1 + thickness - 1).coerceAtMost(y2), color)
    fillRect(x1, (y2 - thickness + 1).coerceAtLeast(y1), x2, y2, color)
    fillRect(x1, y1, (x1 + thickness - 1).coerceAtMost(x2), y2, color)
    fillRect((x2 - thickness + 1).coerceAtLeast(x1), y1, x2, y2, color)
}

private fun RgbImage.fillRect(left: Int, top: Int, right: Int, bottom: Int, color: Int) {
    for (y in top..bottom) {
        for (x in left..right) {
            setPixel(x, y, color)
        }
    }
}

private fun RgbImage.setPixel(x: Int, y: Int, color: Int) {
    if (x !in 0 until width || y !in 0 until height) return
    val index = (y * width + x) * 3
    rgb[index] = (color shr 16).toByte()
    rgb[index + 1] = (color shr 8).toByte()
    rgb[index + 2] = color.toByte()
}
