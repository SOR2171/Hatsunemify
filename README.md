# Hatsunemify

(简体中文 / [English](README_en.md))

**在线体验（GitHub Pages）**：[https://sor2171.github.io/Hatsunemify/](https://sor2171.github.io/Hatsunemify/)

## 概述

**Hatsunemify** 是一个基于 Kotlin Multiplatform（KMP）与 Compose Multiplatform 构建的跨平台像素变形应用，灵感与核心算法源自 [obamify](https://github.com/Spu7Nix/obamify)。它可以将任意输入图片通过像素最优/启发式重排与基于跳洪算法（JFA）的 Voronoi 流体粒子模拟，平滑变形为初音未来（Hatsune Miku）或任意自定义目标图像。

|  平台   |     目标架构 / 运行环境     |
|:-------:|:---------------------------:|
| Windows |      JVM (x64 / arm64)      |
|  Linux  |      JVM (x64 / arm64)      |
|  macOS  | JVM (Apple Silicon / Intel) |
| Android |           API 33+           |
|   Web   |   WebAssembly (`wasmJs`)    |

## 功能特性

- 像素重排匹配算法（启发式交换 / 最优匹配）
- 粒子流体物理模拟与正反向变形动画播放
- GPU Voronoi 跳洪算法（JFA）实时渲染（计划基于 WebGPU / `wgpu4k`）
- 自定义源图与目标图、方形裁剪缩放及权重控制

### 计划功能

详细开发进度与技术选型见 [TODO.md](TODO.md)：

- 替换默认目标图与像素权重图为 Hatsune Miku 主题资源并生成内置预设
- Web 端独立 Web Worker 后台计算，避免阻塞浏览器主线程
- 离屏渲染双缓冲异步回读（及双 Canvas 零拷贝方案）
- 多端图片选择、缩放解码与 GIF 动图录制导出

## 项目结构

这是一个面向 Android、Web、Desktop（JVM）的 Kotlin Multiplatform 项目：

- [`/shared`](./shared/src)：各平台共享的业务逻辑、核心算法与 Compose Multiplatform UI
  - [`commonMain`](./shared/src/commonMain/kotlin)：全平台通用代码
  - [`androidMain`](./shared/src/androidMain/kotlin)：Android 平台实现
  - [`jvmMain`](./shared/src/jvmMain/kotlin)：Desktop（JVM）平台实现
  - [`wasmJsMain`](./shared/src/wasmJsMain/kotlin)：Web 平台实现
- [`/androidApp`](./androidApp)：Android 应用入口
- [`/desktopApp`](./desktopApp)：Desktop（JVM）应用入口
- [`/webApp`](./webApp)：Web 应用入口（Wasm）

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
