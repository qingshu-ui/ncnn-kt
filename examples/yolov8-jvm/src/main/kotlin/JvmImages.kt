package io.github.qingshu.ncnn_examples.yolov8.jvm

import io.github.qingshu.ncnn_examples.yolov8.Detection
import io.github.qingshu.ncnn_examples.yolov8.RgbImage
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.math.roundToInt

/** Image loading, annotation and saving for the JVM demo, backed by ImageIO and AWT. */
internal object JvmImages {
    private val PALETTE = arrayOf(
        Color(0xE5, 0x39, 0x35),
        Color(0x43, 0xA0, 0x47),
        Color(0x1E, 0x88, 0xE5),
        Color(0xFB, 0x8C, 0x00),
        Color(0x8E, 0x24, 0xAA),
        Color(0x00, 0xAC, 0xC1),
        Color(0xE9, 0x1E, 0x63),
        Color(0x6D, 0x4C, 0x41),
    )

    /** Reads an image into interleaved RGB bytes. */
    fun read(path: Path): RgbImage {
        require(Files.isRegularFile(path)) { "image not found: $path" }
        val source = ImageIO.read(path.toFile()) ?: error("unsupported image format: $path")
        val buffered = BufferedImage(source.width, source.height, BufferedImage.TYPE_INT_RGB)
        val graphics = buffered.createGraphics()
        try {
            graphics.drawImage(source, 0, 0, null)
        } finally {
            graphics.dispose()
        }
        return buffered.toRgbImage()
    }

    /** Writes an image; the format is taken from the file extension. */
    fun write(image: RgbImage, path: Path) {
        val extension = path.fileName.toString().substringAfterLast('.', "")
        require(extension.isNotEmpty()) { "output path needs a file extension: $path" }
        val format = if (extension.equals("jpg", ignoreCase = true)) "jpeg" else extension.lowercase()
        path.toAbsolutePath().parent?.let { Files.createDirectories(it) }
        check(ImageIO.write(image.toBufferedImage(), format, path.toFile())) {
            "no ImageIO writer for format '$format'"
        }
    }

    /** Draws boxes and labels on a copy of [image]. */
    fun annotate(
        image: RgbImage,
        detections: List<Detection>,
        labelOf: (Detection) -> String,
    ): RgbImage {
        val buffered = image.toBufferedImage()
        val graphics = buffered.createGraphics()
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            graphics.stroke = BasicStroke(2f)
            graphics.font = Font(Font.SANS_SERIF, Font.BOLD, 14)
            val metrics = graphics.fontMetrics
            detections.forEach { detection ->
                val left = detection.left.roundToInt()
                val top = detection.top.roundToInt()
                val right = detection.right.roundToInt()
                val bottom = detection.bottom.roundToInt()
                val color = PALETTE[detection.classId.mod(PALETTE.size)]

                graphics.color = color
                graphics.drawRect(left, top, right - left, bottom - top)

                val text = labelOf(detection)
                val textWidth = metrics.stringWidth(text)
                val baseline = if (top - metrics.ascent - 6 >= 0) top - 6 else top + metrics.ascent + 4
                graphics.fillRect(left, baseline - metrics.ascent - 4, textWidth + 8, metrics.ascent + 6)
                graphics.color = Color.WHITE
                graphics.drawString(text, left + 4, baseline)
            }
        } finally {
            graphics.dispose()
        }
        return buffered.toRgbImage()
    }
}

private fun BufferedImage.toRgbImage(): RgbImage {
    val pixels = IntArray(width * height)
    getRGB(0, 0, width, height, pixels, 0, width)
    val rgb = ByteArray(pixels.size * 3)
    pixels.forEachIndexed { index, pixel ->
        rgb[index * 3] = (pixel shr 16).toByte()
        rgb[index * 3 + 1] = (pixel shr 8).toByte()
        rgb[index * 3 + 2] = pixel.toByte()
    }
    return RgbImage(width, height, rgb)
}

private fun RgbImage.toBufferedImage(): BufferedImage {
    val pixels = IntArray(width * height)
    pixels.indices.forEach { index ->
        val red = rgb[index * 3].toInt() and 0xFF
        val green = rgb[index * 3 + 1].toInt() and 0xFF
        val blue = rgb[index * 3 + 2].toInt() and 0xFF
        pixels[index] = (red shl 16) or (green shl 8) or blue
    }
    val buffered = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
    buffered.setRGB(0, 0, width, height, pixels, 0, width)
    return buffered
}
