import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    jvmToolchain(21)
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }
    android {
        namespace = "io.github.qingshu.ncnn_examples.yolov8"
        compileSdk {
            version = release(37)
        }
    }
    mingwX64()
    linuxX64()

    applyDefaultHierarchyTemplate()
    sourceSets {
        commonMain.dependencies {
            api(projects.ncnnCore)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
