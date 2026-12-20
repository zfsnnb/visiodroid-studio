# VisioDroid Studio（开源版）

<p align="center">
  <b>在 Android 设备上直接开发、预览并打包 Web / Node.js / PHP 应用的移动端 IDE</b><br/>
  <sub>GPL-3.0-only · 无需电脑 · 随时随地写代码并产出 APK</sub>
</p>

<p align="center">
  <img src="docs/screenshots/03-home.png" width="30%" alt="项目主页" />
  <img src="docs/screenshots/04-settings.png" width="30%" alt="设置" />
  <img src="docs/screenshots/01-onboarding-splash.png" width="30%" alt="启动页" />
</p>

## 应用截图

| 项目主页 | 设置 | 侧边导航 |
|---|---|---|
| ![](docs/screenshots/03-home.png) | ![](docs/screenshots/04-settings.png) | ![](docs/screenshots/05-drawer.png) |

| 开发者工具箱 | 新建项目 | 启动页 |
|---|---|---|
| ![](docs/screenshots/06-toolbox.png) | ![](docs/screenshots/07-new-project.png) | ![](docs/screenshots/01-onboarding-splash.png) |

| 项目列表 | 代码编辑器 | 文件树 |
|---|---|---|
| ![](docs/screenshots/08-project-list.png) | ![](docs/screenshots/09-editor.png) | ![](docs/screenshots/10-editor-files.png) |

## 功能一览

### 1. 代码编辑（宿主 `soraX/` + `app`）

- 编辑器内核基于 **sora-editor**（`soraX/editor`）：多标签页、撤销/重做、搜索替换、括号补全与自动缩进。
- **TextMate 语法高亮**：`soraX/language-textmate` + `soraX/oniguruma-native`（原生正则引擎），覆盖 Web / PHP / Node 与配置文件。
- **LSP 语言服务**：`soraX/editor-lsp`，代码补全、诊断提示、跳转定义等。
- 文件树与多文件管理：新建/重命名/删除/导入导出；`project.json` 与 `project_config.json` 双层配置。

### 2. 项目类型（`ProjectType` / `ProjectCreator`）

- **Web 项目**：HTML / CSS / JS，支持伪静态（`webSourcePath`、`entryFileName`）。
- **Node.js 项目**：内嵌 Node 运行时（`libvds_node_embed.so`、`node/NodeRuntimeManager`）。
- **PHP 项目**：内置 PHP 8.2 运行时（`libphp-8.2.8.so`，端口 5511，可选数据库）。
- **混合项目**：Web + PHP + Node 同工程，可切换入口与路由。
- 一键创建：内置模板、默认 `web` 目录、自动生成入口文件。

### 3. 终端与环境（`features/terminal` + `AcsEnvironmentManager`）

- **PRoot + Ubuntu** 终端：`libproot.so`、`libtermux.so`，支持 `apt / pip / npm`。
- RootFS 多级下载回退（中科大 → 华为云 → 阿里云 → GitHub），支持断点续装。
- 内置系统 CA 证书包 `cacert.pem`，HTTPS 源可直接 `apt install`。
- **自托管组件安装**：JDK 21、Android SDK、NDK、CMake、Gradle 等构建依赖在应用内按需安装（`AcsSelfHostedEnvironmentInstaller`、`EnvironmentComponentManager`）。
- 终端保活：前台服务 + 悬浮窗保活（`OverlayKeepAliveService`、`KeepAliveHelper`）。

### 4. 本地预览（`LocalServer.kt`）

- 回环 `127.0.0.1` HTTP 服务：动态端口、伪静态、PHP/Node 代理。
- 缓存策略：ETag + `304 Not Modified`、HTML/JS/CSS `no-cache`、图片/字体 `immutable`。
- 悬浮窗口预览（`FloatingWebWindowManager`），边写边看。

### 5. 打包出 APK（`ApkBuilder` + `ShellSourceProjectGenerator`）

- **两种打包模式**：编译打包（编译生成壳工程）与普通打包（套壳）。
- 设备内自动生成 Gradle 工程（`GradleProjectBuilder`）、图标/启动图（`BrandingImageCropper`）、包名/版本/ABI/权限配置。
- **签名**：`jarsigner` / `apksigner` 方案 v1/v2/v3/v4（`ApkSigningScheme`、`ZipAligner`、`StreamingZipAligner`），新建/导入/校验 keystore（`SigningKeystoreValidator`、`SigningFieldValidation`）。
- **构建辅助**：构建堆按机型自适应（`BuildHeapAdvisor`）、后台构建 + 通知（`BackgroundBuildManager`）、失败产物诊断（`BuildFailureArtifact`）、二进制 AXML 补丁（`BinaryAxmlPatcher`）。
- **数据库快照**（`DatabaseSnapshotBuilder`）随包携带初始数据；生成后可直接安装（`ApkInstallHelper`）。
- 开源版资源以**明文**打包，不含加密与保护链。

