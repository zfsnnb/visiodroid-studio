# 运行时归档：下载地址与自托管替换说明

开源版所需的 6 个运行时归档**已全部转存到本仓库的 `runtime-v1` Release**，用户可直接下载，
不再依赖任何私有云盘。本文说明：默认地址、如何换成你自己的地址（含占位符写法）、校验值处理。

## 1. 已托管的归档（直接可用）

Release 页面：`https://github.com/zfsnnb/visiodroid-studio/releases/tag/runtime-v1`
直链格式：`https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/<文件名>`

| 文件 | 大小（字节） | SHA-256 | 用途 |
|---|---|---|---|
| `lib.zip` | 26,167,349 | `b6265a72317fca42abde53e05bed7c598c22bb855981ea19455ce0567d7d1391` | PHP 8.2.8 运行时 |
| `vds-native-arm64-v8a.zip` | 42,461,559 | `1039acae15631c5b93cb3d6196995a578b511eaf07a67ee438e6a88e105e0d83` | VDS 原生扩展 arm64 |
| `vds-native-armeabi-v7a.zip` | 41,660,944 | `d8aad6035481c4841e5a18686da5cc8ccde11bd64e1cf108419003630ab907f8` | VDS 原生扩展 armv7 |
| `vds-native-x86_64.zip` | 44,333,391 | `3102d05109fc8bb378628f2058c2d8b3449c54c4d9324e2ba6629258f08b33c9` | VDS 原生扩展 x86_64 |
| `vds-mariadb-runtime-10.11.4-arm64-v8a.zip` | 8,131,095 | `f9caa304a5316ba2196f698d9014574f9126f45693edbc7f494e5195ad4cbbc8` | MariaDB 运行时 |
| `nodejs-mobile-v18.20.4-android.zip` | 57,287,354 | `bd7321eaa1a7602fbe0bb87302df2d79d87835cf4363fbdd17c350dbb485c2af` | Node.js 运行时（与官方原包一致） |

合计 **220,041,692 字节（约 210 MiB）**。

其它公开来源（无需自建）：

| 资源 | 地址 |
|---|---|
| Ubuntu RootFS | `terminal/TerminalRootfsSource.kt` 中的公开镜像（GitHub Xed-Editor，自动回退国内镜像） |
| JDK / Android SDK / NDK / Gradle / CMake | `AcsSelfHostedEnvironmentInstaller.kt`（Google、腾讯云、华为云、jsDelivr、gh-proxy 多级回退） |
| Node.js 官方回退 | `https://github.com/nodejs-mobile/nodejs-mobile/releases/download/v18.20.4/nodejs-mobile-v18.20.4-android.zip` |

## 2. 改成你自己的地址（含“占位符”写法）

### 方式 A：不改代码（推荐先试这个）

| 资源 | 覆盖方式 |
|---|---|
| MariaDB | 构建时传 Gradle 属性或环境变量：`./gradlew :app:assembleRelease -PMARIADB_RUNTIME_URL=https://你的域名/mariadb/runtime.zip` |
| Node.js | 应用内「设置 → 终端 / Node 运行时」填自定义 manifest JSON 或直接 zip/7z 地址（持久化在 `VisioDroid_Node_Runtime`） |
| PHP | 设备内安装脚本读取环境变量 `VDS_CUSTOM_PHP_URL`，填你的 `lib.zip` 地址 |

### 方式 B：改代码里的默认值

| 文件 | 要改的常量 / 位置 |
|---|---|
| `host/app/src/main/kotlin/com/zfsn/visiodroidstudio/node/NodeRuntimeManager.kt` | `NODEJS_MOBILE_ANDROID_ZIP_URL`、`VDS_NATIVE_SO_ARM64_V8A_URL`、`VDS_NATIVE_SO_ARMEABI_V7A_URL`、`VDS_NATIVE_SO_X86_64_URL` |
| 同上 | `VDS_NATIVE_SHA256`（替换归档后必须同步，否则校验失败） |
| `host/app/src/main/kotlin/com/zfsn/visiodroidstudio/PhpRuntimeRepository.kt` | `RUNTIME_URL`、`RUNTIME_SHA256` |
| `host/app/src/main/assets/acs-env/scripts/vds-env-install.sh` | `NODE_MIRROR_URL`、三处 `native_url`、`lib.zip` 默认值 |
| `host/app/build.gradle.kts` | `mariadbRuntimeUrlRaw` 的默认地址 |

