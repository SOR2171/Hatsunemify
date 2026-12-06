# Hatsunemify 改造与开发 TODO

本项目计划将 Rust 原版 [obamify](file:///d:/Code/RUST/obamify) 的像素重排与 Voronoi 流体变形效果移植到 KMP（Kotlin Multiplatform + Compose Multiplatform），并将默认目标替换为自定义主题图片（Hatsune Miku），同时支持 **Android / Desktop (JVM) / Web (`wasmJs`)**。

---

## 1. 目标图片与预设资源替换（去 Obama 化）

- [ ] **制作默认目标图与权重图**
  - [ ] 准备 `256x256` 正方形默认目标图 `target256.png`（替换原 Obama 图）
  - [ ] 准备对应的 `256x256` 像素权重图 `weights256.png`（读取红色通道 `R` 值 `0..255` 作为像素重要性权重；主视觉五官/轮廓调亮、背景压暗；若希望全图均匀权重可临时使用全白图）
- [ ] **自定义目标图能力**
  - [ ] 在生成设置页同时支持更换 **Source（源图）** 和 **Target（目标图）**，以及各自的裁剪/缩放偏移参数（`CropScale`：`scale`、`x`、`y`）
  - [ ] 使用自定义 Target 时默认走均匀权重（每像素 `255`），保留进阶可选权重图扩展位
- [ ] **内置开屏预设**
  - [ ] 为 Hatsunemify 重新计算并生成新的内置预设（源图 + `assignments` 映射表），放入 `shared/src/commonMain/composeResources`

---

## 2. KMP 核心模块拆分（对齐现有工程结构）

### 2.1 `shared/src/commonMain`（跨平台共享）
- [ ] **核心匹配算法移植**
  - [ ] 移植启发式随机交换算法（`process_genetic`）：用 `IntArray` / `FloatArray` / `ByteArray` 等原始类型扁平数组实现，避免对象装箱造成 GC 抖动
  - [ ] 移植最优匹配算法（`process_optimal` / Kuhn-Munkres 匈牙利算法）作为高精低分辨率可选项
  - [ ] 支持可取消信号、进度百分比回调、中间预览图生成
- [ ] **粒子物理模拟（`MorphSim`）**
  - [ ] 移植 `CellBody` 位置/速度/加速度更新与空间邻域网格排斥力计算
  - [ ] 支持正向播放（`source -> target`）、倒放（`reverse`）及状态重置
- [ ] **Compose Multiplatform UI**
  - [ ] 顶部控制栏：播放/重新播放、Reverse 切换、预设选择、新建变形、保存 GIF
  - [ ] 生成设置弹窗：源图与目标图选图/裁剪预览、叠加半透明预览、分辨率（`64..256`）、`proximity_importance`、算法选择
  - [ ] 计算进度弹窗（带实时预览与取消按钮）

### 2.2 平台适配层（`expect / actual`）
- [ ] **Web 端后台线程（`wasmJsMain` + `webApp`）**
  - [ ] **必须将像素匹配计算放入 Web Worker**：Compose 协程默认跑在浏览器主线程，直接计算会卡死页面；需独立 Worker 入口并通过 `postMessage` 回传进度、预览帧与最终 `assignments`
- [ ] **图片选图、解码与缩放**
  - [ ] 统一文件选择（如 FileKit 或各平台原生 Picker）
  - [ ] 各平台图片解码与等比缩放（限制最大输入尺寸如 `512px`，输出 `sidelen x sidelen` RGB 数据）
- [ ] **本地持久化与 GIF 导出**
  - [ ] 保存用户生成的自定义预设（Desktop/Android 落盘，Web 端存 IndexedDB / LocalStorage）
  - [ ] GIF 导出管线（调色板量化 + LZW 编码，或 Web 端桥接轻量 JS GIF 库）

---

## 3. GPU Voronoi 跳洪算法（JFA）渲染方案选型

原版 `obamify` 的流体画面并非 CPU 绘制，而是基于 4 个 WGSL 着色器做多 Pass 离屏渲染：
1. `clear.wgsl`：全屏清空 ID 纹理为 `0xFFFFFFFF`
2. `seed.wgsl`：以 `POINT_LIST` 拓扑按 `vertex_index` 绘点，将每个粒子的 ID 写入起始纹理
3. `jfa.wgsl`：双纹理乒乓迭代 `log2(width)` 次，传播最近种子 ID
4. `shade.wgsl`：按最终 ID 查颜色表纹理输出 RGBA 图像

### 技术路线评估与决策
- [ ] **首选方案：`wgpu4k`（或自挂 `wgpu-native` + WebGPU）**
  - [ ] 直接复用原项目 4 个 `.wgsl` 着色器，几乎无需重写着色器代码，也不用手搓上千行原生 Vulkan 样板代码
  - [ ] `wgpu4k` 可直接在 `commonMain` 统一对接：Desktop JVM（FFM 调 `wgpu-native`）、Android（JNI 调原生 Vulkan 后端）、Web（浏览器 `navigator.gpu` WebGPU API）
  - [ ] **注意事项**：`wgpu4k` 在网页端走的是 **WebGPU**，不支持自动回退到 WebGL2；若需兼容旧手机浏览器 / 低版本 WebView，需在网页端额外补一套 **WebGL2（GLSL ES 3.00）** 兜底渲染器
- [ ] **备选方案：原生 Vulkan（仅作为特定需求备选）**
  - [ ] Desktop JVM 可直接用 LWJGL（`lwjgl-vulkan`）或 JDK FFM 写，但 Android 无法复用 LWJGL
  - [ ] Android Java/Kotlin 层无官方 Vulkan API，必须用 **C/C++ 写离屏渲染核再通过 JNI 挂载**（可与 Desktop 复用同一份 `.so`/`.dll`）
  - [ ] **浏览器不支持原生 Vulkan**，即使原生端写 Vulkan，网页端依然必须另写 WebGPU 或 WebGL2

---

## 4. Compose UI 整合与内存拷贝延迟优化

Compose Multiplatform 基于 Skia/Skiko 渲染 UI，而 `wgpu4k` / `wgpu-native` 拥有独立的图形上下文，两种整合方式及性能目标如下：

### 方案 A：离屏渲染 + 异步回读给 Compose `ImageBitmap`（推荐优先验证，开发最省事）
实质是 `GPU(wgpu) -> CPU -> GPU(Skia)` 搬运。做好以下优化后，主线程搬运耗时目标可压到 **原生端 `0.5 ~ 2 ms`**、**网页端 `2 ~ 5 ms`**（`512x512` 约 `2~3 ms`）：

- [ ] **双缓冲乒乓 Staging Buffer（消除 GPU 管线停顿，最关键）**
  - [ ] 预先创建 2 个可复用 `MAP_READ | COPY_DST` Buffer（A 和 B），严禁每帧临时 `createBuffer`
  - [ ] 第 `N` 帧 GPU 渲染并拷贝至 Buffer A，同时 CPU 异步读取第 `N-1` 帧已 `mapAsync` 就绪的 Buffer B（仅 1 帧延迟约 16ms，流体动画肉眼无感，彻底避免阻塞等待）
- [ ] **渲染宽度取 64 的倍数（消除逐行拆包开销）**
  - [ ] `wgpu`/WebGPU 强制要求行对齐为 `256` 字节；宽度设为 `512`（`2048 B/row`）、`768`（`3072 B/row`）或 `1024`（`4096 B/row`）时行填充为 `0`
  - [ ] 映射出的内存即为连续紧凑 RGBA 数组，可整块拷贝，无需循环逐行剔除 padding
- [ ] **控制离屏分辨率为 `512x512`（1 MB）或 `768x768`（2.25 MB）**
  - [ ] 相比 `2048x2048`（16 MB）减少 8~16 倍拷贝量；在 Compose 显示阶段使用双线性缩放放大至控件尺寸即可

### 方案 B：零拷贝直出（`0 ms` CPU-GPU 回读，按平台叠加）
若高分辨率（`1024x1024`+）下网页端回读出现掉帧，再切换为平台视图叠加：
- [ ] **Web 端**：HTML 页面中将 WebGPU `<canvas>` 放在底层、Compose `<canvas>` 放在上层，动画显示区域背景保持透明，图像全程不离开显存
- [ ] **Android / Desktop**：Android 侧使用 `AndroidView` + `SurfaceView` 绑定原生 Surface；Desktop 侧使用独立原生 Surface 或共享纹理

---

## 5. 里程碑建议

- [ ] **M1**：在 `shared/commonMain` 跑通 `process_genetic` + `MorphSim` 单元测试（对比原 Rust 版输入输出一致性）
- [ ] **M2**：在 `shared` 接入 `wgpu4k`，用 `512x512` 离屏双缓冲跑通 4 个 `.wgsl` Pass，先在 Desktop / Web 端渲染出静态 Voronoi 结果并测出单帧回读耗时
- [ ] **M3**：补齐 `webApp` 的 Web Worker 计算链路 + Compose 主界面 + 自定义图片替换（Target 默认换成 Hatsune Miku）
- [ ] **M4**：补齐 Android 端选图/真机适配与 GIF 导出功能
