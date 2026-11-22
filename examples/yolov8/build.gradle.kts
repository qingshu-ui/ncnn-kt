plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(projects.ncnnCore)
    testImplementation(libs.kotlin.test)
}

application {
    mainClass.set("io.github.qingshu.ncnn_examples.yolov8.MainKt")
}

// The demo defaults resolve `tmp/` model and image paths from the repository root.
tasks.named<JavaExec>("run") {
    workingDir = rootProject.projectDir
}
