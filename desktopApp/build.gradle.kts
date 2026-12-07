import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(project(":shared"))

    implementation(libs.compose.ui)
    implementation(libs.kotlinx.coroutinesSwing)

    implementation(libs.compose.uiToolingPreview)
}

val generateDesktopIcons = tasks.register<GenerateDesktopIconsTask>("generateDesktopIcons") {
    foregroundXml.set(
        rootProject.layout.projectDirectory.file("androidApp/src/main/res/drawable-v24/ic_launcher_foreground.xml")
    )
    colorsXml.set(
        rootProject.layout.projectDirectory.file("androidApp/src/main/res/values/colors.xml")
    )
    windowsIco.set(layout.buildDirectory.file("generated/desktopIcons/app-icon.ico"))
    macIcns.set(layout.buildDirectory.file("generated/desktopIcons/app-icon.icns"))
    linuxPng.set(layout.buildDirectory.file("generated/desktopIcons/app-icon.png"))
    runtimeResDir.set(layout.buildDirectory.dir("generated/desktopIconResources"))
}

sourceSets {
    main {
        resources.srcDir(generateDesktopIcons.map { it.runtimeResDir })
    }
}

compose.desktop {
    application {
        mainClass = "${AppConfig.PACKAGE_ID}.MainKt"
        jvmArgs += "--enable-native-access=ALL-UNNAMED"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = AppConfig.PACKAGE_ID
            packageVersion = AppConfig.VERSION_NAME

            windows {
                iconFile.set(generateDesktopIcons.flatMap { it.windowsIco })
            }
            macOS {
                iconFile.set(generateDesktopIcons.flatMap { it.macIcns })
            }
            linux {
                iconFile.set(generateDesktopIcons.flatMap { it.linuxPng })
            }
        }
    }
}
