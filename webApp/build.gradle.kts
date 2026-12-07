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
            resources.srcDir(layout.buildDirectory.dir("generated/webIconAssets"))
        }
    }
}

val syncWebWorkerAssets = tasks.register<Sync>("syncWebWorkerAssets") {
    from(project(":webWorker").tasks.named("wasmJsBrowserDistribution"))
    into(layout.buildDirectory.dir("generated/webWorkerAssets/worker"))
}

val generateWebIcons = tasks.register<GenerateWebIconsTask>("generateWebIcons") {
    foregroundXml.set(
        rootProject.layout.projectDirectory.file("androidApp/src/main/res/drawable-v24/ic_launcher_foreground.xml")
    )
    colorsXml.set(
        rootProject.layout.projectDirectory.file("androidApp/src/main/res/values/colors.xml")
    )
    appName.set(AppConfig.APP_NAME)
    outputDir.set(layout.buildDirectory.dir("generated/webIconAssets"))
}

tasks.named("wasmJsProcessResources") {
    dependsOn(syncWebWorkerAssets, generateWebIcons)
}
