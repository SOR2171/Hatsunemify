# Hatsunemify

<img src="./.github/assets/logo.svg" alt="logo" align="right" width="135">

![Android](https://img.shields.io/badge/Android-3DDC84?style=flat&logo=android&logoColor=white)
![Web](https://img.shields.io/badge/Web-Wasm-654FF0?style=flat&logo=webassembly&logoColor=white)

![License](https://img.shields.io/github/license/sor2171/Hatsunemify.svg)
![KMP](https://img.shields.io/badge/Kotlin_Multiplatform-7F52FF?style=flat&logo=kotlin&logoColor=white)

[简体中文](README.md) | English

**Live Demo (GitHub Pages)**: [https://sor2171.github.io/Hatsunemify/](https://sor2171.github.io/Hatsunemify/)

## Overview

**Hatsunemify** is a cross-platform pixel-morphing application built with Kotlin Multiplatform (KMP) and Compose Multiplatform, inspired by and ported from [obamify](https://github.com/Spu7Nix/obamify). It transforms any input image into Hatsune Miku (or any custom target image) via pixel matching optimization and a Jump Flooding Algorithm (JFA) Voronoi fluid particle simulation.

| Platform |    Target / Runtime    |
|:--------:|:----------------------:|
| Windows  |   JVM (x64 / arm64)    |
|  Linux   |   JVM (x64 / arm64)    |
|  macOS   |  JVM (Apple Silicon)   |
| Android  |        API 33+         |
|   Web    | WebAssembly (`wasmJs`) |

## Features

- Pixel assignment optimization (heuristic swap / optimal matching)
- Fluid particle physics simulation with forward and reverse playback
- GPU Voronoi Jump Flooding Algorithm (JFA) real-time rendering (planned with WebGPU / `wgpu4k`)
- Custom source & target images, square crop/scale controls, and pixel weights

## Project Structure

This is a multi-module Kotlin Multiplatform project targeting Android, Web, and Desktop (JVM):

- [`/core`](./core): Pure KMP core module (zero Compose / Skiko dependencies) shared across targets and the Web Worker
  - `commonMain`: pixel assignment algorithms (`algo/`), particle physics simulation (`sim/`), GIF quantization & encoding (`gif/`), and core models / `.htsm` binary codec (`model/`)
- [`/shared`](./shared/src): Shared Compose Multiplatform UI, GPU rendering, and platform adaptation layer
  - [`commonMain`](./shared/src/commonMain/kotlin): shared UI (`ui/`), Voronoi JFA offscreen renderer (`gpu/`), platform abstractions (`platform/`), and built-in presets/assets in [`composeResources`](./shared/src/commonMain/composeResources)
  - [`androidMain`](./shared/src/androidMain/kotlin): Android implementations (`wgpu4k` headless GPU, image picker/decoder, SAF export, local storage)
  - [`jvmMain`](./shared/src/jvmMain/kotlin): Desktop (JVM) implementations (JDK 22+ FFM `wgpu4k`, file dialogs, local storage)
  - [`wasmJsMain`](./shared/src/wasmJsMain/kotlin): Web implementations (WebGPU with WebGL2 fallback, Web Worker bridge, IndexedDB storage)
- [`/androidApp`](./androidApp): Android application entry point (including launcher icon generation and Android 17+ `wgpu4k` bytecode relocation)
- [`/desktopApp`](./desktopApp): Desktop (JVM) application entry point
- [`/webApp`](./webApp): Web (`wasmJs`) application entry point, bundling `:webWorker` assets and generated web icons
- [`/webWorker`](./webWorker): Standalone `wasmJs` Web Worker module (depends only on `:core` for off-main-thread optimization)
- [`/buildSrc`](./buildSrc): Shared build metadata and multi-platform icon generation tasks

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
