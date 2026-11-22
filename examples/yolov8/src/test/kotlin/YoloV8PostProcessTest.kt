package io.github.qingshu.ncnn_examples.yolov8

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class YoloV8ImageTest {
    @Test
    fun letterboxPadsLandscapeImageVertically() {
        val image = RgbImage(200, 100, ByteArray(200 * 100 * 3))
        val letterbox = YoloV8Image.letterbox(image, 640, 640)

        assertEquals(3.2f, letterbox.scale, 0.0001f)
        assertEquals(0, letterbox.padX)
        assertEquals(160, letterbox.padY)
        assertEquals(640 * 640 * 3, letterbox.rgb.size)

        assertEquals(0f, letterbox.toSourceX(0f), 0.0001f)
        assertEquals(0f, letterbox.toSourceY(160f), 0.0001f)
        assertEquals(200f, letterbox.toSourceX(640f), 0.0001f)
        assertEquals(100f, letterbox.toSourceY(480f), 0.0001f)
        assertEquals(100f, letterbox.toSourceX(320f), 0.0001f)
        assertEquals(50f, letterbox.toSourceY(320f), 0.0001f)
    }

    @Test
    fun letterboxPadsPortraitImageHorizontally() {
        val image = RgbImage(100, 200, ByteArray(100 * 200 * 3))
        val letterbox = YoloV8Image.letterbox(image, 640, 640)

        assertEquals(3.2f, letterbox.scale, 0.0001f)
        assertEquals(160, letterbox.padX)
        assertEquals(0, letterbox.padY)
        assertEquals(50f, letterbox.toSourceX(320f), 0.0001f)
        assertEquals(100f, letterbox.toSourceY(320f), 0.0001f)
    }

    @Test
    fun letterboxKeepsTheRequestedFillColour() {
        val image = RgbImage(200, 100, ByteArray(200 * 100 * 3) { 0xFF.toByte() })
        val letterbox = YoloV8Image.letterbox(image, 200, 200, fill = 114)

        val topLeft = 0
        assertEquals(114, letterbox.rgb[topLeft].toInt() and 0xFF)
        assertEquals(114, letterbox.rgb[topLeft + 1].toInt() and 0xFF)
        assertEquals(114, letterbox.rgb[topLeft + 2].toInt() and 0xFF)
    }
}

class NonMaxSuppressionTest {
    @Test
    fun keepsTheHighestScoringBox() {
        val best = Detection(0, 0.9f, 0f, 0f, 100f, 100f)
        val overlap = Detection(0, 0.8f, 10f, 10f, 110f, 110f)

        assertEquals(listOf(best), nonMaxSuppression(listOf(overlap, best), 0.45f))
    }

    @Test
    fun keepsOverlapsOfDifferentClasses() {
        val slider = Detection(0, 0.9f, 0f, 0f, 100f, 100f)
        val gap = Detection(4, 0.8f, 10f, 10f, 110f, 110f)

        assertEquals(listOf(slider, gap), nonMaxSuppression(listOf(slider, gap), 0.45f))
    }

    @Test
    fun keepsSeparateBoxesOfTheSameClass() {
        val first = Detection(0, 0.9f, 0f, 0f, 100f, 100f)
        val second = Detection(0, 0.8f, 200f, 200f, 300f, 300f)

        assertEquals(listOf(first, second), nonMaxSuppression(listOf(first, second), 0.45f))
    }

    @Test
    fun returnsDetectionsSortedByConfidence() {
        val low = Detection(0, 0.3f, 0f, 0f, 100f, 100f)
        val high = Detection(1, 0.9f, 200f, 200f, 300f, 300f)

        assertEquals(listOf(high, low), nonMaxSuppression(listOf(low, high), 0.45f))
    }

    @Test
    fun computesIntersectionOverUnion() {
        val first = Detection(0, 1f, 0f, 0f, 100f, 100f)
        val second = Detection(0, 1f, 50f, 50f, 150f, 150f)

        assertEquals(1f, first.iou(first), 0.0001f)
        assertEquals(1f / 7f, first.iou(second), 0.0001f)
        assertTrue(first.iou(Detection(0, 1f, 200f, 200f, 300f, 300f)) == 0f)
    }
}
