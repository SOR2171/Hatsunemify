import com.android.build.api.artifact.ScopedArtifact
import com.android.build.api.variant.ScopedArtifacts
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.commons.ClassRemapper
import org.objectweb.asm.commons.Remapper
import java.io.BufferedOutputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
}

val releaseStoreFilePath = providers.environmentVariable("ANDROID_KEYSTORE_PATH").orNull
val releaseStorePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").orNull
val hasReleaseSigning = !releaseStoreFilePath.isNullOrBlank() &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

android {
    namespace = AppConfig.PACKAGE_ID
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = AppConfig.PACKAGE_ID
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = AppConfig.VERSION_CODE
        versionName = AppConfig.VERSION_NAME
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFilePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        release {
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

@DisableCachingByDefault(because = "Relocates wgpu4k java.lang.foreign shim classes for Android 17+ compatibility")
abstract class RelocateWgpuForeignClassesTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val allJars: ListProperty<RegularFile>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val allDirectories: ListProperty<Directory>

    @get:OutputFile
    abstract val outputJar: RegularFileProperty

    @TaskAction
    fun transform() {
        val oldPrefix = "java/lang/foreign/"
        val newPrefix = "wgpu4k/shim/foreign/"
        val needle = oldPrefix.toByteArray(Charsets.US_ASCII)
        @Suppress("DEPRECATION")
        val remapper = object : Remapper() {
            override fun map(internalName: String): String =
                if (internalName.startsWith(oldPrefix)) {
                    newPrefix + internalName.removePrefix(oldPrefix)
                } else {
                    internalName
                }
        }

        val outFile = outputJar.get().asFile
        outFile.parentFile.mkdirs()
        val seenEntries = HashSet<String>()

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zos ->
            fun emitEntry(entryName: String, bytes: ByteArray) {
                val isClass = entryName.endsWith(".class")
                val shouldRemap = isClass && (entryName.startsWith(oldPrefix) || containsBytes(bytes, needle))
                val outName = if (shouldRemap && entryName.startsWith(oldPrefix)) {
                    newPrefix + entryName.removePrefix(oldPrefix)
                } else {
                    entryName
                }
                if (!seenEntries.add(outName)) return

                val outBytes = if (shouldRemap) {
                    val reader = ClassReader(bytes)
                    val writer = ClassWriter(0)
                    reader.accept(ClassRemapper(writer, remapper), 0)
                    writer.toByteArray()
                } else {
                    bytes
                }
                zos.putNextEntry(ZipEntry(outName))
                zos.write(outBytes)
                zos.closeEntry()
            }

            for (dir in allDirectories.get()) {
                val root = dir.asFile
                if (!root.exists()) continue
                root.walkTopDown()
                    .filter { it.isFile }
                    .forEach { file ->
                        val rel = file.relativeTo(root).invariantSeparatorsPath
                        emitEntry(rel, file.readBytes())
                    }
            }

            for (jar in allJars.get()) {
                val jarFile = jar.asFile
                if (!jarFile.exists()) continue
                ZipFile(jarFile).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        if (entry.isDirectory) continue
                        val bytes = zip.getInputStream(entry).use { it.readBytes() }
                        emitEntry(entry.name, bytes)
                    }
                }
            }
        }
    }

    private fun containsBytes(haystack: ByteArray, needle: ByteArray): Boolean {
        if (needle.isEmpty() || haystack.size < needle.size) return false
        val limit = haystack.size - needle.size
        outer@ for (i in 0..limit) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return true
        }
        return false
    }
}

androidComponents {
    onVariants { variant ->
        val capName = variant.name.replaceFirstChar { it.uppercase() }
        val iconTask = tasks.register<GenerateAndroidLauncherIconsTask>("generate${capName}LauncherIcons") {
            foregroundXml.set(layout.projectDirectory.file("src/main/res/drawable-v24/ic_launcher_foreground.xml"))
            colorsXml.set(layout.projectDirectory.file("src/main/res/values/colors.xml"))
        }
        variant.sources.res?.addGeneratedSourceDirectory(
            iconTask,
            GenerateAndroidLauncherIconsTask::outputDir,
        )

        val relocateTask = tasks.register<RelocateWgpuForeignClassesTask>("relocate${capName}WgpuForeignClasses")
        variant.artifacts
            .forScope(ScopedArtifacts.Scope.ALL)
            .use(relocateTask)
            .toTransform(
                ScopedArtifact.CLASSES,
                RelocateWgpuForeignClassesTask::allJars,
                RelocateWgpuForeignClassesTask::allDirectories,
                RelocateWgpuForeignClassesTask::outputJar,
            )
    }
}
