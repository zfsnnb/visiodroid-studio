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

| 设置（下半：关于/隐私/赞赏/更新） | 赞赏与致谢（空名单） | 关于我们 |
|---|---|---|
| ![](docs/screenshots/11-settings-more.png) | ![](docs/screenshots/12-donate.png) | ![](docs/screenshots/13-about.png) |

| 关于-联系与交流群 | 构建环境 / 运行时下载 | 终端设置 |
|---|---|---|
| ![](docs/screenshots/14-about-contact.png) | ![](docs/screenshots/15-build-environment.png) | ![](docs/screenshots/16-terminal-settings.png) |

| 软件更新（空接口） | 隐私政策 |
|---|---|
| ![](docs/screenshots/17-update.png) | ![](docs/screenshots/18-privacy.png) |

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

### 方式一：在 Android 手机 / 平板上的设备端 IDE 中构建**本项目**（和电脑同一套 Gradle 流程）

本项目本身是一个标准 Gradle/Android 工程，不依赖电脑：只要设备端 IDE 能提供 JDK 21 + Android SDK 36 + NDK，就能像在电脑上一样克隆仓库、同步 Gradle、编译出 APK（注意：这里说的是「构建 VisioDroid Studio 这个工程」，不是用它里面"创建项目"的功能）。

#### 1. 设备要求

| 项 | 建议 |
|---|---|
| 架构 | arm64-v8a（绝大多数 2020 年后机型） |
| 系统 | Android 8.0+ |
| 内存 | ≥ 6 GB（8 GB 更稳），Gradle 建议 `-Xmx2g ~ 3g` |
| 存储 | 预留 ≥ 8 GB（SDK/NDK/Gradle 缓存 + 构建产物） |
| 网络 | 首次需联网下载 Gradle 依赖、SDK/NDK 组件 |

#### 2. 安装设备端 IDE

- 推荐 **AndroidIDE**（开源，arm64，内置终端 + Gradle 支持 + JDK/SDK 管理器），或其它能在 Android 上运行 Gradle 构建的 IDE/Termux+Gradle 方案；
- 安装后首次启动，让 IDE 初始化其私有目录下的工具链（JDK、Android SDK）。

#### 3. 在 IDE 内补齐构建环境（和电脑一样）

| 组件 | 版本 | 说明 |
|---|---|---|
| JDK | 21 | 在 IDE 的 SDK/JDK 管理里选择或下载 OpenJDK 21，并设为 Gradle JDK |
| Android SDK Platform | `platforms;android-36` | `compileSdk = 36`，必须安装 |
| Build-Tools | `36.0.0` | 打包资源/AAPT2 需要 |
| Platform-Tools | 最新 | adb 等 |
| NDK | 27.x（r27+） | 工程含 `soraX/oniguruma-native`、`terminal` 等原生模块，不装 NDK 会编译失败 |
| CMake | 3.22+ | 同上 |

#### 4. 获取源码并构建

```bash
# 在 IDE 终端（或 Termux）里
git clone https://github.com/zfsnnb/visiodroid-studio.git
cd visiodroid-studio/host

# 若 IDE 未自动生成，手动写入 SDK 路径（替换为 IDE 里的实际路径）
# echo "sdk.dir=/data/user/0/<ide包名>/files/sdk" > local.properties

./gradlew :app:assembleDebug
```

1. **用 IDE 打开 `host/` 目录**（不是仓库根目录 —— 仓根没有 Gradle 设置文件，`host/` 才是宿主主工程）；
2. 等待 Gradle Sync 完成，IDE 会读取/生成 `host/local.properties`；
3. 首次构建会下载依赖并编译原生库，耗时可到 10–20 分钟，期间不要锁屏/杀后台；
4. 产物：`host/app/build/outputs/apk/debug/app-debug.apk`，可直接安装；
5. 正式包：在 `host/` 下准备 `keystore.properties`（见方式二）后执行 `./gradlew :app:assembleRelease`。

#### 5. 设备端常见问题

| 现象 | 处理 |
|---|---|
| `SDK location not found` | 检查 `host/local.properties` 的 `sdk.dir`，或给 Gradle 传 `-Pandroid.injected.sdk.dir=...` |
| 原生任务失败（CMake/NDK） | 确认已装 NDK 27+ 与 CMake，并重启 IDE 让 Gradle 重新探测 |
| OOM / 构建被系统杀 | 在 `host/gradle.properties` 设 `org.gradle.jvmargs=-Xmx2048m -XX:MaxMetaspaceSize=768m`，并开启 IDE 的前台保活/关闭省电限制 |
| 首次同步慢 | 正常（要下依赖）；可连 Wi-Fi 并保持屏幕常亮 |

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
- 运行时 / 工具链下载地址与自托管：`docs/RUNTIME_HOSTING.md`

## 许可证与第三方

- 本项目整体采用 **GPL-3.0-only**，见 `LICENSE`。
- 第三方组件版权与协议见 `NOTICE`、`host/LICENSES/`、`host/LICENSES_ZH/`。
- 仓库自带 `debug.p12` 为 Android 默认调试证书，非发布密钥；发布签名文件请勿提交。

## 贡献

提交前请确保：

1. `./gradlew :app:compileDebugKotlin` 通过；
2. 不引入闭源二进制（商业 SDK、私有 keystore、服务端密钥）；
3. 新增文件带 SPDX 标识：`// SPDX-License-Identifier: GPL-3.0-only`。
