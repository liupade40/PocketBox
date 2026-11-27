# 微盒（PocketBox）

**微盒（PocketBox）** 是一款专为 Android 打造的纯本地 HTML 小工具管理与沉浸式运行容器。  
把零散的 `.html` 单文件或 `.zip` 网页工具包统一收纳到手机里，像原生小应用一样分类管理、离线运行、独立隔离存储，并随时在线编辑与调试。

---

## 核心特性

- **多种导入与原位更新**
  - 支持导入本地 `.html` / `.htm` 单文件与 `.zip` 多文件网页工具包（基于 Android 系统文件选择器 SAF，无需申请存储权限）。
  - 支持**从 URL 链接下载导入**：粘贴公网 HTTPS 的 `.html` 或 `.zip` 直链（自动识别 GitHub 文件链接并转为 Raw 直链，也支持直接从其他应用分享链接导入），自动下载到本地沙盒离线运行，并记住来源地址。
  - 支持从文件管理器、浏览器、聊天软件通过「打开方式 / 分享」直接导入文件、链接或 HTML 文本。
  - 支持直接粘贴代码创建小工具，并支持对已有工具进行**原位更新**（支持一键从原 URL 链接拉取新版、重新选择本地文件或粘贴代码，替换包的同时保留名称、标签、置顶状态与本地缓存数据）。
- **独立沙盒与现代前端 SPA 兼容（React / Vue / Angular）**
  - 为每个工具分配独立的虚拟 HTTPS 域（`https://t-<id>.tool.local/`），各自的 `localStorage` 与运行缓存完全隔离、互不干扰。
  - 直接支持将 React / Vue / Angular / Vite 等框架打包的 `dist` 目录压缩为 `.zip` 导入：自动剥离外层目录，完整支持 ES Module（`type="module"`）、绝对根路径资源（`/assets/...`）、WebAssembly（`.wasm`）与常见字体/媒体资源。
  - 内置 **SPA History 路由回退**：无论是 Hash 路由还是 HTML5 History 路由（如 React Router、Vue Router、Angular Router），在子路由下跳转或刷新都会自动回退到入口 `index.html`，不再出现 404 白屏。
  - 禁用 `file://` 与 `content://` 访问，内置路径越界与 Zip-Slip / Zip-Bomb 防护。
- **离线优先与完整原生跨域代理（CORS）**
  - 默认开启「纯离线模式」，自动拦截外部网络请求。
  - 可按单个工具关闭纯离线模式并开启**跨域代理开关**：原生层自动处理 `OPTIONS` 预检并代理公网 HTTPS 请求，同时兼容标准 `fetch()` 与 `XMLHttpRequest`（覆盖 Axios、Angular `HttpClient`、jQuery 等，支持 `GET / POST / PUT / PATCH / DELETE / HEAD` 及文本/JSON/二进制请求体）。
  - 内置 SSRF 安全防护，自动拦截内网、本机与明文 HTTP 请求。
- **原生离线语音合成支持（Web Speech TTS）**
  - 自动为 Android WebView 注入 `window.speechSynthesis` / `SpeechSynthesisUtterance` 兼容层，桥接系统原生离线 TTS 语音引擎，使单词记忆卡、语音播报类 HTML 工具可直接发声。
- **沉浸式运行与悬浮调试台**
  - 支持全屏沉浸模式、桌面视图切换与可拖拽贴边悬浮控制球。
  - 内置 **Console 控制台抽屉**：实时捕获 `log / info / warn / error` 日志、显示错误数量角标、支持日志筛选与复制，并支持在运行中直接执行 JS 表达式调试。
- **内置多文件源码编辑器**
  - 支持查看与编辑单文件或 `.zip` 包内的多文件源码（HTML / CSS / JS 等），提供行号、关键词查找、撤销/重做、自动换行以及「保存并运行」。
- **极简卡片工作台**
  - 支持分类筛选、置顶收藏、模糊搜索、多种排序方式，以及浅色 / 深色 / 跟随系统主题切换。
  - 支持将任意小工具一键导出或分享为 `.html` / `.zip` 文件。

---