#### 写法 1：换成你自己的真实地址

```kotlin
const val VDS_NATIVE_SO_ARM64_V8A_URL = "https://cdn.example.com/vds/vds-native-arm64-v8a.zip"
```

```bash
# vds-env-install.sh
native_url="https://cdn.example.com/vds/vds-native-arm64-v8a.zip"
```

#### 写法 2：先留“占位符”（还没准备好托管时）

统一用 `https://your-runtime-host.example/...` 这种**保留域名**（`.example` 不可解析，永远不会误连到别人的服务器）：

```kotlin
const val VDS_NATIVE_SO_ARM64_V8A_URL = "https://your-runtime-host.example/vds-native-arm64-v8a.zip"
```

```kotlin
// PhpRuntimeRepository.kt
const val RUNTIME_URL = "https://your-runtime-host.example/php/lib.zip"
```

```kotlin
// app/build.gradle.kts
"https://your-runtime-host.example/mariadb/vds-mariadb-runtime-10.11.4-arm64-v8a.zip",
```

效果：编译照常通过；用户使用对应功能时会在下载阶段收到失败提示，其它功能（Web 项目、编辑器、打包、工具箱）不受影响。

#### 写法 3：完全关闭下载（要求用户自备）

把地址置为空字符串 `""`，并在你的分发说明里告知用户如何放置文件；应用会给出“地址未配置”类提示，不会发起请求。

#### 替换后别忘了同步校验值

- `PhpRuntimeRepository.RUNTIME_SHA256`、`NodeRuntimeManager.VDS_NATIVE_SHA256` 与你上传的新归档必须一致；
- 若不想维护校验，可把对应校验常量置空并在代码里跳过校验（不推荐：会失去完整性保护）；
- 计算命令：`sha256sum 文件名`（Linux/macOS/Git Bash）或 `certutil -hashfile 文件名 SHA256`（Windows）。

#### 验证替换是否生效

```bash
# 1. 直接拿代码里的地址做 Range 请求，应返回 206
curl -L -r 0-1023 -o /dev/null -w "%{http_code}\n" https://你的地址/xxx.zip

# 2. 构建后确认 APK 里的字符串
cd host && ./gradlew :app:assembleDebug
# 用 aapt2 / apkanalyzer 或解压 assets 检查即可
```

## 3. 归档内部结构要求

- **PHP `lib.zip`**：需包含 `lib/libandroid-support.so`（`PhpRuntimeRepository.REQUIRED_ENTRY` 用它做完整性校验）、`lib/libphp-8.2.8.so`、`lib/libc++_shared.so` 等。
- **Node.js zip**：需包含 `bin/<abi>/libnode.so`（nodejs-mobile 目录结构）。
- **VDS native 三个 zip**：解压后按 ABI（arm64-v8a / armeabi-v7a / x86_64）放入应用 native 库目录。
- **MariaDB zip**：解压后为 `libmariadbd-10.11.4.so` 等运行时文件。

## 4. 自托管平台建议

任意 HTTPS 静态文件服务均可：GitHub Releases（本仓库做法）、Gitee Releases、对象存储（COS/OSS/R2）、CDN、自建 Nginx。
大文件请开启 Range 支持（断点续传依赖 `Accept-Ranges`）。

## 5. 常见问题

| 现象 | 原因 / 处理 |
|---|---|
| PHP 运行时下载失败 | 地址 404、归档缺少 `lib/libandroid-support.so`，或 `RUNTIME_SHA256` 与新文件不一致 |
| Node 原生扩展报错 | 三个 `vds-native-*.zip` 未按 ABI 提供，或 `VDS_NATIVE_SHA256` 未更新 |
| MariaDB 提示“下载地址未配置” | 未设置 `MARIADB_RUNTIME_URL` 且默认值为空 |
| 下载速度慢 | 换成国内 CDN / 对象存储；GitHub Releases 可配合代理或镜像 |
