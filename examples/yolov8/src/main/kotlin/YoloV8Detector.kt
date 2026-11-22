package io.github.qingshu.ncnn_examples.yolov8

import io.github.qingshu.ncnn_core.Mat
import io.github.qingshu.ncnn_core.Net
import io.github.qingshu.ncnn_core.PixelFormat
import java.nio.file.Files
import java.nio.file.Path

/**
 * One detected object.
 *
 * Coordinates are pixels in the source image, with the origin at the top-left corner.
 */
data class Detection(
    val classId: Int,
    val confidence: Float,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left

    val height: Float get() = bottom - top

    val area: Float get() = width * height
}

/**
 * Runs a YOLOv8 model exported for ncnn on a single image.
 *
 * The model is expected to come from `yolo export model=yolov8s.pt format=ncnn imgsz=640`: a
 * square RGB input in `0..1` and a single output tensor `[anchors, 4 + classes]` that already
 * contains decoded `cx, cy, w, h` boxes in input pixels followed by sigmoid class scores.
 *
 * The detector owns a [Net] and is not thread-safe. Close it when finished.
 */
class YoloV8Detector private constructor(
    private val net: Net,
    val inputWidth: Int,
    val inputHeight: Int,
) : AutoCloseable {
    private val inputName: String = net.inputNames.first()
    private val outputName: String = net.outputNames.first()

    private var detectedClassCount: Int = 0

    /** Number of classes in the model, available after the first [detect] call. */
    val classCount: Int get() = detectedClassCount

    /**
     * Runs inference on [image] and returns the surviving detections sorted by confidence.
     *
     * Boxes are already decoded to pixels by this kind of ncnn export and are mapped back to
     * the source image through the letterbox transform.
     */
    fun detect(
        image: RgbImage,
        confidenceThreshold: Float = DEFAULT_CONFIDENCE,
        iouThreshold: Float = DEFAULT_IOU,
    ): List<Detection> {
        require(confidenceThreshold in 0f..1f) { "confidenceThreshold must be in 0..1" }
        require(iouThreshold in 0f..1f) { "iouThreshold must be in 0..1" }

        val input = YoloV8Image.letterbox(image, inputWidth, inputHeight)
        val output = runInference(input)
        val candidates = decode(output, input, confidenceThreshold)
        return nonMaxSuppression(candidates, iouThreshold)
    }

    private fun runInference(input: Letterbox): RawOutput {
        net.createExtractor().use { extractor ->
            Mat.fromPixels(input.rgb, PixelFormat.RGB, inputWidth, inputHeight).use { mat ->
                // ncnn's from_pixels yields 0..255 values; YOLOv8 expects RGB in 0..1.
                mat.substractMeanNormalize(null, NORMALIZE)
                extractor.input(inputName, mat)
                extractor.extract(outputName).use { raw -> return RawOutput.from(raw) }
            }
        }
    }

    private fun decode(
        output: RawOutput,
        letterbox: Letterbox,
        confidenceThreshold: Float,
    ): List<Detection> {
        require(output.channels >= 5) {
            "YOLOv8 output has ${output.channels} channels, expected 4 box values plus at least 1 class"
        }
        val classCount = output.channels - 4
        detectedClassCount = classCount
        val sourceWidth = letterbox.sourceWidth.toFloat()
        val sourceHeight = letterbox.sourceHeight.toFloat()
        val detections = ArrayList<Detection>()

        for (anchor in 0 until output.anchors) {
            var bestClass = -1
            var bestScore = 0f
            for (classId in 0 until classCount) {
                val score = output.value(4 + classId, anchor)
                if (score > bestScore) {
                    bestScore = score
                    bestClass = classId
                }
            }
            if (bestClass < 0 || bestScore < confidenceThreshold) continue

            val centerX = output.value(0, anchor)
            val centerY = output.value(1, anchor)
            val boxWidth = output.value(2, anchor)
            val boxHeight = output.value(3, anchor)
            if (boxWidth <= 0f || boxHeight <= 0f) continue

            val left = letterbox.toSourceX(centerX - boxWidth / 2f).coerceIn(0f, sourceWidth)
            val top = letterbox.toSourceY(centerY - boxHeight / 2f).coerceIn(0f, sourceHeight)
            val right = letterbox.toSourceX(centerX + boxWidth / 2f).coerceIn(0f, sourceWidth)
            val bottom = letterbox.toSourceY(centerY + boxHeight / 2f).coerceIn(0f, sourceHeight)
            if (right - left < MIN_BOX_SIZE || bottom - top < MIN_BOX_SIZE) continue

            detections += Detection(bestClass, bestScore, left, top, right, bottom)
        }
        return detections
    }

    override fun close() = net.close()

    companion object {
        const val DEFAULT_INPUT_SIZE: Int = 640
        const val DEFAULT_CONFIDENCE: Float = 0.25f
        const val DEFAULT_IOU: Float = 0.45f

        private const val MIN_BOX_SIZE: Float = 1f
        private val NORMALIZE = floatArrayOf(1f / 255f, 1f / 255f, 1f / 255f)

        /**
         * Loads a YOLOv8 ncnn export.
         *
         * @param numThreads inference threads; `0` keeps ncnn's default.
         */
        fun load(
            paramPath: Path,
            modelPath: Path,
            inputWidth: Int = DEFAULT_INPUT_SIZE,
            inputHeight: Int = DEFAULT_INPUT_SIZE,
            numThreads: Int = 0,
        ): YoloV8Detector {
            require(Files.isRegularFile(paramPath)) { "model param file not found: $paramPath" }
            require(Files.isRegularFile(modelPath)) { "model weights file not found: $modelPath" }
            require(inputWidth > 0 && inputHeight > 0) { "input size must be positive" }
            require(numThreads >= 0) { "numThreads must not be negative" }

            val net = Net.create()
            try {
                if (numThreads > 0) net.numThreads = numThreads
                net.loadParam(paramPath.toString())
                net.loadModel(modelPath.toString())
                return YoloV8Detector(net, inputWidth, inputHeight)
            } catch (throwable: Throwable) {
                net.close()
                throw throwable
            }
        }
    }
}

