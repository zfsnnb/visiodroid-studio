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

| 开发者工具箱（40+ 工具） | 新建项目 | 启动页 |
|---|---|---|
| ![](docs/screenshots/06-toolbox.png) | ![](docs/screenshots/07-new-project.png) | ![](docs/screenshots/01-onboarding-splash.png) |

| 项目列表 | 代码编辑器 | 文件树 |
|---|---|---|
| ![](docs/screenshots/08-project-list.png) | ![](docs/screenshots/09-editor.png) | ![](docs/screenshots/10-editor-files.png) |

> 截图均由本仓库开源版 APK 在 Android 模拟器实测截取。

## 功能一览

| 模块 | 说明 |
|---|---|
| 代码编辑器 | 基于 sora-editor 内核，支持语法高亮、代码补全、LSP（内置 TextMate 与 oniguruma 引擎） |
| 多语言项目 | Web（HTML/CSS/JS）、Node.js、PHP、混合项目，本地静态/动态预览 |
| 内置终端 | PRoot + Ubuntu 环境，apt/pip 可用，内置系统 CA 证书 |
| 本地预览服务 | 内置 HTTP 服务器（端口回环），支持 304/ETag 缓存与伪静态 |
| 一键打包 APK | 在设备上直接生成壳工程并调用 Gradle 构建，产出可安装 APK |
| 开发者工具 | JSON / Base64 / JWT / AES-GCM / PBKDF2 / 正则 / 时间戳等 40+ 实用工具 |
| 主题 | Material 3 深浅色主题 |

## 开源版与商业版的区别

本仓库**不包含**以下商业模块，只保留空接口与占位实现，界面入口默认空白、不联网：

- 账号体系（登录、注册、会员、积分、签到、邀请、云备份）
- 排行榜、意见反馈、公告内容
- 广告 SDK（穿山甲 / 优量汇 / 百度 / 快手等聚合渠道）
- 支付与订单
- 资源加密与运行时保护链（AES-GCM、密钥派生、壳端解密、原生 guard）
- 官方更新服务与赞赏渠道

你可以按 `docs/` 中的说明自行对接更新、公告、赞赏等内容。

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
