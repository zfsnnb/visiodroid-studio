# 运行时与分发包下载地址说明（自托管指南）

开源版**不再使用任何私有云盘/个人服务器地址**。以下归档由应用在首次使用对应功能时下载，
原维护者的托管地址已移除，代码中改为**官方公开地址**或**占位符**。部署自己的分发前请先阅读本页。

## 1. 当前代码中的默认地址

| 归档 | 用途 | 默认地址（当前通过） | 是否有公开替代 |
|---|---|---|---|
| `nodejs-mobile-v18.20.4-android.zip` | Node.js 项目运行时（libnode.so 等） | **可用**：`https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/nodejs-mobile-v18.20.4-android.zip`（镜像，失败自动回退 `https://github.com/nodejs-mobile/nodejs-mobile/releases/download/v18.20.4/nodejs-mobile-v18.20.4-android.zip`） | 是，Node.js Mobile 官方 GitHub Release |
| `vds-native-arm64-v8a.zip` | VDS 自研原生扩展（arm64） | **可用**：`https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/vds-native-arm64-v8a.zip`（本仓库 Release 托管，可自建替换） | 原名源归档，已托管 |
| `vds-native-armeabi-v7a.zip` | 同上（armv7） | `https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/vds-native-armeabi-v7a.zip` | 已托管 |
| `vds-native-x86_64.zip` | 同上（x86_64） | `https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/vds-native-x86_64.zip` | 已托管 |
| `lib.zip` | PHP 8.2.8 运行时（`libphp-8.2.8.so`、`libc++_shared.so` 等） | **可用**：`https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/lib.zip`（本仓库 Release 托管） | 已托管 |
| `vds-mariadb-runtime-10.11.4-arm64-v8a.zip` | PHP 项目数据库（MariaDB 运行时） | **可用**：`https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/vds-mariadb-runtime-10.11.4-arm64-v8a.zip`（本仓库 Release 托管，仍可用 `MARIADB_RUNTIME_URL` 覆盖） | 已托管 |
| Ubuntu RootFS | 终端（PRoot）环境 | 公开镜像，见 `terminal/TerminalRootfsSource.kt`（GitHub Xed-Editor / 国内镜像自动回退） | 是 |
| JDK / Android SDK / NDK / Gradle / CMake | 设备内构建工具链 | 公开源，见 `AcsSelfHostedEnvironmentInstaller.kt`（Google / 腾讯云 / 华为云 / jsDelivr / gh-proxy 回退） | 是 |

> 所有运行时归档现已托管在本仓库 **`runtime-v1`** Release（直链格式 `https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/<文件名>`），下载即用；也可按第 3 节改为你自托管地址。

## 2. 覆盖地址（无需改代码）

- **MariaDB**：构建时通过 Gradle 属性或环境变量 `MARIADB_RUNTIME_URL` 覆盖（`host/app/build.gradle.kts`）：
  ```bash
  ./gradlew :app:assembleRelease -PMARIADB_RUNTIME_URL=https://your.host/mariadb/runtime.zip
  ```
- **Node.js 运行时**：应用内「设置 → 终端/Node 运行时」支持自定义 manifest URL 或直接 zip/7z 地址（持久化在 `VisioDroid_Node_Runtime`）。
- **PHP 运行时**：设备内安装脚本支持环境变量 `VDS_CUSTOM_PHP_URL` 覆盖 `lib.zip` 下载地址（`vds-env-install.sh`）。

## 3. 需改代码的地址（自托管后替换）

| 文件 | 常量 | 说明 |
|---|---|---|
| `host/app/src/main/kotlin/com/zfsn/visiodroidstudio/node/NodeRuntimeManager.kt` | `VDS_NATIVE_SO_ARM64_V8A_URL`、`VDS_NATIVE_SO_ARMEABI_V7A_URL`、`VDS_NATIVE_SO_X86_64_URL` | 三个 native 扩展包地址 |
| 同上 | `VDS_NATIVE_SHA256` | 替换归档后需同步更新校验值（或删掉对应校验） |
| `host/app/src/main/kotlin/com/zfsn/visiodroidstudio/PhpRuntimeRepository.kt` | `RUNTIME_URL`（及其 `RUNTIME_SHA256`） | PHP 运行时 `lib.zip` |
| `host/app/src/main/assets/acs-env/scripts/vds-env-install.sh` | `NODE_MIRROR_URL`、三处 `native_url`、`lib.zip` 默认值 | 设备内终端环境安装脚本 |
| `host/app/build.gradle.kts` | `mariadbRuntimeUrlRaw` 的默认 URL | MariaDB 运行时 |

## 4. 自托管建议

- 任意 HTTPS 静态文件服务均可：GitHub Releases、对象存储（COS/OSS/R2）、CDN、自建 Nginx。
- PHP 运行时压缩包需保持内部结构：`lib/libphp-8.2.8.so`、`lib/libc++_shared.so` 等
  （`PhpRuntimeRepository.REQUIRED_ENTRY = "lib/libandroid-support.so"` 用于完整性校验）。
- Node 运行时压缩包需包含 `bin/<abi>/libnode.so`（nodejs-mobile 目录结构）。
- native 扩展三个 zip 解压后放入应用 native 库目录，ABI 分别对应 arm64-v8a / armeabi-v7a / x86_64。
- 原维护者的归档文件**不在本仓库内**；如需这些归档请联系发布者或在社区寻找，本仓库不提供二进制下载。

## 5. 找不到公开源时

- PHP / MariaDB / VDS native 扩展：没有公开的官方 Android 运行时包，属于**自备资源**；
  不配置占位地址时，对应功能在下载阶段会给出失败提示（不影响 Web 项目、编辑器、工具箱等其它功能）。
- Node.js：官方 GitHub Release 可直接使用；若网络无法访问 GitHub，请自建镜像后填入自定义源。
