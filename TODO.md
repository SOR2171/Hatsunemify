# Hatsunemify 改造与开发 TODO

本项目计划将 Rust 原版 [obamify](file:///d:/Code/RUST/obamify) 的像素重排与 Voronoi 流体变形效果移植到 KMP（Kotlin Multiplatform + Compose Multiplatform），并将默认目标替换为自定义主题图片（Hatsune Miku），同时支持 **Android / Desktop (JVM) / Web (`wasmJs`)**。

---

## 0. 前置架构拆分与技术验证（风险前置）

- [x] **模块拆分（解耦纯算法与 Compose UI）**
  - [x] 拆分纯 KMP 模块 `:core`（**零 Compose / Skiko 依赖**）：承载 `MorphModels`、`process_genetic`、`process_optimal`、`MorphSim`，同时供 `:shared` 和 Web Worker 复用（已完成 `MorphModels`、核心算法与 `MorphSim` 迁入）
  - [x] 新增独立 `:webWorker` 模块（`wasmJs { browser(); binaries.executable() }`，仅依赖 `:core`），避免 Kotlin/Wasm 单 `main()` 入口把 Compose/Skiko 和 DOM 依赖打进 Worker
  - [x] 配置 `:webApp` 构建流程，自动收集并打包 `:webWorker` 产出的 `.js`/`.wasm` 静态文件
- [x] **`wgpu4k` 三端最小技术验证（Spike）**
  - [x] 确认 Desktop JVM 工具链升级到 **JDK 22+**（已配置为 JDK 25，满足 `wgpu4k` FFM API 正式版与 native 库打包要求），同时保持 Android 端 `jvmTarget = JVM_11` 兼容
  - [x] 在 **Kotlin 2.4.21 + AGP 9.5.3（`androidMultiplatformLibrary`）** 下验证 `wgpu4k` 三端（**重点前置验证 Android 真机/模拟器无 Surface 离屏渲染**、Desktop、Web）可跑通最小离屏清屏 + 像素回读（Android `Medium_Phone` AVD 16 `:shared:connectedAndroidDeviceTest` 无 Surface 离屏清屏 + 像素回读通过；Desktop JVM 通过；Web 端编译/打包通过，ChromeHeadless 无 WebGPU 适配器故跳过像素断言）
  - [ ] 若 `wgpu4k` 在 Android 离屏或当前工具链存在阻塞，尽早切换至统一 `VoronoiRenderer` 接口下的平台原生实现（Desktop/Android 原生 GLES3/Vulkan + Web WebGPU/WebGL2）（当前 `wgpu4k` 已在 Android 离屏跑通，无需切换）

---

## 1. 目标图片与预设资源替换（去 Obama 化）

- [x] **制作默认目标图与权重图**
  - [x] 准备 `256x256` 正方形默认目标图 `target256.png`（替换原 Obama 图）
  - [x] 准备对应的 `256x256` 像素权重图 `weights256.png`（读取红色通道 `R` 值 `0..255` 作为像素重要性权重；主视觉五官/轮廓调亮、背景压暗；若希望全图均匀权重可临时使用全白图）
- [x] **自定义目标图能力**
  - [x] 在生成设置页同时支持更换 **Source（源图）** 和 **Target（目标图）**，以及各自的裁剪/缩放偏移参数（`CropScale`：`scale`、`x`、`y`）（已接入 `GenerationSettingsDialog`：支持默认 Miku Target / 自定义 Target 切换、Source/Target 选图与 `CropScale` 实时预览）
  - [x] 使用自定义 Target 时默认走均匀权重（每像素 `255`），保留进阶可选权重图扩展位
- [x] **内置开屏预设**
  - [x] 为 Hatsunemify 重新计算并生成新的内置预设（源图 + `assignments` 映射表），放入 `shared/src/commonMain/composeResources`
- [x] **预设按需懒加载**
  - [x] 启动时仅加载当前选中的单个内置预设，其余预设切换时再解码，避免 Web/Android 冷启动全量解码 5 组资源卡顿

---

## 2. KMP 核心模块拆分（对齐工程结构）

### 2.1 `:core`（纯 KMP，跨平台与 Web Worker 共享）
- [x] **核心匹配算法移植**
  - [x] 移植 `heuristic` 与启发式随机交换算法（`process_genetic`）：使用 `IntArray` / `FloatArray` / `ByteArray` 等原始类型扁平数组，避免对象装箱造成 GC 抖动
  - [x] 移植最优匹配算法（`process_optimal` / Kuhn-Munkres 匈牙利算法）作为低分辨率高精可选项
  - [x] 抽象统一的取消与进度回调接口（进度百分比、中间预览 RGB 帧、取消检查 `isCancelled: () -> Boolean`）
- [x] **粒子物理模拟（`MorphSim`）**
  - [x] 移植 `CellBody` 位置/速度/加速度更新与空间邻域网格排斥力/对齐力计算
  - [x] **解耦逻辑坐标系与渲染纹理分辨率**：物理模拟固定在统一逻辑尺寸（如 `1024` 或 `2048`，对齐原版 `MAX_VELOCITY = 6.0`），避免离屏渲染降到 `512x512` 时粒子相对速度翻倍失真
  - [x] **零分配空间网格**：用扁平链表数组 `gridHead: IntArray` + `gridNext: IntArray` 替代原版每帧 `vec![vec![]; N]`，每帧 `gridHead.fill(-1)`，杜绝 Android ART / WasmGC 下的每帧数万个列表分配
  - [x] 支持正向播放（`source -> target`）、倒放（`reverse`）及状态重置

### 2.2 `:shared`（Compose Multiplatform UI 与平台适配层）
- [x] **Compose Multiplatform UI**
  - [x] 顶部控制栏：播放/重新播放、Reverse 切换、预设选择、新建变形（`+ New Morph`）、自定义预设删除（保存 GIF 按钮预留至 M4）
  - [x] 生成设置弹窗：源图与目标图选图/裁剪预览、叠加半透明预览、分辨率（`64..256`）、`proximity_importance`、算法选择
  - [x] 计算进度弹窗（带实时预览与取消按钮）
- [x] **后台计算调度（`expect / actual`）**
  - [x] **Desktop / Android**：协程 `Dispatchers.Default` 后台计算，使用 `AtomicBoolean` 响应取消
  - [x] **Web (`wasmJsMain` + `:webWorker`)**：主线程先解码出 `RgbImage` / 权重数组，通过 `postMessage` + `Transferable`（`ArrayBuffer`）传入 `:webWorker`（Worker 内不触碰 Compose Resources / DOM）；取消计算直接采用 `worker.terminate()` 并重建 Worker
- [x] **图片选图、解码与缩放**
  - [x] 统一文件选择（各平台原生 Picker：`OpenDocument` / `java.awt.FileDialog` / `<input type="file">`）
  - [x] 各平台图片解码与等比缩放（限制最大输入尺寸 `512px`，输出 `sidelen x sidelen` RGB 数据）
- [x] **本地持久化与 GIF 导出**
  - [x] 保存用户生成的自定义预设：Desktop / Android 落盘（`.htsm` 二进制格式）；**Web 端直接使用 IndexedDB 存储二进制数据**（不使用 `LocalStorage`，避免 5MB 配额溢出）
  - [x] GIF 导出管线（纯 KMP 5-5-5 直方图 Median Cut 调色板量化 + 8-bit LZW `GifEncoder`）；支持 `384x384`（64 像素对齐）导出、三端原生保存（Desktop `FileDialog` / Android SAF `CreateDocument` / Web `Blob` 下载），复用离屏回读接口输出 RGBA 帧

---

## 3. GPU Voronoi 跳洪算法（JFA）渲染方案

原版 `obamify` 的流体画面基于 4 个 WGSL 着色器做多 Pass 离屏渲染：
1. `clear.wgsl`：全屏清空 ID 纹理为 `0xFFFFFFFF`
2. `seed.wgsl`：以 `POINT_LIST` 拓扑按 `vertex_index` 绘点，将每个粒子的 ID 写入起始纹理
3. `jfa.wgsl`：双纹理乒乓迭代 `log2(width)` 次，传播最近种子 ID
4. `shade.wgsl`：按最终 ID 查颜色表纹理输出 RGBA 图像

### 着色器与渲染接口改造要点
- [x] **抽象 `VoronoiRenderer` 接口**（隔离渲染后端与 UI/物理层，便于未来平滑切换方案 B 或 WebGL2 兜底，并预留 `renderFrameToRgba()` 供 GIF 导出复用）
- [x] **修复与优化原版 4 个 `.wgsl` 着色器**
  - [x] **必改**：为 `seed.wgsl` 的 `@location(0) seed_id: u32`（VertexOutput 与 Fragment 输入）补齐 `@interpolate(flat)`，避免 Chrome Dawn / 新版 `wgpu-native` 严格校验报错（已在 `WgslShaders.SEED_WGSL` 中完成并通过校验）
  - [x] 在 `seed.wgsl` / 坐标上传处支持从 `MorphSim` 逻辑坐标系缩放到实际离屏纹理尺寸
  - [x] 优化原版 JFA 循环：用预分配 Uniform Buffer + Dynamic Offset（或按 `step` 预建缓冲）替代原版每步临时创建 staging buffer
  - [x] 清理 `jfa.wgsl` / `shade.wgsl` 中未使用的 `sampler` 绑定（原版仅使用了 `textureLoad`）

### 技术路线评估与决策
- [x] **首选方案：`wgpu4k`（需通过 M0 三端 Spike 验证）**
  - [x] `commonMain` 统一对接 Desktop JVM（JDK 22+ FFM 调 `wgpu-native`）、Android（JNI 调原生 Vulkan 后端）、Web（浏览器 `navigator.gpu` WebGPU API）
  - [x] **Web 降级兜底**：已在 `VoronoiRenderer` 下补齐 **WebGL2（GLSL ES 3.00）** 兜底渲染器（`WebGl2VoronoiRenderer`）与 `createBestVoronoiRenderer` 自动回退工厂；当 WebGPU 与 WebGL2 均不可用时给出明确提示（`RendererUnavailable`）
- [ ] **备选方案：按平台原生实现（若 M0 Spike 发现 `wgpu4k` 在 Android 阻塞）**
  - [ ] 在 `VoronoiRenderer` 抽象下拆分：Android（GLES 3.0 / Vulkan C++ JNI）、Desktop（LWJGL / `wgpu-native`）、Web（WebGPU / WebGL2）

---

## 4. Compose UI 整合与内存拷贝延迟优化

Compose Multiplatform 基于 Skia/Skiko 渲染 UI，而 `wgpu4k` / `wgpu-native` 拥有独立的图形上下文，两种整合方式及关键实现如下：

### 方案 A：离屏渲染 + 异步回读给 Compose `ImageBitmap`（推荐优先验证）
实质是 `GPU(wgpu) -> CPU -> GPU(Skia)` 搬运。做好以下优化后，主线程搬运耗时目标可压到 **原生端 `0.5 ~ 2 ms`**、**网页端 `2 ~ 5 ms`**（`512x512` 约 `2~3 ms`）：

- [x] **双缓冲（或三缓冲）Staging Buffer + 显式状态机**
  - [x] 预先创建 2~3 个可复用 `MAP_READ | COPY_DST` Buffer，严禁每帧临时 `createBuffer`
  - [x] 为每个 Buffer 维护状态机（`IDLE` / `IN_FLIGHT` / `MAPPING` / `MAPPED`）：仅当目标 Buffer 处于 `IDLE` 时才编码 `copyTextureToBuffer`，避免 GPU 单帧超时引发 WebGPU `buffer still mapped` 校验报错
  - [x] 封装平台差异：原生 `wgpu4k` 在 `createGpuDispatcher()` 串行后台线程驱动 `mapAsync`（内含 `wgpuDevicePoll`）回调，WebGPU 则通过异步微任务与 `Int32Array` 视图完成回读
- [x] **渲染宽度取 64 的倍数（消除逐行拆包开销）**
  - [x] `wgpu`/WebGPU 强制行对齐为 `256` 字节；宽度设为 `512`（`2048 B/row`）、`768`（`3072 B/row`）或 `1024`（`4096 B/row`）时 padding 为 `0`，映射内存即为连续紧凑 RGBA 数组
- [x] **控制离屏分辨率为 `512x512`（1 MB）或 `768x768`（2.25 MB）**
  - [x] 相比 `2048x2048`（16 MB）减少 8~16 倍拷贝量；Compose 显示阶段双线性缩放至控件尺寸
- [x] **跨平台 `ImageBitmap` 复用与重绘刷新（`expect / actual`）**
  - [x] 复用预分配的像素缓冲与单张 `ImageBitmap`，严禁每帧新建对象：Android 侧使用 `Bitmap.copyPixelsFromBuffer`；Desktop / Web（Skiko）侧使用 `Bitmap.installPixels` / `notifyPixelsChanged`
  - [x] 通过递增帧版本号 `State<Long>` 触发 Compose `Canvas` / `Image` 重绘，避免复用同一引用导致 UI 缓存不刷新

### 方案 B：零拷贝直出（`0 ms` CPU-GPU 回读，按需升级）
若高分辨率（`1024x1024`+）下网页端或移动端回读出现掉帧，再切换为平台视图叠加（同时保留离屏回读路径供 GIF 导出使用）：
- [ ] **Web 端**：HTML 页面中将 WebGPU `<canvas>` 放在底层、Compose `<canvas>` 放在上层，动画显示区域背景保持透明，图像全程不离开显存
- [ ] **Android / Desktop**：Android 侧使用 `AndroidView` + `SurfaceView` 绑定原生 Surface（避免放在带 `CompositingStrategy.Offscreen` 的容器内）；Desktop 侧使用独立原生 Surface 或共享纹理

---

## 5. 里程碑规划

- [x] **M0（前置架构与三端 Spike）**：拆出纯 KMP `:core` 与 `:webWorker` 骨架；完成 `wgpu4k` 在 Desktop（JDK 22+）、Android 离屏、Web 三端的最小 Pass + 回读验证，并修正 `seed.wgsl` 的 `@interpolate(flat)`
- [x] **M1（核心算法与物理引擎）**：在 `:core` 跑通 `heuristic`、`process_genetic`、`process_optimal` 与 `MorphSim`（含逻辑坐标系解耦与零分配 `head/next` 空间网格）单元测试；验证口径为：`heuristic` 与 `MorphSim` 单步物理数值与原 Rust 版精确对齐，`process_genetic` 输出合法全排列且总 cost 单调下降、收敛质量与原版相当
- [x] **M2（JFA 渲染管线与 Compose 桥接）**：抽象 `VoronoiRenderer`，接入 4 个 `.wgsl` Pass、离屏缓冲状态机与跨平台 `ImageBitmap` 复用刷新；在 **Desktop / Android / Web 三端同步**渲染出内置 Hatsune Miku 变形动画并实测单帧回读耗时（`512x512` 实测：Desktop JVM 总耗时均值 `2.3 ms` / 回读均值 `0.9 ms`；Android AVD 16 Vulkan 总耗时均值 `8.4 ms` / 回读均值 `1.8 ms`；Web 端完成 `wasmJs` 打包与 `MutableRgbaImageBitmap`/`Int32Array` 回读验证）
- [x] **M3（完整交互、Web Worker 与持久化）**：打通 `:webWorker` 后台计算（Transferable 传图 + `terminate()` 取消）与原生后台协程；完成 Compose 主界面、生成设置弹窗（Source/Target 选图与 `CropScale` 预览）、内置预设懒加载与本地持久化（Native 落盘 + Web IndexedDB）
- [x] **M4（GIF 导出与兼容性打磨）**：复用离屏回读能力完成三端 GIF 导出（`384x384` 64 像素对齐尺寸，纯 KMP Median Cut + LZW 编码与三端保存）；补齐 Web 无 WebGPU 时的 WebGL2（GLSL ES 3.00）兜底渲染器与不可用提示（已通过 `:core:jvmTest`/`:core:wasmJsBrowserTest`、`:shared:jvmTest`/`:shared:testAndroidHostTest`/`:shared:wasmJsBrowserTest`、`:androidApp:compileDebugKotlin` 及 `:webApp:wasmJsBrowserProductionWebpack` 验证）
