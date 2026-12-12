# YOLOv8 shared core

`examples/yolov8` is a Kotlin Multiplatform library that runs an
[Ultralytics YOLOv8](https://docs.ultralytics.com/integrations/ncnn/) model exported for ncnn on
a single image, using only [`ncnn-core`](../../ncnn-core).

It deliberately contains no CLI, no file decoding and no graphics dependency. Callers hand it an
`RgbImage` (interleaved RGB bytes) and get `Detection`s in source-image pixels back. That keeps
the detection code identical on every platform and lets each demo choose its own image stack:

| Demo | Platform | Image stack |
| --- | --- | --- |
| [`examples/yolov8-jvm`](../yolov8-jvm) | JVM CLI | `ImageIO` + AWT |
| [`examples/yolov8-native`](../yolov8-native) | Kotlin/Native CLI (`mingwX64`, `linuxX64`) | dependency-free PPM codec |

The library targets `jvm`, `android`, `mingwX64` and `linuxX64`, the same set as `ncnn-core`.

## API

```kotlin
YoloV8Detector.load("model.ncnn.param", "model.ncnn.bin").use { detector ->
    val image = RgbImage(width = 640, height = 480, rgb = decodedPixels)
    detector.detect(image, confidenceThreshold = 0.3f).forEach { detection ->
        println("class ${detection.classId}: ${detection.confidence}")
        println("box: ${detection.left}, ${detection.top}, ${detection.right}, ${detection.bottom}")
    }
}
```

Models can also be loaded from memory, for example from Android assets or a bundled resource:

```kotlin
YoloV8Detector.load(param = paramBytes, model = modelBytes)
```

The rest of the public API lives in the same package:

| Type / function | Purpose |
| --- | --- |
| `RgbImage` | width, height and three RGB bytes per pixel |
| `Letterbox` / `letterbox()` | aspect-preserving bilinear resize with Ultralytics padding |
| `Detection` | class, confidence and source-image box |
| `nonMaxSuppression()` | class-wise greedy NMS |
| `demoLabels` | class names of the demo model |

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

## Graphics dependencies

The core intentionally has **none**. Everything that touches pixels is written in common Kotlin:
the bilinear letterbox, RGB buffers and the detection math. Image formats and drawing are pushed
to the platform demo, which keeps the shared artifact small and linkable on Kotlin/Native without
a graphics toolkit.

The demos then pick the cheapest stack that meets their requirement:

| Option | Where it fits | Cost |
| --- | --- | --- |
| JDK `ImageIO` + AWT | JVM demo | none, already part of the JDK |
| Android `Bitmap` + `Canvas` | Android app | none, already part of the platform |
| PPM (P6) in Kotlin | Native demo | ~100 lines, no native dependencies |
| `stb_image` / `stb_image_write` | Native apps that must read JPEG/PNG | a cinterop plus a compiled C library per target |
| Skiko / Korim | Native apps that need canvas text and many formats | large native payload, coupled to the Kotlin version |

The native demo chooses **PPM** because reading JPEG is the application's problem, not the
detector's: PPM is uncompressed, trivial to parse, and any converter or host application can
produce it. If a native demo must consume JPEG/PNG directly, `stb_image` is the next step — it is
one small header per direction and stays behind the same `RgbImage` seam; Skiko is only worth it
when full text/canvas rendering is needed.

## Demo model

The repository's `tmp/` directory (ignored by Git) holds the demo data:

| File | Purpose |
| --- | --- |
| `slider_yolov8s.ncnn.param` | ncnn model graph, 640x640 input, 5 classes |
| `slider_yolov8s.ncnn.bin` | ncnn weights |
| `20240824163140.jpg` | screenshot of a slider CAPTCHA |

The demo model detects the parts of a slider CAPTCHA: `slider` (the `>>` handle), `refresh`,
`close`, `puzzle` (the moving piece) and `gap` (the hole to fill). The labels are only defaults
for this model; pass `--labels` for any other model. For a slider CAPTCHA the horizontal distance
between the `puzzle` and `gap` boxes is the distance the slider has to be dragged.

## Build and test

```bash
./gradlew :examples:yolov8:jvmTest            # letterbox, IoU and NMS tests
./gradlew :examples:yolov8:compileAndroidMain # Android target
./gradlew :examples:yolov8-native:runDebugExecutableMingwX64
```

## Exporting your own model

```bash
pip install ultralytics
yolo export model=yolov8s.pt format=ncnn imgsz=640
```

Ultralytics writes `yolov8s.ncnn.param` and `yolov8s.ncnn.bin`. If you export a different
`imgsz`, pass the same value as `--input-size` to the demos. The example expects the standard ncnn
export with the decoded output; it does not run DFL decoding in Kotlin.