/**
 * The YOLOv8 ncnn export concatenates the four box values and the class scores on the channel
 * axis, so the tensor is `[anchors, 4 + classes]`. Some exports transpose it to
 * `[4 + classes, anchors]`; both layouts are accepted.
 */
private class RawOutput(
    val anchors: Int,
    val channels: Int,
    private val values: FloatArray,
    private val anchorMajor: Boolean,
) {
    fun value(channel: Int, anchor: Int): Float = if (anchorMajor) {
        values[anchor * channels + channel]
    } else {
        values[channel * anchors + anchor]
    }

    companion object {
        fun from(mat: Mat): RawOutput {
            val floats = if (mat.elementSize == 4 && mat.elementPack == 1) {
                mat.readFloats()
            } else {
                mat.convertPacking(1).use { it.readFloats() }
            }
            val (anchors, channels, anchorMajor) = when {
                mat.dims == 3 -> Triple(mat.w * mat.h, mat.c, false)

                mat.dims == 2 && mat.w > mat.h -> Triple(mat.w, mat.h, false)

                mat.dims == 2 -> Triple(mat.h, mat.w, true)

                else -> error(
                    "unsupported YOLOv8 output tensor: dims=${mat.dims}, w=${mat.w}, h=${mat.h}, c=${mat.c}",
                )
            }
            require(channels in 5..1024) { "unexpected YOLOv8 output channel count: $channels" }
            require(floats.size == anchors * channels) {
                "output holds ${floats.size} values, expected ${anchors * channels}"
            }
            return RawOutput(anchors, channels, floats, anchorMajor)
        }
    }
}

/** Greedy, class-wise non-maximum suppression. */
internal fun nonMaxSuppression(candidates: List<Detection>, iouThreshold: Float): List<Detection> {
    val kept = ArrayList<Detection>()
    candidates.groupBy { it.classId }.values.forEach { classCandidates ->
        classCandidates.sortedByDescending { it.confidence }.forEach { candidate ->
            val overlaps = kept.any { it.classId == candidate.classId && it.iou(candidate) > iouThreshold }
            if (!overlaps) kept += candidate
        }
    }
    return kept.sortedByDescending { it.confidence }
}

internal fun Detection.iou(other: Detection): Float {
    val intersectionWidth = minOf(right, other.right) - maxOf(left, other.left)
    val intersectionHeight = minOf(bottom, other.bottom) - maxOf(top, other.top)
    if (intersectionWidth <= 0f || intersectionHeight <= 0f) return 0f
    val intersection = intersectionWidth * intersectionHeight
    val union = area + other.area - intersection
    return if (union <= 0f) 0f else intersection / union
}
