package io.github.qingshu.ncnn_examples.yolov8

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

/** Greedy, class-wise non-maximum suppression. */
fun nonMaxSuppression(candidates: List<Detection>, iouThreshold: Float): List<Detection> {
    require(iouThreshold in 0f..1f) { "iouThreshold must be in 0..1" }
    val kept = ArrayList<Detection>()
    candidates.groupBy { it.classId }.values.forEach { classCandidates ->
        classCandidates.sortedByDescending { it.confidence }.forEach { candidate ->
            val overlaps = kept.any { it.classId == candidate.classId && it.iou(candidate) > iouThreshold }
            if (!overlaps) kept += candidate
        }
    }
    return kept.sortedByDescending { it.confidence }
}

/** Intersection over union of two detections. */
fun Detection.iou(other: Detection): Float {
    val intersectionWidth = minOf(right, other.right) - maxOf(left, other.left)
    val intersectionHeight = minOf(bottom, other.bottom) - maxOf(top, other.top)
    if (intersectionWidth <= 0f || intersectionHeight <= 0f) return 0f
    val intersection = intersectionWidth * intersectionHeight
    val union = area + other.area - intersection
    return if (union <= 0f) 0f else intersection / union
}
