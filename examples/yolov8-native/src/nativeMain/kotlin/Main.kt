package io.github.qingshu.ncnn_examples.yolov8.native

import io.github.qingshu.ncnn_examples.yolov8.Detection
import io.github.qingshu.ncnn_examples.yolov8.YoloV8Detector
import io.github.qingshu.ncnn_examples.yolov8.demoLabels
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.system.exitProcess
import kotlin.time.TimeSource

private const val USAGE = """
Usage: yolov8-native [options]

Runs a YOLOv8 object detection model exported for ncnn on a single PPM (P6) image.
The native demo has no image library dependency; PPM keeps the build free of C graphics code.

Options:
  --param <file>       ncnn .param file (default: tmp/slider_yolov8s.ncnn.param)
  --model <file>       ncnn .bin file (default: tmp/slider_yolov8s.ncnn.bin)
  --image <file>       input PPM image (default: tmp/20240824163140.ppm)
  --output <file>      annotated PPM image (default: <image>_yolov8.ppm)
  --labels <file>      class names, one per line (default: built-in demo labels)
  --conf <0..1>        confidence threshold (default: 0.25)
  --iou <0..1>         NMS IoU threshold (default: 0.45)
  --threads <n>        inference threads, 0 for the ncnn default (default: 0)
  --input-size <n>     square network input size (default: 640)
  -h, --help           show this help
"""

fun main(args: Array<String>) {
    val options = try {
        Options.parse(args)
    } catch (error: IllegalArgumentException) {
        println("error: ${error.message}")
        println(USAGE)
        exitProcess(2)
    }
    if (options.help) {
        println(USAGE)
        return
    }
    options.run()
}

private class Options(
    val param: String,
    val model: String,
    val image: String,
    val output: String,
    val labels: List<String>,
    val confidence: Float,
    val iou: Float,
    val threads: Int,
    val inputSize: Int,
    val help: Boolean,
) {
    fun run() {
        val image = Ppm.read(this.image)
        println("image: ${this.image} (${image.width}x${image.height})")

        val loadStart = TimeSource.Monotonic.markNow()
        val detector = YoloV8Detector.load(param, model, inputSize, inputSize, threads)
        val loadMillis = loadStart.elapsedNow().inWholeMilliseconds
        detector.use {
            val inferenceStart = TimeSource.Monotonic.markNow()
            val detections = it.detect(image, confidence, iou)
            val inferenceMillis = inferenceStart.elapsedNow().inWholeMilliseconds

            println("model: loaded in $loadMillis ms, input ${inputSize}x$inputSize, ${it.classCount} classes")
            println("inference: $inferenceMillis ms, detections: ${detections.size}")
            detections.forEachIndexed { index, detection ->
                println(
                    "${(index + 1).toString().padStart(2)}. ${labelOf(detection).padEnd(16)} " +
                        "${twoDecimals(detection.confidence).padStart(5)}  " +
                        "x=${oneDecimal(detection.left).padStart(7)} " +
                        "y=${oneDecimal(detection.top).padStart(7)} " +
                        "w=${oneDecimal(detection.width).padStart(7)} " +
                        "h=${oneDecimal(detection.height).padStart(7)}",
                )
            }
            if (detections.isEmpty()) {
                println("no detections above confidence ${twoDecimals(confidence)}, try --conf 0.1")
            }

            detections.forEach { detection ->
                image.drawBox(
                    left = detection.left,
                    top = detection.top,
                    right = detection.right,
                    bottom = detection.bottom,
                    color = classColor(detection.classId),
                )
            }
            Ppm.write(image, output)
            println("wrote $output")
            println("note: the native demo draws boxes only; class names are printed above.")
        }
    }

    private fun labelOf(detection: Detection): String = labels.getOrElse(detection.classId) { "class_${detection.classId}" }

    companion object {
        private const val DEFAULT_PARAM = "tmp/slider_yolov8s.ncnn.param"
        private const val DEFAULT_MODEL = "tmp/slider_yolov8s.ncnn.bin"
        private const val DEFAULT_IMAGE = "tmp/20240824163140.ppm"

        fun parse(args: Array<String>): Options {
            var param = DEFAULT_PARAM
            var model = DEFAULT_MODEL
            var image = DEFAULT_IMAGE
            var output: String? = null
            var labels: List<String> = demoLabels
            var confidence = YoloV8Detector.DEFAULT_CONFIDENCE
            var iou = YoloV8Detector.DEFAULT_IOU
            var threads = 0
            var inputSize = YoloV8Detector.DEFAULT_INPUT_SIZE
            var help = false

            var index = 0
            fun nextValue(option: String): String {
                require(index + 1 < args.size) { "missing value for $option" }
                index += 1
                return args[index]
            }

            while (index < args.size) {
                when (val argument = args[index]) {
                    "--param" -> param = nextValue(argument)
                    "--model" -> model = nextValue(argument)
                    "--image" -> image = nextValue(argument)
                    "--output" -> output = nextValue(argument)
                    "--labels" -> labels = readLabels(nextValue(argument))
                    "--conf" -> confidence = nextValue(argument).toFloat()
                    "--iou" -> iou = nextValue(argument).toFloat()
                    "--threads" -> threads = nextValue(argument).toInt()
                    "--input-size" -> inputSize = nextValue(argument).toInt()
                    "-h", "--help" -> help = true
                    else -> throw IllegalArgumentException("unknown option: $argument")
                }
                index += 1
            }

            require(help || (confidence in 0f..1f)) { "--conf must be in 0..1" }
            require(help || (iou in 0f..1f)) { "--iou must be in 0..1" }
            require(help || inputSize > 0) { "--input-size must be positive" }
            require(help || threads >= 0) { "--threads must not be negative" }

            return Options(
                param = param,
                model = model,
                image = image,
                output = output ?: defaultOutput(image),
                labels = labels,
                confidence = confidence,
                iou = iou,
                threads = threads,
                inputSize = inputSize,
                help = help,
            )
        }

        private fun readLabels(path: String): List<String> {
            val bytes = readBytes(path)
            val text = CharArray(bytes.size) { index -> (bytes[index].toInt() and 0xFF).toChar() }.concatToString()
            return text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        }

        private fun defaultOutput(image: String): String {
            val slash = image.lastIndexOfAny(charArrayOf('/', '\\'))
            val dot = image.lastIndexOf('.')
            return if (dot > slash + 1) {
                "${image.substring(0, dot)}_yolov8${image.substring(dot)}"
            } else {
                "${image}_yolov8.ppm"
            }
        }
    }
}

private fun oneDecimal(value: Float): String {
    val scaled = (value * 10f).roundToInt()
    return "${scaled / 10}.${abs(scaled % 10)}"
}

private fun twoDecimals(value: Float): String {
    val scaled = (value * 100f).roundToInt()
    return "${scaled / 100}.${abs(scaled % 100).toString().padStart(2, '0')}"
}
