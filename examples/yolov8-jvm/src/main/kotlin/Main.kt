package io.github.qingshu.ncnn_examples.yolov8.jvm

import io.github.qingshu.ncnn_examples.yolov8.Detection
import io.github.qingshu.ncnn_examples.yolov8.YoloV8Detector
import io.github.qingshu.ncnn_examples.yolov8.demoLabels
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.system.exitProcess

private const val USAGE = """
Usage: yolov8 [options]

Runs a YOLOv8 object detection model exported for ncnn on a single image.
This demo uses ImageIO and AWT; the detection pipeline itself comes from examples/yolov8.

Options:
  --param <file>       ncnn .param file (default: tmp/slider_yolov8s.ncnn.param)
  --model <file>       ncnn .bin file (default: tmp/slider_yolov8s.ncnn.bin)
  --image <file>       input image (default: tmp/20240824163140.jpg)
  --output <file>      annotated image (default: <image>_yolov8.<extension>)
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
        System.err.println("error: ${error.message}")
        System.err.println(USAGE)
        exitProcess(2)
    }
    if (options.help) {
        println(USAGE)
        return
    }
    options.run()
}

private class Options(
    val param: Path,
    val model: Path,
    val image: Path,
    val output: Path,
    val labels: List<String>,
    val confidence: Float,
    val iou: Float,
    val threads: Int,
    val inputSize: Int,
    val help: Boolean,
) {
    fun run() {
        val image = JvmImages.read(this.image)
        println("image: ${this.image} (${image.width}x${image.height})")

        val loadStart = System.nanoTime()
        val detector = YoloV8Detector.load(
            paramPath = param.toString(),
            modelPath = model.toString(),
            inputWidth = inputSize,
            inputHeight = inputSize,
            numThreads = threads,
        )
        val loadMillis = (System.nanoTime() - loadStart) / 1_000_000
        detector.use {
            val inferenceStart = System.nanoTime()
            val detections = it.detect(image, confidence, iou)
            val inferenceMillis = (System.nanoTime() - inferenceStart) / 1_000_000

            println("model: loaded in $loadMillis ms, input ${inputSize}x$inputSize, ${it.classCount} classes")
            println("inference: $inferenceMillis ms, detections: ${detections.size}")
            detections.forEachIndexed { index, detection ->
                println(
                    "%2d. %-16s %5.2f  x=%7.1f y=%7.1f w=%7.1f h=%7.1f".format(
                        index + 1,
                        labelOf(detection),
                        detection.confidence,
                        detection.left,
                        detection.top,
                        detection.width,
                        detection.height,
                    ),
                )
            }
            if (detections.isEmpty()) {
                println("no detections above confidence %.2f, try --conf 0.1".format(confidence))
            }

            val annotated = JvmImages.annotate(image, detections) { detection ->
                "%s %.0f%%".format(labelOf(detection), detection.confidence * 100f)
            }
            JvmImages.write(annotated, output)
            println("wrote ${output.toAbsolutePath()}")
        }
    }

    private fun labelOf(detection: Detection): String = labels.getOrElse(detection.classId) { "class_${detection.classId}" }

    companion object {
        private val DEFAULT_PARAM = Paths.get("tmp", "slider_yolov8s.ncnn.param")
        private val DEFAULT_MODEL = Paths.get("tmp", "slider_yolov8s.ncnn.bin")
        private val DEFAULT_IMAGE = Paths.get("tmp", "20240824163140.jpg")

        fun parse(args: Array<String>): Options {
            var param = DEFAULT_PARAM
            var model = DEFAULT_MODEL
            var image = DEFAULT_IMAGE
            var output: Path? = null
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
                    "--param" -> param = Paths.get(nextValue(argument))
                    "--model" -> model = Paths.get(nextValue(argument))
                    "--image" -> image = Paths.get(nextValue(argument))
                    "--output" -> output = Paths.get(nextValue(argument))
                    "--labels" -> labels = readLabels(Paths.get(nextValue(argument)))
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

        private fun readLabels(path: Path): List<String> {
            require(Files.isRegularFile(path)) { "labels file not found: $path" }
            return Files.readAllLines(path).map { it.trim() }.filter { it.isNotEmpty() }
        }

        private fun defaultOutput(image: Path): Path {
            val name = image.fileName.toString()
            val dot = name.lastIndexOf('.')
            val stem = if (dot > 0) name.substring(0, dot) else name
            val extension = if (dot > 0) name.substring(dot) else ".png"
            return image.resolveSibling("${stem}_yolov8$extension")
        }
    }
}
