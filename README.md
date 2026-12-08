# Hatsunemify

<img src="./.github/assets/logo.svg" alt="logo" align="right" width="135">

![Android](https://img.shields.io/badge/Android-3DDC84?style=flat&logo=android&logoColor=white)
![Web](https://img.shields.io/badge/Web-Wasm-654FF0?style=flat&logo=webassembly&logoColor=white)

![License](https://img.shields.io/github/license/sor2171/Hatsunemify.svg)
![KMP](https://img.shields.io/badge/Kotlin_Multiplatform-7F52FF?style=flat&logo=kotlin&logoColor=white)

简体中文 | [English](README_en.md)

**在线体验（GitHub Pages）**：[https://sor2171.github.io/Hatsunemify/](https://sor2171.github.io/Hatsunemify/)

## 概述

**Hatsunemify** 是一个基于 Kotlin Multiplatform（KMP）与 Compose Multiplatform 构建的跨平台像素变形应用，灵感与核心算法源自 [obamify](https://github.com/Spu7Nix/obamify)。它可以将任意输入图片通过像素最优/启发式重排与基于跳洪算法（JFA）的 Voronoi 流体粒子模拟，平滑变形为初音未来（Hatsune Miku）或任意自定义目标图像。

|  平台   |  目标架构 / 运行环境   |
|:-------:|:----------------------:|
| Windows |   JVM (x64 / arm64)    |
|  Linux  |   JVM (x64 / arm64)    |
|  macOS  |  JVM (Apple Silicon)   |
| Android |        API 33+         |
|   Web   | WebAssembly (`wasmJs`) |

## 功能特性

- 像素重排匹配算法（启发式交换 / 最优匹配）
- 粒子流体物理模拟与正反向变形动画播放
- GPU Voronoi 跳洪算法（JFA）实时渲染（计划基于 WebGPU / `wgpu4k`）
- 自定义源图与目标图、方形裁剪缩放及权重控制

## 项目结构

这是一个面向 Android、Web、Desktop（JVM）的 Kotlin Multiplatform 多模块项目：

- [`/core`](./core)：纯 KMP 核心模块（零 Compose / Skiko 依赖），供全平台共享层与 Web Worker 复用
  - `commonMain`：像素重排匹配算法（`algo/`）、粒子物理模拟（`sim/`）、GIF 量化与编码（`gif/`）、核心模型与 `.htsm` 二进制编解码（`model/`）
- [`/shared`](./shared/src)：Compose Multiplatform UI、GPU 渲染与平台适配层
  - [`commonMain`](./shared/src/commonMain/kotlin)：共享界面（`ui/`）、Voronoi JFA 离屏渲染管线（`gpu/`）、跨平台接口（`platform/`）及 [`composeResources`](./shared/src/commonMain/composeResources) 内置预设与默认目标资源
  - [`androidMain`](./shared/src/androidMain/kotlin)：Android 平台实现（`wgpu4k` 离屏调度、图片选图/解码、SAF 导出、本地持久化）
  - [`jvmMain`](./shared/src/jvmMain/kotlin)：Desktop（JVM）平台实现（JDK 22+ FFM `wgpu4k`、文件对话框、本地持久化）
  - [`wasmJsMain`](./shared/src/wasmJsMain/kotlin)：Web 平台实现（WebGPU / WebGL2 双后端、Web Worker 通信、IndexedDB 持久化）
- [`/androidApp`](./androidApp)：Android 应用入口（含启动图标生成及 Android 17+ `wgpu4k` 字节码重定位配置）
- [`/desktopApp`](./desktopApp)：Desktop（JVM）应用入口
- [`/webApp`](./webApp)：Web（`wasmJs`）应用入口，构建时自动集成 `:webWorker` 产物与 Web 图标资源
- [`/webWorker`](./webWorker)：独立 `wasmJs` Web Worker 模块（仅依赖 `:core`，负责浏览器端离屏后台计算）
- [`/buildSrc`](./buildSrc)：统一构建配置与 Android / Desktop / Web 多端图标自动生成任务

## 如何运行

可以使用 IDE 工具栏中的运行配置，或直接在终端执行以下命令：

### 构建并运行 Android 应用

- macOS / Linux
  ```shell
  ./gradlew :androidApp:assembleDebug
  ```
- Windows
  ```shell
  .\gradlew.bat :androidApp:assembleDebug
  ```

### 构建并运行 Desktop（JVM）应用

- macOS / Linux
  ```shell
  ./gradlew :desktopApp:run
  ```
  （热重载模式：`./gradlew :desktopApp:hotRun --auto`）
- Windows
  ```shell
  .\gradlew.bat :desktopApp:run
  ```
  （热重载模式：`.\gradlew.bat :desktopApp:hotRun --auto`）

### 构建并运行 Web 应用

- macOS / Linux
  ```shell
  ./gradlew :webApp:wasmJsBrowserDevelopmentRun
  ```
- Windows
  ```shell
  .\gradlew.bat :webApp:wasmJsBrowserDevelopmentRun
  ```

## 运行测试

- Android 单元测试：
  ```shell
  ./gradlew :shared:testAndroidHostTest
  ```
- Desktop 单元测试：
  ```shell
  ./gradlew :shared:jvmTest
  ```
- Web 测试：
  ```shell
  ./gradlew :shared:wasmJsTest
  ```

---

了解更多关于 [Kotlin Multiplatform](https://www.jetbrains.com/zh-cn/help/kotlin-multiplatform-dev/get-started.html)、[Compose Multiplatform](https://kotlinlang.org/compose-multiplatform/) 与 [Kotlin/Wasm](https://kotl.in/wasm/) 的信息。

如在使用 Compose Multiplatform 或 Kotlin/Wasm 时遇到框架问题，可在 [YouTrack](https://youtrack.jetbrains.com/newIssue?project=CMP) 反馈。
