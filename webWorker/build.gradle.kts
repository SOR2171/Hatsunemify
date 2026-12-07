import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName = "morphWorker"
        browser {
            commonWebpackConfig {
                outputFileName = "morphWorker.js"
            }
        }
        binaries.executable()
    }

    sourceSets {
        wasmJsMain.dependencies {
            implementation(project(":core"))
        }
        wasmJsTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
