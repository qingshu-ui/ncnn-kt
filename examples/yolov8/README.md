# YOLOv8 example

Runs an [Ultralytics YOLOv8](https://docs.ultralytics.com/integrations/ncnn/) model exported for
ncnn on a single image, using only [`ncnn-core`](../../ncnn-core). The program loads the image,
letterboxes it to the network input, runs inference, applies non-maximum suppression, prints the
detections and writes an annotated copy of the image.

## Demo model

The repository's `tmp/` directory (ignored by Git) holds the demo data:

| File | Purpose |
| --- | --- |
| `slider_yolov8s.ncnn.param` | ncnn model graph, 640x640 input, 5 classes |
| `slider_yolov8s.ncnn.bin` | ncnn weights |
| `20240824163140.jpg` | screenshot of a slider CAPTCHA |

The demo model detects the parts of a slider CAPTCHA: `slider` (the `>>` handle), `refresh`,
`close`, `puzzle` (the moving piece) and `gap` (the hole to fill). The labels are only defaults
for this model; pass `--labels` for any other model.

For a slider CAPTCHA the horizontal distance between the `puzzle` and `gap` boxes is the distance
the slider has to be dragged.

## Run

```bash
# Uses tmp/slider_yolov8s.ncnn.param, tmp/slider_yolov8s.ncnn.bin and tmp/20240824163140.jpg.
./gradlew :examples:yolov8:run

# Any other image or model, with optional thresholds.
./gradlew :examples:yolov8:run --args="--image tmp/other.jpg --conf 0.3 --iou 0.5"

# Unit tests for letterboxing, IoU and NMS.
./gradlew :examples:yolov8:test
```

The `run` task executes from the repository root, so the default paths work from any directory.
The JVM natives are bundled by `ncnn-jvm-jni`; the first run builds them and takes a few minutes.

Expected output:

```
image: tmp\20240824163140.jpg (767x851)
model: loaded in 408 ms, input 640x640, 5 classes
inference: 217 ms, detections: 5
 1. slider            0.95  x=  125.6 y=  533.2 w=   51.9 h=   52.0
 2. gap               0.95  x=  421.7 y=  357.3 w=   66.5 h=   66.0
 3. puzzle            0.95  x=  137.2 y=  356.4 w=   65.6 h=   65.7
 4. close             0.88  x=  500.8 y=  213.9 w=   23.2 h=   26.1
 5. refresh           0.31  x=  461.3 y=  215.4 w=   22.2 h=   23.2
wrote .../tmp/20240824163140_yolov8.jpg
```

The annotated image is written next to the input as `<name>_yolov8.<extension>` unless `--output`
is given.

## Options

| Option | Default | Description |
| --- | --- | --- |
| `--param <file>` | `tmp/slider_yolov8s.ncnn.param` | ncnn `.param` file |
| `--model <file>` | `tmp/slider_yolov8s.ncnn.bin` | ncnn `.bin` file |
| `--image <file>` | `tmp/20240824163140.jpg` | input image |
| `--output <file>` | `<image>_yolov8.<extension>` | annotated image |
| `--labels <file>` | built-in demo labels | class names, one per line |
| `--conf <0..1>` | `0.25` | confidence threshold |
| `--iou <0..1>` | `0.45` | NMS IoU threshold |
| `--threads <n>` | `0` (ncnn default) | inference threads |
| `--input-size <n>` | `640` | square network input size, must match the export |
| `-h`, `--help` | | show usage |

## How it works

1. **Letterbox** — the image is scaled to fit the input without changing its aspect ratio and the
   padding is filled with the gray value `114` used by Ultralytics. The `Letterbox` transform
   remembers the scale and padding so boxes map back to the original pixels.
2. **Input** — `Mat.fromPixels` builds an RGB tensor and `substractMeanNormalize` scales `0..255`
   to `0..1`.
3. **Inference** — `Extractor.input`/`extract` run the network and return the output tensor.
4. **Decode** — the ncnn export contains the DFL box decoding and the sigmoid, so the output is
   `[8400, 4 + classes]` of `cx, cy, w, h` and class scores. The four box values are already in
   input pixels.
5. **Post-process** — boxes are mapped back through the letterbox, clamped to the image and
   filtered by confidence, then a class-wise greedy NMS removes duplicates.

## Use it as a library

`YoloV8Detector` and `YoloV8Image` are plain Kotlin classes, not tied to the CLI:

```kotlin
YoloV8Detector.load(Paths.get("model.ncnn.param"), Paths.get("model.ncnn.bin")).use { detector ->
    val image = YoloV8Image.read(Paths.get("photo.jpg"))
    detector.detect(image, confidenceThreshold = 0.3f).forEach { detection ->
        println("class ${detection.classId}: ${detection.confidence}")
        println("box: ${detection.left}, ${detection.top}, ${detection.right}, ${detection.bottom}")
    }
}
```

## Exporting your own model

```bash
pip install ultralytics
yolo export model=yolov8s.pt format=ncnn imgsz=640
```

Ultralytics writes `yolov8s.ncnn.param` and `yolov8s.ncnn.bin`. If you export a different
`imgsz`, pass the same value with `--input-size`. The example expects the standard ncnn export
with the decoded output; it does not run DFL decoding in Kotlin.