## 内置离线小工具

首次启动即内置 4 款零依赖离线 HTML5 小工具，开箱即可体验：

1. **番茄专注钟**：自定义专注时长与本地专注次数统计。
2. **JSON 工作台**：离线格式化、压缩、键值统计与语法定位，一键复制结果。
3. **草稿计算与换算**：多行表达式实时运算，以及长度、重量、温度、存储单位互转。
4. **随手涂鸦白板**：触控响应 HTML5 画板，支持调色、橡皮擦、撤销与图片导出。

---

## 技术栈

- **语言与界面**：Kotlin、Jetpack Compose、Material Design 3
- **本地存储**：Room Database（工具元数据）+ Jetpack DataStore（主题与排序偏好）
- **运行容器**：Android WebView + 自定义虚拟域拦截器（`VirtualOriginInterceptor`）+ 原生 CORS 代理桥 + 原生 `TextToSpeech` 桥
- **文件交互**：Storage Access Framework（SAF）+ `FileProvider`（零存储权限导入/导出）

---

## 获取 APK 与自动构建

### 方式一：直接下载（GitHub Releases）

本仓库已配置 GitHub Actions 自动化工作流（`.github/workflows/release-debug-apk.yml`）：

- 每次向 `main` 或 `master` 分支推送代码时，会自动递增 APK 版本号（`versionCode` 自动加 1、`versionName` 自动递增为 `1.0.1`、`1.0.2`…），并按 `debug-v1`、`debug-v2`… 标签发布到仓库 **Releases**（文件名：`PocketBox-debug-vN.apk`）。
- 工作流优先使用仓库内的 `debug.keystore.base64`（或 GitHub Secret `DEBUG_KEYSTORE_BASE64`）保持签名一致，确保每次新包都可以直接覆盖升级而不丢失本机数据。
- 也可以在仓库的 **Actions → Build & Release Debug APK** 页面手动点击 **Run workflow** 触发构建，每次构建产物同时在 Actions Artifacts 中保留 30 天。

### 方式二：本地构建

**环境要求**：JDK 21、Android SDK（API 36.1）、Gradle 9.3.1。

```bash
# 1. 还原调试签名文件（确保与自动构建的 Debug APK 签名一致，可覆盖安装）
tr -d '\r\n ' < debug.keystore.base64 | base64 -d > debug.keystore

# 2. 编译 Debug APK
gradle :app:assembleDebug
```

编译完成后，APK 位于：`app/build/outputs/apk/debug/app-debug.apk`。

---

## 项目目录结构

```text
├── .github/workflows/
│   └── release-debug-apk.yml        # GitHub Actions 自动构建与发布 Debug APK
├── app/src/main/java/com/example/
│   ├── MainActivity.kt              # 入口、导航与 SAF / Intent 接入
│   ├── data/
│   │   ├── db/                      # Room 数据库与 DAO
│   │   ├── model/                   # 数据模型与状态定义
│   │   ├── prefs/                   # DataStore 偏好设置
│   │   ├── repository/              # 工具仓库层
│   │   └── storage/                 # 工具包沙盒管理、导入导出与内置小工具
│   ├── runner/
│   │   ├── VirtualOriginInterceptor.kt  # 独立虚拟域拦截与离线沙盒
│   │   ├── CorsProxyClient.kt           # SSRF 防护的原生 HTTPS 代理
│   │   ├── PocketBoxCorsBridge.kt       # WebView fetch/XHR 跨域桥
│   │   └── PocketBoxTtsBridge.kt        # Web Speech API → Android TTS 桥
│   ├── ui/
│   │   ├── workbench/               # 主工作台与导入/更新/编辑弹窗
│   │   ├── runner/                  # 沙盒运行容器、悬浮条与 Console 抽屉
│   │   ├── editor/                  # 多文件源码编辑器
│   │   ├── components/              # 图标徽章与快速提示组件
│   │   └── theme/                   # Material 3 主题与字体配置
│   └── viewmodel/                   # Workbench 与 Runner/Editor ViewModel
└── gradle/libs.versions.toml        # 依赖版本目录
```
