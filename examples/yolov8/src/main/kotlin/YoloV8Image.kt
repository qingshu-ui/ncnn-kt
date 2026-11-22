package io.github.qingshu.ncnn_examples.yolov8

import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.math.min
import kotlin.math.roundToInt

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
 * aspect ratio and the remaining area is filled with [fill].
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

/** Image loading, letterboxing, annotation and saving for the example. */
object YoloV8Image {
    /** The gray value used by the Ultralytics preprocessing pipeline. */
    const val PADDING_VALUE: Int = 114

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

    /**
     * Scales [image] to fit [width] x [height] without changing its aspect ratio, fills the rest
     * with [PADDING_VALUE] and returns the resulting network input.
     */
    fun letterbox(
        image: RgbImage,
        width: Int,
        height: Int,
        fill: Int = PADDING_VALUE,
    ): Letterbox {
        require(width > 0 && height > 0) { "target size must be positive, got ${width}x$height" }
        val scale = min(width.toFloat() / image.width, height.toFloat() / image.height)
        val scaledWidth = (image.width * scale).roundToInt().coerceIn(1, width)
        val scaledHeight = (image.height * scale).roundToInt().coerceIn(1, height)
        val padX = (width - scaledWidth) / 2
        val padY = (height - scaledHeight) / 2

        val canvas = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val graphics = canvas.createGraphics()
        try {
            graphics.color = Color(fill, fill, fill)
            graphics.fillRect(0, 0, width, height)
            graphics.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR,
            )
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            graphics.drawImage(image.toBufferedImage(), padX, padY, scaledWidth, scaledHeight, null)
        } finally {
            graphics.dispose()
        }
        return Letterbox(
            sourceWidth = image.width,
            sourceHeight = image.height,
            width = width,
            height = height,
            scale = scale,
            padX = padX,
            padY = padY,
            rgb = canvas.toRgbImage().rgb,
        )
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
