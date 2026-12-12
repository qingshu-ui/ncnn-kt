package io.github.qingshu.ncnn_examples.yolov8.jvm

import io.github.qingshu.ncnn_examples.yolov8.Detection
import io.github.qingshu.ncnn_examples.yolov8.RgbImage
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class JvmImagesTest {
    @Test
    fun readsAndWritesPngWithoutLosingPixels() {
        val image = RgbImage(
            2,
            2,
            byteArrayOf(
                0xFF.toByte(), 0, 0, 0, 0xFF.toByte(), 0,
                0, 0, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
            ),
        )
        val file = Files.createTempFile("yolov8", ".png")
        try {
            JvmImages.write(image, file)
            val decoded = JvmImages.read(file)
            assertEquals(2, decoded.width)
            assertEquals(2, decoded.height)
            assertContentEquals(image.rgb, decoded.rgb)
        } finally {
            Files.deleteIfExists(file)
        }
    }

    @Test
    fun annotationKeepsTheImageSize() {
        val image = RgbImage(100, 100, ByteArray(100 * 100 * 3))
        val annotated = JvmImages.annotate(image, listOf(Detection(0, 0.9f, 10f, 10f, 50f, 50f))) { "slider" }

        assertEquals(image.width, annotated.width)
        assertEquals(image.height, annotated.height)
    }
}
