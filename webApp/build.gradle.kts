import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":shared"))

            implementation(libs.compose.ui)
        }
        getByName("wasmJsMain") {
            resources.srcDir(layout.buildDirectory.dir("generated/webWorkerAssets"))
        }
    }
}

val syncWebWorkerAssets = tasks.register<Sync>("syncWebWorkerAssets") {
    from(project(":webWorker").tasks.named("wasmJsBrowserDistribution"))
    into(layout.buildDirectory.dir("generated/webWorkerAssets/worker"))
}

tasks.named("wasmJsProcessResources") {
    dependsOn(syncWebWorkerAssets)
}