### 6. 开发者工具箱（40+ 工具，`ui/tools/DeveloperToolboxScreen`）

| 分类 | 工具 |
|---|---|
| 编码 | Base64 / Base64URL / Base32 / Base58 / Hex↔UTF-8 / URL 编解码 / Unicode / HTML 实体 |
| 数据处理 | JSON 格式化与校验 / JSONPath / JSON Pointer / JSON 键排序 / JSON Lines / `.env` 转换 / Cookie 解析 / Query String / HTTP 头 / MIME |
| 加密与校验 | JWT 解析 / HMAC / AES-GCM / PBKDF2 / PEM 密钥解析 / 摘要校验 / CRC32 / Adler32 |
| 文本 | 正则测试 / 文本差异 / 大小写转换 / 空白处理 / 换行符 / 分块 / Markdown 转义 / 字符串转义 / URL 路径规范化 |
| 时间与标识 | 时间戳 / 时区 / 日期 / UUID / ULID / Nano ID / 随机串 |
| 网络 | IPv4 CIDR / IPv6 / URL 分析 / User-Agent 摘要 / HTTP 状态码 / 证书 |

### 7. 其他

- **MCP 服务**：内置 MCP Server（`mcp/`），可向外部 AI 客户端暴露工程与文件能力。
- **多主题**：Material 3 深浅色主题、编辑器配色。
- 首启引导与隐私协议、权限向导（`OnboardingScreen`、`PrivacyPolicyScreen`、`PermissionSelectionDialog`）。

## 开源版与商业版的区别

本仓库**不包含**以下商业模块，只保留空接口与占位实现，界面入口默认空白、不联网：

- 账号体系（登录、注册、会员、积分、签到、邀请、云备份）
- 排行榜、意见反馈、公告内容
- 广告 SDK（穿山甲 / 优量汇 / 百度 / 快手等聚合渠道）
- 支付与订单
- 资源加密与运行时保护链（AES-GCM、密钥派生、壳端解密、原生 guard）
- 官方更新服务与赞赏渠道

更新、公告、赞赏可按 `docs/` 说明自行对接。

## 快速开始（两种构建方式）

### 方式一：在 Android 手机 / 平板的 IDE 内直接构建（推荐给普通用户）

适合没有电脑的场景，应用自带工具链管理：

1. **安装 APK**：从本仓库 Releases 下载 `VisioDroidStudio-OpenSource-1.0.54.apk` 安装（需 Android 8.0+，arm64-v8a）。
2. **首次启动**：
   - 按引导同意隐私协议；
   - 授予「所有文件访问权限」（用于项目目录与安装产物）；
   - 开启「安装未知应用」（用于安装打出的 APK）；
   - 建议开启悬浮窗权限（预览浮窗、保活）。
3. **安装构建环境（应用内自动完成）**：
   - 进入「设置 → 终端环境 / 构建环境」，首次会根据设备架构下载 Ubuntu RootFS（下载顺序：中科大 → 华为云 → 阿里云 → GitHub 自动回退）；
   - 构建组件（OpenJDK 21、Android SDK cmdline-tools、platforms/android-36、build-tools、NDK、CMake、Gradle 等）在首次打包时由应用按需安装到应用私有目录；
   - 若某组件下载失败，重新进入「设置 → 构建环境」点重试即可，已完成的组件不会重复下载。
4. **创建项目**：首页右下角 `+` → 选择 Web / Node / PHP 类型，填写项目名与版本号 → 一键创建 → 进入编辑器。
5. **开发与预览**：编辑代码后点运行，本地服务在 `127.0.0.1` 随机端口启动，可直接浏览器预览或浮动窗预览。
6. **打包 APK**：
   - 进入「打包」页，选择打包模式（编译打包 / 普通打包）与签名（可用应用内生成的调试签名或导入自有 keystore）；
   - 后台构建，完成后给出 APK 路径并可一键安装；
   - 构图失败会输出日志与内存建议（`BuildHeapAdvisor` 会根据整机内存自动调整堆）。
7. **开源版说明**：不再有账号/排行榜/广告/云备份/资源加密；更新与赞赏为空接口，见 `docs/`。

### 方式二：在电脑上用 Android Studio / Gradle 构建

#### 环境要求

