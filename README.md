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

## 快速开始

环境要求：JDK 21、Android SDK（compileSdk 36）、NDK（仅原生模块需要）。

```bash
cd host
./gradlew :app:assembleDebug      # 调试包
./gradlew :app:assembleRelease    # 正式包（需自备签名）
```

`local.properties` 中的 `sdk.dir` 按本机路径填写，不要提交到仓库。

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
