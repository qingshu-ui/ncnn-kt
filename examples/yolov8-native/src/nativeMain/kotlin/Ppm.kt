package io.github.qingshu.ncnn_examples.yolov8.native

import io.github.qingshu.ncnn_examples.yolov8.RgbImage
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.posix.SEEK_END
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fseek
import platform.posix.ftell
import platform.posix.fwrite
import platform.posix.rewind

/**
 * A deliberately small PPM (P6) codec.
 *
 * The native demo has no image library dependency: PPM is uncompressed, trivial to parse and
 * supported by every image converter. Applications that need JPEG/PNG on Kotlin/Native can
 * plug stb_image into [decodePpm]'s place without touching the shared detector.
 */
internal object Ppm {
    fun read(imagePath: String): RgbImage = decode(readBytes(imagePath))

    fun write(image: RgbImage, outputPath: String) = writeBytes(outputPath, encode(image))

    fun decode(bytes: ByteArray): RgbImage {
        var index = 0

        fun skipSeparators() {
            while (index < bytes.size) {
                val value = bytes[index].toInt() and 0xFF
                when {
                    value == '#'.code -> {
                        while (index < bytes.size && (bytes[index].toInt() and 0xFF) != '\n'.code) index += 1
                    }

                    value == ' '.code || value == '\n'.code || value == '\r'.code || value == '\t'.code -> index += 1

                    else -> return
                }
            }
        }

        fun nextToken(): String {
            skipSeparators()
            val start = index
            while (index < bytes.size) {
                val value = bytes[index].toInt() and 0xFF
                val separator = value == ' '.code || value == '\n'.code || value == '\r'.code ||
                    value == '\t'.code || value == '#'.code
                if (separator) break
                index += 1
            }
            require(index > start) { "unexpected end of the PPM header" }
            return CharArray(index - start) { offset -> (bytes[start + offset].toInt() and 0xFF).toChar() }.concatToString()
        }

        require(nextToken() == "P6") { "only binary PPM (P6) images are supported" }
        val width = nextToken().toIntOrNull() ?: error("invalid PPM width")
        val height = nextToken().toIntOrNull() ?: error("invalid PPM height")
        val maxValue = nextToken().toIntOrNull() ?: error("invalid PPM maximum value")
        require(width > 0 && height > 0) { "PPM size must be positive" }
        require(maxValue == 255) { "only 8-bit PPM images are supported, got max value $maxValue" }

        // The specification allows exactly one whitespace byte after the maximum value.
        require(index < bytes.size) { "truncated PPM header" }
        index += 1

        val expected = width * height * 3
        require(bytes.size - index >= expected) {
            "PPM holds ${bytes.size - index} pixel bytes, expected $expected"
        }
        return RgbImage(width, height, bytes.copyOfRange(index, index + expected))
    }

    fun encode(image: RgbImage): ByteArray {
        val header = "P6\n${image.width} ${image.height}\n255\n"
        val headerBytes = ByteArray(header.length) { index -> header[index].code.toByte() }
        val output = ByteArray(headerBytes.size + image.rgb.size)
        headerBytes.copyInto(output)
        image.rgb.copyInto(output, headerBytes.size)
        return output
    }
}

@OptIn(ExperimentalForeignApi::class)
internal fun readBytes(path: String): ByteArray {
    val file = fopen(path, "rb") ?: error("cannot open $path")
    try {
        check(fseek(file, 0, SEEK_END) == 0) { "cannot seek in $path" }
        val size = ftell(file)
        require(size >= 0) { "cannot determine the size of $path" }
        rewind(file)
        val bytes = ByteArray(size.toInt())
        if (bytes.isNotEmpty()) {
            bytes.usePinned { pinned ->
                val read = fread(pinned.addressOf(0), 1uL, bytes.size.toULong(), file)
                require(read.toLong() == bytes.size.toLong()) { "cannot read $path" }
            }
        }
        return bytes
    } finally {
        fclose(file)
    }
}

@OptIn(ExperimentalForeignApi::class)
internal fun writeBytes(path: String, bytes: ByteArray) {
    require(bytes.isNotEmpty()) { "refusing to write an empty file" }
    val file = fopen(path, "wb") ?: error("cannot open $path for writing")
    try {
        bytes.usePinned { pinned ->
            val written = fwrite(pinned.addressOf(0), 1uL, bytes.size.toULong(), file)
            require(written.toLong() == bytes.size.toLong()) { "cannot write $path" }
        }
    } finally {
        fclose(file)
    }
}
