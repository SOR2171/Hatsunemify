plugins {
    // this is necessary to avoid the plugins to be loaded multiple times
    // in each subproject's classloader
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidMultiplatformLibrary) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
}

tasks.register("generateReadmeLogo", GenerateReadmeLogoTask::class) {
    description = "generate readme logo"
    foregroundXml.set(layout.projectDirectory.file("androidApp/src/main/res/drawable-v24/ic_launcher_foreground.xml"))
    colorsXml.set(layout.projectDirectory.file("androidApp/src/main/res/values/colors.xml"))
    outputSvg.set(layout.projectDirectory.file(".github/assets/logo.svg"))
}