| 组件 | 版本 / 说明 |
|---|---|
| JDK | 21（`JAVA_HOME` 指向 JDK 21；AGP 要求 ≥17，Gradle 9 要求 17+） |
| Android SDK | `compileSdk = 36`，`buildTools 36.0.0`，`platforms;android-36` |
| NDK | 仅原生模块（终端/oniguruma 等）需要；未安装 NDK 时原生相关任务会失败，请安装 NDK r27+ 并配上 CMake |
| CMake | 3.22+（NDK 自带版本即可） |
| Gradle | 使用仓库自带 wrapper（`gradlew` / `gradlew.bat`），无需单独安装 |

#### 配置 SDK 路径（三选一）

1. 环境变量：`ANDROID_HOME` / `ANDROID_SDK_ROOT` 指向 SDK 目录（如 `D://sdk`）；
2. 在仓库根目录或 `host/` 下新建 `local.properties`：
   ```properties
   sdk.dir=D:////sdk
   ```
3. 在 `host/` 下用 `ANDROID_HOME` 的 IDE（Android Studio）打开会自动生成 `local.properties`。

注意：`local.properties` 已被 `.gitignore` 忽略，不要提交。

#### 构建命令

```bash
cd host

# 调试包（调试签名，直接安装）
./gradlew :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk

# 正式包（需要在 host 下配置签名，见下）
./gradlew :app:assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk

# 只编译 Kotlin 快速验证
./gradlew :app:compileDebugKotlin

# 清理
./gradlew clean
```

Windows 用 `gradlew.bat` 替代 `./gradlew`。

#### 正式签名配置

`host/` 下新建 `keystore.properties`（不要提交）或在命令行传入：

```properties
VDS_RELEASE_STORE_FILE=E:////keys////my-release.jks
VDS_RELEASE_STORE_PASSWORD=你的store密码
VDS_RELEASE_KEY_ALIAS=your_alias
VDS_RELEASE_KEY_PASSWORD=你的key密码
```

未配置时可以使用仓库生成的调试签名构建（仅测试用，不能上架）；发布请务必使用自己的 keystore。
本仓库**不包含**原发布者的 `vds-release.jks`。

#### 常见构建问题

| 现象 | 处理 |
|---|---|
| `SDK location not found` | 检查 `local.properties` 的 `sdk.dir` 或 `ANDROID_HOME` |
| `Unsupported class file major version` | 用 JDK 21 启动 Gradle：`JAVA_HOME` 设为 JDK 21 |
| NDK/CMake 相关任务失败 | 安装 NDK 与 CMake，或确认 `sdk.dir` 下 `ndk/` 存在对应版本 |
| 内存不足 / `read interrupted` | 给 Gradle 加 `-Dorg.gradle.jvmargs=-Xmx4g`，关闭其他应用 |
| 首次构建很慢 | 需要下载 Gradle 依赖与 NDK 产物，属正常现象 |

### 可配置项

`host/app/src/main/kotlin/com/zfsn/visiodroidstudio/OpenSourceConfig.kt`：

| 常量 | 作用 | 默认 |
|---|---|---|
| `HOMEPAGE` | 项目主页 / 仓库地址 | 本仓库 |
| `UPDATE_ENDPOINT` | 更新接口（留空=不启用） | 空 |
| `AUTHOR_QQ` | 联系作者 QQ（留空=不显示） | 空 |
| `DONATE_TEXT` | 赞赏页说明文字 | 空（用默认文案） |
| `DONATE_URL` | 赞赏链接（留空=不显示按钮） | 空 |

## 目录结构

```
host/                 宿主 IDE（Android 应用）
  app/                主模块：编辑器、终端、打包、设置
    src/main/assets/shell-source   编译端内置的壳工程（与 shell-standalone 同源）
  features/terminal   终端模块（PRoot / Ubuntu 环境）
  core/               公共库
  soraX/              编辑器内核（基于 sora-editor，LGPL-2.1）
shell-standalone/     独立壳工程（普通打包模式使用）
docs/                 对接文档
  UPDATE_INTEGRATION.md   更新 / 公告接口契约
  DONATE_INTEGRATION.md   赞赏 / 联系方式对接
  screenshots/            应用截图
```

## 对接文档

- 更新与公告：`docs/UPDATE_INTEGRATION.md`
- 赞赏与联系方式：`docs/DONATE_INTEGRATION.md`

## 许可证与第三方

- 本项目整体采用 **GPL-3.0-only**，见 `LICENSE`。
- 第三方组件版权与协议见 `NOTICE`、`host/LICENSES/`、`host/LICENSES_ZH/`。
- 仓库自带 `debug.p12` 为 Android 默认调试证书，非发布密钥；发布签名文件请勿提交。

## 贡献

提交前请确保：

1. `./gradlew :app:compileDebugKotlin` 通过；
2. 不引入闭源二进制（商业 SDK、私有 keystore、服务端密钥）；
3. 新增文件带 SPDX 标识：`// SPDX-License-Identifier: GPL-3.0-only`。
