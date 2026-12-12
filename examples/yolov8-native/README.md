# YOLOv8 native demo

A thin Kotlin/Native CLI around [`examples/yolov8`](../yolov8) for the `mingwX64` and `linuxX64`
targets. It runs the same detector as the JVM demo and draws the boxes itself.

## Image stack: PPM, no graphics dependency

The demo reads and writes binary PPM (P6) images with a small Kotlin codec
([`Ppm.kt`](src/nativeMain/kotlin/Ppm.kt)). That keeps the Kotlin/Native build free of C graphics
libraries, cinterop pulls and per-target binary downloads.

PPM is uncompressed and every image tool can produce it:

```bash
magick tmp/20240824163140.jpg tmp/20240824163140.ppm
# or
ffmpeg -i tmp/20240824163140.jpg -pix_fmt rgb24 tmp/20240824163140.ppm
```

Applications that must consume JPEG/PNG on Kotlin/Native can plug `stb_image` in behind the same
`RgbImage` boundary without touching the shared detector; see the
[graphics dependency notes](../yolov8/README.md#graphics-dependencies) for why PPM was chosen for
the demo and when stb_image or Skiko become worth it.

## Run

```bash
# Convert the sample JPEG once.
magick tmp/20240824163140.jpg tmp/20240824163140.ppm

# Windows host
./gradlew :examples:yolov8-native:runDebugExecutableMingwX64

# Linux host
./gradlew :examples:yolov8-native:runDebugExecutableLinuxX64
```

The run tasks execute from the repository root and default to `tmp/slider_yolov8s.ncnn.param`,
`tmp/slider_yolov8s.ncnn.bin` and `tmp/20240824163140.ppm`. To pass different files, run the
executable directly:

```bash
# Windows
examples/yolov8-native/build/bin/mingwX64/debugExecutable/yolov8-native.exe \
  --param tmp/slider_yolov8s.ncnn.param \
  --model tmp/slider_yolov8s.ncnn.bin \
  --image tmp/20240824163140.ppm \
  --output tmp/20240824163140_native.ppm
```

Expected output:

```
image: tmp/20240824163140.ppm (767x851)
model: loaded in 111 ms, input 640x640, 5 classes
inference: 407 ms, detections: 5
 1. slider            0.95  x=  125.7 y=  533.2 w=   51.9 h=   51.9
 2. gap               0.95  x=  421.7 y=  357.3 w=   66.5 h=   66.0
 3. puzzle            0.95  x=  137.2 y=  356.4 w=   65.6 h=   65.6
 4. close             0.88  x=  500.8 y=  213.9 w=   23.2 h=   26.1
 5. refresh           0.31  x=  461.3 y=  215.3 w=   22.2 h=   23.2
wrote tmp/20240824163140_yolov8.ppm
note: the native demo draws boxes only; class names are printed above.
```

Class names are printed to the console; the demo draws colour-coded boxes only, because portable
text rendering would require a font rasteriser. The annotated image is written next to the input
as `<name>_yolov8.<extension>` unless `--output` is given.

## Options

| Option | Default | Description |
| --- | --- | --- |
| `--param <file>` | `tmp/slider_yolov8s.ncnn.param` | ncnn `.param` file |
| `--model <file>` | `tmp/slider_yolov8s.ncnn.bin` | ncnn `.bin` file |
| `--image <file>` | `tmp/20240824163140.ppm` | input PPM image |
| `--output <file>` | `<image>_yolov8.ppm` | annotated PPM image |
| `--labels <file>` | built-in demo labels | class names, one per line |
| `--conf <0..1>` | `0.25` | confidence threshold |
| `--iou <0..1>` | `0.45` | NMS IoU threshold |
| `--threads <n>` | `0` (ncnn default) | inference threads |
| `--input-size <n>` | `640` | square network input size, must match the export |
| `-h`, `--help` | | show usage |

## Linking

The demo follows the same native setup as `ncnn-core`:

- `linkDebugExecutable*` depends on the root `downloadNcnn` task, so `libs/<platform>` exists.
- `linuxX64` links with `-L libs/linux-x64/lib -lncnn -Wl,-rpath,$ORIGIN`; the `rpath` makes the
  copied `libncnn.so.1` resolvable next to the executable.
- `mingwX64` takes the `ncnn.lib` link data from `ncnn-binding`'s cinterop.
- `copyMingwRuntime` / `copyLinuxRuntime` place `ncnn.dll` / `libncnn.so.1` next to the debug
  executable; the Gradle run tasks depend on them.
- Link tasks are only enabled for the host platform, matching `ncnn-core`; the other target still
  compiles.
