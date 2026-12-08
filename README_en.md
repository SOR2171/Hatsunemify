# Hatsunemify

([简体中文](README.md) / English)

**Live Demo (GitHub Pages)**: [https://sor2171.github.io/Hatsunemify/](https://sor2171.github.io/Hatsunemify/)

## Overview

**Hatsunemify** is a cross-platform pixel-morphing application built with Kotlin Multiplatform (KMP) and Compose Multiplatform, inspired by and ported from [obamify](https://github.com/Spu7Nix/obamify). It transforms any input image into Hatsune Miku (or any custom target image) via pixel matching optimization and a Jump Flooding Algorithm (JFA) Voronoi fluid particle simulation.

| Platform |      Target / Runtime       |
|:--------:|:---------------------------:|
| Windows  |      JVM (x64 / arm64)      |
|  Linux   |      JVM (x64 / arm64)      |
|  macOS   | JVM (Apple Silicon / Intel) |
| Android  |           API 33+           |
|   Web    |   WebAssembly (`wasmJs`)    |

## Features

- Pixel assignment optimization (heuristic swap / optimal matching)
- Fluid particle physics simulation with forward and reverse playback
- GPU Voronoi Jump Flooding Algorithm (JFA) real-time rendering (planned with WebGPU / `wgpu4k`)
- Custom source & target images, square crop/scale controls, and pixel weights

### Planned Features

See [TODO.md](TODO.md) for the full roadmap and technical plan:

- Default Hatsune Miku target image, pixel weight map, and precomputed presets
- Dedicated Web Worker background computation for Web targets to keep the main thread responsive
- Double-buffered async offscreen readback (and zero-copy dual-canvas option on Web)
- Cross-platform image picker, decoding/resizing, and GIF recording/export

## Project Structure

This is a Kotlin Multiplatform project targeting Android, Web, and Desktop (JVM):

- [`/shared`](./shared/src): Shared business logic, core algorithms, and Compose Multiplatform UI across all targets
  - [`commonMain`](./shared/src/commonMain/kotlin): Code common to all targets
  - [`androidMain`](./shared/src/androidMain/kotlin): Android-specific implementations
  - [`jvmMain`](./shared/src/jvmMain/kotlin): Desktop (JVM) implementations
  - [`wasmJsMain`](./shared/src/wasmJsMain/kotlin): Web implementations
- [`/androidApp`](./androidApp): Android application entry point
- [`/desktopApp`](./desktopApp): Desktop (JVM) application entry point
- [`/webApp`](./webApp): Web application entry point (Wasm)

## How to Run

Use the run configurations in your IDE's toolbar or run the commands below directly in the terminal:

### Build and Run Android Application

- on macOS/Linux
  ```shell
  ./gradlew :androidApp:assembleDebug
  ```
- on Windows
  ```shell
  .\gradlew.bat :androidApp:assembleDebug
  ```

### Build and Run Desktop (JVM) Application

- on macOS/Linux
  ```shell
  ./gradlew :desktopApp:run
  ```
  (Hot reload: `./gradlew :desktopApp:hotRun --auto`)
- on Windows
  ```shell
  .\gradlew.bat :desktopApp:run
  ```
  (Hot reload: `.\gradlew.bat :desktopApp:hotRun --auto`)

### Build and Run Web Application

- on macOS/Linux
  ```shell
  ./gradlew :webApp:wasmJsBrowserDevelopmentRun
  ```
- on Windows
  ```shell
  .\gradlew.bat :webApp:wasmJsBrowserDevelopmentRun
  ```

## Running Tests

- Android unit tests:
  ```shell
  ./gradlew :shared:testAndroidHostTest
  ```
- Desktop unit tests:
  ```shell
  ./gradlew :shared:jvmTest
  ```
- Web tests:
  ```shell
  ./gradlew :shared:wasmJsTest
  ```

---

Learn more about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html), [Compose Multiplatform](https://kotlinlang.org/compose-multiplatform/), and [Kotlin/Wasm](https://kotl.in/wasm/).

If you face any issues with Compose Multiplatform or Kotlin/Wasm, please report them on [YouTrack](https://youtrack.jetbrains.com/newIssue?project=CMP).
