# YOLOv8 JVM demo

A thin JVM CLI around [`examples/yolov8`](../yolov8). It reads the image with `ImageIO`, draws the
boxes and labels with AWT, and writes the annotated result. All detection logic comes from the
shared core.

## Run

```bash
# Uses tmp/slider_yolov8s.ncnn.param, tmp/slider_yolov8s.ncnn.bin and tmp/20240824163140.jpg.
./gradlew :examples:yolov8-jvm:run

# Another image or model, with optional thresholds.
./gradlew :examples:yolov8-jvm:run --args="--image tmp/other.jpg --conf 0.3 --iou 0.5"

# Tests for the ImageIO bridge.
./gradlew :examples:yolov8-jvm:test
```

The `run` task executes from the repository root, so the default paths work from any directory.
The JVM natives are bundled by `ncnn-jvm-jni`; the first run builds them and takes a few minutes.

Expected output:

```
image: tmp\20240824163140.jpg (767x851)
model: loaded in 1839 ms, input 640x640, 5 classes
inference: 941 ms, detections: 5
 1. slider            0.95  x=  125.7 y=  533.2 w=   51.9 h=   51.9
 2. gap               0.95  x=  421.7 y=  357.3 w=   66.5 h=   66.0
 3. puzzle            0.95  x=  137.2 y=  356.4 w=   65.6 h=   65.6
 4. close             0.88  x=  500.8 y=  213.9 w=   23.2 h=   26.1
 5. refresh           0.31  x=  461.3 y=  215.3 w=   22.2 h=   23.2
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

## Image stack

`ImageIO` decodes and encodes JPEG/PNG and AWT draws the rectangles and labels. This is a JVM-only
dependency choice; the shared core does not see it. See the
[graphics dependency notes](../yolov8/README.md#graphics-dependencies) for the trade-offs.
