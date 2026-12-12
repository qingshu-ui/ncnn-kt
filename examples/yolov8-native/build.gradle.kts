import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeLink
import org.jetbrains.kotlin.konan.target.HostManager

plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

val ncnnLibsDir = rootProject.layout.projectDirectory.dir("libs")

kotlin {
    mingwX64()
    linuxX64()

    sourceSets {
        nativeMain.dependencies {
            implementation(projects.examples.yolov8)
        }
    }
}

kotlin.targets.filterIsInstance<KotlinNativeTarget>().forEach { target ->
    val ncnnPlatformDir = ncnnLibsDir.dir(if (target.name == "linuxX64") "linux-x64" else "windows-x64")

    target.binaries.executable {
        baseName = "yolov8-native"
        entryPoint = "io.github.qingshu.ncnn_examples.yolov8.native.main"
        linkTaskProvider.configure { dependsOn(rootProject.tasks.named("downloadNcnn")) }
        linkerOpts += when (target.name) {
            "linuxX64" -> listOf(
                "-L${ncnnPlatformDir.dir("lib").asFile.absolutePath}",
                "-lncnn",
                $$"-Wl,-rpath,$ORIGIN",
            )

            else -> emptyList()
        }
    }
}

// Only the host platform can be linked; the other target still compiles.
tasks.withType<KotlinNativeLink>().configureEach {
    val taskName = name.lowercase()
    enabled = when {
        taskName.contains("linux") -> HostManager.hostIsLinux
        taskName.contains("mingw") -> HostManager.hostIsMingw
        else -> true
    }
}

// ncnn is loaded from next to the executable, like in ncnn-core's native tests.
val copyMingwRuntime = tasks.register<Copy>("copyMingwRuntime") {
    dependsOn(rootProject.tasks.named("downloadNcnn"))
    from(ncnnLibsDir.dir("windows-x64/bin")) { include("ncnn.dll") }
    into(layout.buildDirectory.dir("bin/mingwX64/debugExecutable"))
}

val copyLinuxRuntime = tasks.register<Copy>("copyLinuxRuntime") {
    dependsOn(rootProject.tasks.named("downloadNcnn"))
    from(ncnnLibsDir.dir("linux-x64/lib")) { include("libncnn.so.1") }
    into(layout.buildDirectory.dir("bin/linuxX64/debugExecutable"))
}

// The generated run tasks start in the module directory; run the demo from the repository root
// with the sample PPM image.
tasks.matching { it.name.startsWith("runDebugExecutable") }.configureEach {
    if (this is Exec) {
        workingDir = rootProject.projectDir
        args(
            "--param",
            "tmp/slider_yolov8s.ncnn.param",
            "--model",
            "tmp/slider_yolov8s.ncnn.bin",
            "--image",
            "tmp/20240824163140.ppm",
        )
    }
}

tasks.matching { it.name == "runDebugExecutableMingwX64" }.configureEach { dependsOn(copyMingwRuntime) }
tasks.matching { it.name == "runDebugExecutableLinuxX64" }.configureEach { dependsOn(copyLinuxRuntime) }
