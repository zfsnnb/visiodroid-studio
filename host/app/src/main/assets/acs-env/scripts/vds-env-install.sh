#!/usr/bin/env bash
# VisioDroid 构建环境安装脚本
#
# 运行环境：App 私有 Termux bash（bionic），可执行 Android 二进制。
# 由 Kotlin 侧注入以下环境变量：
#   VDS_SCRIPT_DIR   本脚本所在目录
#   VDS_PREFIX       Termux 前缀目录（files/usr）
#   VDS_HOME         构建 home（files/build-env/home）
#   VDS_DOWNLOAD_DIR 下载缓存目录
#   VDS_TMP          临时目录
#   VDS_JAVA_HOME    JDK 目标目录
#   VDS_SDK_DIR      Android SDK
#   VDS_JAVA_EXE     java 可执行文件
#   VDS_MIRROR       domestic|official|custom，决定整条下载线路（含是否加速）
#                    及是否采用 VDS_CUSTOM_* 里的自定义地址
#   VDS_TERMUX_BASE  覆盖 Termux 源（可空，空则按线路取候选列表）
#   VDS_CUSTOM_CMDLINE_URL / VDS_CUSTOM_SDK_REPO_URL / VDS_CUSTOM_GRADLE_URL
#   VDS_CUSTOM_NODE_URL / VDS_CUSTOM_PHP_URL / VDS_CUSTOM_ACS_MANIFEST_URL
#   VDS_CUSTOM_GITHUB_ACCELERATOR  覆盖 GitHub 加速前缀（可空）
#
# 用法：vds-env-install.sh <all|jdk|sdk|gradle|node|php|menu>
# 不带参数时进入交互菜单，由用户自己选择。

set -u
. "$VDS_SCRIPT_DIR/lib/common.sh"

ACTION="${1:-menu}"

# 显式指定 bash：sdkmanager 等工具的 shebang 是 #!/usr/bin/env sh，
# 而 Android 上既没有 /usr/bin/env 也没有 /bin/sh，直接执行会返回 126。
# 统一改用前缀里的 bash 去解释这些脚本。
if [ -z "${VDS_BASH:-}" ]; then
    for candidate in "$VDS_PREFIX/bin/bash" "$(command -v bash 2>/dev/null || true)"; do
        [ -n "$candidate" ] && [ -x "$candidate" ] && { VDS_BASH="$candidate"; break; }
    done
fi
export VDS_BASH

# ── 下载源选择 ──────────────────────────────────────────────────────────────
# 返回当前线路要下载的候选 URL 列表（每行一个，按优先级）。
# 参数：自定义变量值 国内地址 国外地址
#
# 旧版 Kotlin 的 EnvironmentDownloadSources 持有的是 URL **列表**，
# downloadIfNeeded(urls) 会逐个尝试；这里必须保持一致，
# 否则自定义地址失效时就再没有兜底，整条线路直接失败。
pick_url_candidates() {
    custom="$1"
    domestic="$2"
    official="$3"
    mode="${VDS_MIRROR:-domestic}"
    # 自定义地址只在「自定义」线路下生效。否则用户在 custom 里填过的值
    # 会残留，切回「国外线路」时仍被优先尝试，等于选择没生效。
    if [ "$mode" = "custom" ] && [ -n "$custom" ]; then
        printf '%s\n' "$custom"
    fi
    if [ "$mode" = "official" ]; then
        printf '%s\n' "$official"
    else
        printf '%s\n' "$domestic"
        # 国内镜像不可用时回退官方源；官方源在官方线路下已单列，避免重复。
        [ "$domestic" = "$official" ] || printf '%s\n' "$official"
    fi
}

# 逐个尝试候选 URL 下载到同一目标。参数：目标路径 URL列表（每行一个）
# 返回 0 成功；1 全部失败（不终止脚本，由调用方决定是否算致命）。
vds_download_any() {
    dest_path="$1"
    shift
    for cand in "$@"; do
        [ -n "$cand" ] || continue
        if ( vds_download "$cand" "$dest_path" ); then
            return 0
        fi
        rm -f "$dest_path" "$dest_path.part" 2>/dev/null || true
        vds_warn "该源失败，尝试下一个"
    done
    return 1
}

# 兼容旧调用：只取首选地址。新代码应使用 pick_url_candidates。
pick_url() {
    pick_url_candidates "$@" | head -n1
}

CMDLINE_TOOLS_VERSION="13114758"
GRADLE_VERSION="8.10.2"

# ── 下载线路 ────────────────────────────────────────────────────────────────
# 与旧版 AcsSelfHostedEnvironmentInstaller.downloadSources() 完全对应：
#   domestic（默认）→ 国内镜像 + GitHub 加速
#   official        → 官方源，且不加速（旧版 githubAcceleratorPrefix = null）
VDS_MIRROR="${VDS_MIRROR:-domestic}"

# Termux 源。旧版 DOMESTIC_TERMUX_BASE_URLS 是「按顺序依次尝试」的列表，
# 注释原文：腾讯线路在部分移动网络会直接超时或被重置，故中科大优先。
DOMESTIC_TERMUX_BASES="https://mirrors.ustc.edu.cn/termux/apt/termux-main
https://mirrors.tuna.tsinghua.edu.cn/termux/apt/termux-main
https://mirrors.cloud.tencent.com/termux/apt/termux-main"
OFFICIAL_TERMUX_BASE="https://packages.termux.dev/apt/termux-main"

# ACS 清单。旧版国内线路有 4 个候选，依次尝试。
DOMESTIC_ACS_MANIFEST_PRIMARY="https://fastly.jsdelivr.net/gh/AndroidCSOfficial/acs-build-system@main/acs-manifest.json"
DOMESTIC_ACS_MANIFEST_SECONDARY="https://gh-proxy.com/https://raw.githubusercontent.com/AndroidCSOfficial/acs-build-system/main/acs-manifest.json"
DOMESTIC_ACS_MANIFEST_JSDELIVR="https://gh-proxy.org/https://raw.githubusercontent.com/AndroidCSOfficial/acs-build-system/main/acs-manifest.json"
OFFICIAL_ACS_MANIFEST="https://raw.githubusercontent.com/AndroidCSOfficial/acs-build-system/main/acs-manifest.json"

# GitHub 加速前缀。domestic 模式下逐个尝试，official 模式不加速。
# 每行一个，与其他候选列表保持同一种格式（便于统一按行读取）。
DOMESTIC_GITHUB_ACCELERATORS="https://gh-proxy.com/
https://ghfast.top/"

# 返回当前线路要用的 Termux 源列表（每行一个，按优先级）。
# 旧版 custom 分支是「自定义地址 + 国内三镜像兜底」，故自定义值不替换列表。
termux_base_candidates() {
    if [ -n "${VDS_TERMUX_BASE:-}" ]; then
        printf '%s\n' "$VDS_TERMUX_BASE"
    fi
    if [ "$VDS_MIRROR" = "official" ]; then
        printf '%s\n' "$OFFICIAL_TERMUX_BASE"
    else
        printf '%s\n' "$DOMESTIC_TERMUX_BASES"
    fi
}

# 返回当前线路要用的 ACS 清单列表（每行一个，按优先级）。
# 旧版 custom 分支是「自定义清单 + 国内候选兜底」。
acs_manifest_candidates() {
    if [ -n "${VDS_CUSTOM_ACS_MANIFEST_URL:-}" ]; then
        printf '%s\n' "$VDS_CUSTOM_ACS_MANIFEST_URL"
    fi
    if [ "$VDS_MIRROR" = "official" ]; then
        printf '%s\n' "$OFFICIAL_ACS_MANIFEST"
    else
        printf '%s\n' "$DOMESTIC_ACS_MANIFEST_PRIMARY" \
            "$DOMESTIC_ACS_MANIFEST_SECONDARY" \
            "$DOMESTIC_ACS_MANIFEST_JSDELIVR" \
            "$OFFICIAL_ACS_MANIFEST"
    fi
}

# 返回当前线路的 GitHub 加速前缀列表。official 模式返回空（不加速）。
# 旧版 custom 分支是 `customAccelerator ?: domestic.githubAcceleratorPrefix`，
# 即自定义值替换而非追加。
github_accelerator_candidates() {
    if [ -n "${VDS_CUSTOM_GITHUB_ACCELERATOR:-}" ]; then
        printf '%s\n' "$VDS_CUSTOM_GITHUB_ACCELERATOR"
    elif [ "$VDS_MIRROR" = "official" ]; then
        return 0
    else
        for prefix in $DOMESTIC_GITHUB_ACCELERATORS; do
            printf '%s\n' "$prefix"
        done
    fi
}

# ── GitHub 下载加速 ─────────────────────────────────────────────────────────
# github.com 的 releases 直连在国内经常超时（NDK 包有 198MB）。
# 按「加速源优先、原始地址兜底」的顺序逐个尝试，与旧 Kotlin 实现
# AcsSelfHostedEnvironmentInstaller.downloadUrlCandidates 的行为一致。
# 下载 GitHub 资源，逐个源重试。参数：url 目标路径
vds_download_github() {
    src_url="$1"
    dest_file="$2"

    # 非 GitHub 地址不做加速，直接下载。
    case "$src_url" in
        https://github.com/*|https://raw.githubusercontent.com/*) ;;
        *) ( vds_download "$src_url" "$dest_file" ); return $? ;;
    esac

    # 先试加速前缀，最后回退原始地址。
    # official 模式下 github_accelerator_candidates 返回空，只剩直连。
    candidates=$(github_accelerator_candidates)
    for prefix in $candidates; do
        if vds_download_once "${prefix}${src_url}" "$dest_file" "$prefix"; then
            return 0
        fi
    done
    # 原始地址兜底。
    if vds_download_once "$src_url" "$dest_file" "直连"; then
        return 0
    fi
    return 1
}

# 单次 GitHub 下载尝试。参数：完整URL 目标路径 显示标签
# 返回 0 成功；非 0 失败（不终止脚本）。
vds_download_once() {
    full_url="$1"
    dest_file="$2"
    label="$3"
    vds_dim "下载源：$label"
    # vds_download 失败时会调用 vds_fail（内部 exit 1），
    # 直接调用会终止整个脚本，导致后面的源永远试不到。
    # 放进子 shell 执行，失败只退出子 shell。
    if ( vds_download "$full_url" "$dest_file" ); then
        return 0
    fi
    # 清理可能残留的半成品，避免下一个源误判为已下载。
    rm -f "$dest_file.part" 2>/dev/null || true
    vds_warn "该源失败，尝试下一个"
    return 1
}

# ══════════════════════════════════════════════════════════════════════════════
#  JDK：从 Termux 仓库按依赖树安装 openjdk-17
# ══════════════════════════════════════════════════════════════════════════════
# 探测已安装的 java 并写入 VDS_JAVA_EXE / VDS_JAVA_HOME / JAVA_HOME。
# 返回 0 找到可用 java；1 未找到。
#
# 不能直接用 Kotlin 注入的 VDS_JAVA_EXE：那是拉起脚本**之前**算好的，
# 此时 lib/jvm 还是空的，只能返回占位路径（如 java-21-openjdk）。
# 脚本装完 java-17 后该值已过时，于是出现「明明装好了却报找不到 java」。
# JDK 信任库不保证随 Termux 的 openjdk 包提供。缺失或为空时 JVM 没有任何
# 信任锚，Gradle Wrapper 下载发行版、Gradle 拉取 Maven 依赖等所有 HTTPS
# 请求都会抛：
#   java.security.InvalidAlgorithmParameterException:
#   the trustAnchors parameter must be non-empty
# 随包附带的 certs/cacerts.p12 由 cert.pem 生成（118 个根证书，PKCS12，
# 口令 changeit），直接放到 JDK 的默认信任库位置，wrapper、Gradle、
# keytool 全部生效，不需要额外 JVM 参数。
vds_ensure_jdk_cacerts() {
    vds_cacerts_home="$1"
    [ -n "$vds_cacerts_home" ] || return 0
    vds_cacerts_security="$vds_cacerts_home/lib/security"
    vds_cacerts_target="$vds_cacerts_security/cacerts"

    # 用 JDK 自己的 keytool 确认里面真的有 trustedCertEntry，而不是只看
    # 体积和文件头。部分 openjdk 包会带一个“格式合法但零证书”的 cacerts，
    # 旧检查会误判为可用，Gradle Wrapper 仍然报 trustAnchors non-empty。
    vds_cacerts_has_trusted() {
        [ -x "$vds_cacerts_home/bin/keytool" ] || return 0
        "$vds_cacerts_home/bin/keytool" -list \
            -keystore "$vds_cacerts_target" \
            -storepass changeit -storetype PKCS12 2>/dev/null |
            grep -q 'trustedCertEntry'
    }

    # 显式指定 PKCS12，避免 JDK 的 java.security 默认用 JKS 去读内置信任库。
    vds_cacerts_export_java_options() {
        case " ${JAVA_TOOL_OPTIONS:-} " in
            *" -Djavax.net.ssl.trustStore="*) ;;
            *) export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Djavax.net.ssl.trustStore=$vds_cacerts_target -Djavax.net.ssl.trustStorePassword=changeit -Djavax.net.ssl.trustStoreType=PKCS12" ;;
        esac
    }

    # Termux 的 openjdk 包把 cacerts 做成指向 /data/data/com.termux/...
    # 的绝对软链；本 App 的前缀不是 com.termux，链接一定是断的。
    # cp 会跟着断链去写一个不存在的 Termux 目录，所以先删链本身。
    if [ -L "$vds_cacerts_target" ]; then
        rm -f "$vds_cacerts_target"
    elif [ -s "$vds_cacerts_target" ]; then
        # 体积过小、PEM 文本（2D）或没有可信证书都视为不可用。
        vds_cacerts_size=$(wc -c < "$vds_cacerts_target" 2>/dev/null | tr -d ' ')
        vds_cacerts_head=$(od -An -tx1 -N2 "$vds_cacerts_target" 2>/dev/null | tr -d ' \n')
        if [ "${vds_cacerts_size:-0}" -ge 4096 ] && {
            [ "$vds_cacerts_head" = "3082" ] || [ "$vds_cacerts_head" = "3083" ]; } &&
            vds_cacerts_has_trusted; then
            vds_cacerts_export_java_options
            return 0
        fi
    fi
    vds_cacerts_src="$VDS_SCRIPT_DIR/../certs/cacerts.p12"
    [ -s "$vds_cacerts_src" ] || { vds_warn "缺少内置信任库：$vds_cacerts_src"; return 0; }
    mkdir -p "$vds_cacerts_security" 2>/dev/null || true
    # jssecacerts 的优先级高于 cacerts；不论它看起来是否“可用”，一律删除，
    # 避免一个零证书的覆盖文件继续压过内置的 118 个根证书。
    vds_cacerts_jsse="$vds_cacerts_security/jssecacerts"
    if [ -L "$vds_cacerts_jsse" ] || [ -e "$vds_cacerts_jsse" ]; then
        rm -f "$vds_cacerts_jsse"
    fi
    # 再删一次，覆盖非断链但不可用的旧文件；随后写入内置信任库。
    rm -f "$vds_cacerts_target"
    if cp -f "$vds_cacerts_src" "$vds_cacerts_target" 2>/dev/null; then
        chmod 644 "$vds_cacerts_target" 2>/dev/null || true
        vds_cacerts_export_java_options
        vds_dim "已补装 JDK 信任库：$vds_cacerts_target"
    else
        vds_warn "JDK 信任库写入失败：$vds_cacerts_target"
    fi
}

vds_resolve_java() {
    resolved=""
    for candidate in \
        "$VDS_PREFIX/lib/jvm/java-17-openjdk/bin/java" \
        "$VDS_PREFIX/lib/jvm/openjdk-17/bin/java" \
        "$VDS_PREFIX/lib/jvm/java-21-openjdk/bin/java"; do
        if [ -x "$candidate" ]; then
            resolved="$candidate"
            break
        fi
    done
    # 兜底：在前缀里搜第一个可执行的 java。
    if [ -z "$resolved" ]; then
        resolved=$(find "$VDS_PREFIX/lib/jvm" -type f -name java -perm -u+x 2>/dev/null | head -n1)
    fi
    [ -n "$resolved" ] || return 1
    "$resolved" -version >/dev/null 2>&1 || return 1

    VDS_JAVA_EXE="$resolved"
    VDS_JAVA_HOME=$(dirname "$(dirname "$resolved")")
    export VDS_JAVA_EXE VDS_JAVA_HOME
    # 信任库要在任何 HTTPS 下载之前补齐，否则 wrapper 拿发行版就会失败。
    vds_ensure_jdk_cacerts "$VDS_JAVA_HOME"
    # 让后续阶段（sdkmanager、gradle）用上正确的 JDK。
    JAVA_HOME="$VDS_JAVA_HOME"
    export JAVA_HOME
    return 0
}

install_jdk() {
    vds_progress "安装 JDK 17"
    if [ -x "$VDS_JAVA_EXE" ] && "$VDS_JAVA_EXE" -version >/dev/null 2>&1; then
        # 已装好的老环境也要自愈信任库：早期版本的 install_jdk 在这里直接
        # return，跳过了 vds_ensure_jdk_cacerts，导致 wrapper 下载仍然失败。
        vds_jdk_home="${VDS_JAVA_HOME:-$(dirname "$(dirname "$VDS_JAVA_EXE")")}"
        vds_ensure_jdk_cacerts "$vds_jdk_home"
        VDS_JAVA_HOME="$vds_jdk_home"
        JAVA_HOME="$vds_jdk_home"
        export VDS_JAVA_HOME JAVA_HOME
        vds_ok "JDK 已就绪：$("$VDS_JAVA_EXE" -version 2>&1 | head -n1)"
        return 0
    fi

    vds_require_cmd curl
    vds_require_cmd tar
    vds_require_cmd xz
    # 不检查 ar：Termux 的 binutils 2.47 起不再随包提供 ar。
    # .deb 解包走 lib/common.sh 的 vds_ar_extract（纯 shell 解析 ar 归档），
    # 这里若硬性要求 ar 会让引导阶段永远停在「缺少必需命令：ar」。

    arch="$VDS_ARCH"

    # 解析可用的 Termux 源：逐个试，第一个能取到索引的胜出。
    # 旧版 DOMESTIC_TERMUX_BASE_URLS 就是「按顺序依次尝试」的语义。
    index="$VDS_DOWNLOAD_DIR/termux-packages.txt"
    if [ ! -s "$index" ]; then
        for base in $(termux_base_candidates); do
            vds_dim "Termux 源：$base"
            if ( vds_download "$base/dists/stable/main/binary-$arch/Packages" "$index" ); then
                TERMUX_BASE="$base"
                break
            fi
            rm -f "$index.part" 2>/dev/null || true
            vds_warn "该源失败，尝试下一个"
        done
        [ -n "${TERMUX_BASE:-}" ] || { vds_err "所有 Termux 源均不可用"; return 1; }
        vds_ok "使用 Termux 源：$TERMUX_BASE"
    else
        # 复用已有索引时，沿用上次成功的源；没有记录则取第一个候选。
        if [ -s "$VDS_DOWNLOAD_DIR/termux-source.txt" ]; then
            TERMUX_BASE=$(cat "$VDS_DOWNLOAD_DIR/termux-source.txt")
        else
            TERMUX_BASE=$(termux_base_candidates | head -n1)
        fi
        vds_dim "复用包索引：$index（源 $TERMUX_BASE）"
    fi
    printf '%s' "$TERMUX_BASE" > "$VDS_DOWNLOAD_DIR/termux-source.txt" 2>/dev/null || true

    # 递归解析 openjdk-17 的依赖并逐个解包到前缀。
    # 依赖关系用一个临时文件做队列，避免子 shell 丢失已安装集合。
    installed="$VDS_TMP/vds-jdk-installed.txt"
    : > "$installed"

    # 从 Packages 索引取字段：参数 包名 字段名
    pkg_field() {
        awk -v pkg="$1" -v field="$2" '
            $0 == "Package: " pkg { found = 1; next }
            found && index($0, field ": ") == 1 { print substr($0, length(field) + 3); exit }
            found && /^Package: / { exit }
            found && $0 == "" { exit }
        ' "$index"
    }

    queue="$VDS_TMP/vds-jdk-queue.txt"
    : > "$queue"
    printf 'openjdk-17\n' >> "$queue"

    while [ -s "$queue" ]; do
        name=$(head -n1 "$queue")
        sed -i '1d' "$queue" 2>/dev/null || { tail -n +2 "$queue" > "$queue.cut"; mv "$queue.cut" "$queue"; }
        [ -n "$name" ] || continue
        if grep -qx "$name" "$installed" 2>/dev/null; then
            continue
        fi
        printf '%s\n' "$name" >> "$installed"

        filename=$(pkg_field "$name" Filename)
        if [ -z "$filename" ]; then
            vds_warn "包索引中缺少 $name，跳过"
            continue
        fi

        depends=$(pkg_field "$name" Depends)
        if [ -n "$depends" ]; then
            old_ifs="$IFS"
            IFS=','
            for dep in $depends; do
                IFS="$old_ifs"
                dep_name=$(printf '%s' "$dep" | sed 's/[|(].*//' | tr -d ' ')
                if [ -n "$dep_name" ] && [ "$dep_name" != "alsa-plugins" ]; then
                    if ! grep -qx "$dep_name" "$installed" 2>/dev/null; then
                        printf '%s\n' "$dep_name" >> "$queue"
                    fi
                fi
                IFS=','
            done
            IFS="$old_ifs"
        fi

        deb="$VDS_DOWNLOAD_DIR/$(basename "$filename")"
        if [ ! -s "$deb" ]; then
            # vds_download 失败会 vds_fail（内部 exit 1），必须用子 shell 隔离，
            # 否则第一个包下载失败就会终止整个 JDK 安装。
            if ! ( vds_download "$TERMUX_BASE/$filename" "$deb" ); then
                vds_err "下载 $name 失败"
                rm -f "$deb" "$deb.part" 2>/dev/null || true
                return 1
            fi
        fi
        vds_info "解包 $name"
        vds_extract_deb "$deb" "$VDS_PREFIX"
    done

    vds_fix_exec_bits "$VDS_PREFIX"

    if vds_resolve_java; then
        vds_ok "JDK 安装完成：$("$VDS_JAVA_EXE" -version 2>&1 | head -n1)"
        vds_dim "JAVA_HOME=$VDS_JAVA_HOME"
    else
        vds_err "JDK 安装后仍找不到可执行 java（已检查 $VDS_PREFIX/lib/jvm）"
        return 1
    fi
}

# ══════════════════════════════════════════════════════════════════════════════
#  Android SDK commandline-tools
# ══════════════════════════════════════════════════════════════════════════════
install_sdk() {
    vds_progress "安装 Android SDK 命令行工具"
    sdkmanager="$VDS_SDK_DIR/cmdline-tools/latest/bin/sdkmanager"
    if [ -f "$sdkmanager" ] && [ -f "$VDS_SDK_DIR/cmdline-tools/.vds-version" ] \
        && [ "$(cat "$VDS_SDK_DIR/cmdline-tools/.vds-version")" = "$CMDLINE_TOOLS_VERSION" ]; then
        vds_ok "commandline-tools 已就绪"
    else
        zip="$VDS_DOWNLOAD_DIR/android-commandlinetools.zip"
        # shellcheck disable=SC2046
        if [ ! -s "$zip" ] && ! vds_download_any "$zip" $(pick_url_candidates "${VDS_CUSTOM_CMDLINE_URL:-}" \
            "https://mirrors.cloud.tencent.com/AndroidSDK/commandlinetools-linux-${CMDLINE_TOOLS_VERSION}_latest.zip" \
            "https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS_VERSION}_latest.zip"); then
            vds_err "commandline-tools 下载失败"
            return 1
        fi

        vds_mkdir "$VDS_SDK_DIR"
        tmp="$VDS_SDK_DIR/cmdline-tools-tmp"
        rm -rf "$tmp"
        if ! vds_extract_zip "$zip" "$tmp"; then
            vds_err "commandline-tools 解压失败"
            rm -rf "$tmp"
            rm -f "$zip"
            return 1
        fi

        latest="$VDS_SDK_DIR/cmdline-tools/latest"
        rm -rf "$latest"
        vds_mkdir "$VDS_SDK_DIR/cmdline-tools"
        if ! mv "$tmp/cmdline-tools" "$latest"; then
            vds_err "移动 commandline-tools 失败"
            rm -rf "$tmp"
            return 1
        fi
        rm -rf "$tmp"
        chmod 755 "$latest/bin/sdkmanager" 2>/dev/null || true
        printf '%s' "$CMDLINE_TOOLS_VERSION" > "$VDS_SDK_DIR/cmdline-tools/.vds-version"
        vds_ok "commandline-tools 安装完成"
    fi

    # sdkmanager 通过 JAVA_HOME 解析 java；这里只保证脚本可执行，
    # 实际 java 由调用时导出的 JAVA_HOME 决定（见下方组件安装）。
    for name in sdkmanager avdmanager apkanalyzer lint; do
        script="$VDS_SDK_DIR/cmdline-tools/latest/bin/$name"
        [ -f "$script" ] || continue
        chmod 755 "$script" 2>/dev/null || true
    done

    # JDK 是 sdkmanager 的硬前置。这里必须重新解析，不能直接信 $VDS_JAVA_EXE：
    # 那是 App 拉起脚本**之前**算好的值，JDK 刚装好时它仍是占位路径。
    # 旧实现在这里 `return 0` 静默跳过，于是「全部安装」跑完终端毫无报错，
    # 而 App 仍报 Platform 36 / Build Tools 36 缺失——用户看到的正是这个现象。
    if ! vds_resolve_java; then
        vds_err "JDK 未就绪，无法安装 SDK 组件"
        vds_dim "请先安装 JDK 17（菜单 2，或选择 1 全部安装）"
        return 1
    fi

    vds_step "安装 SDK 组件（platform-tools / android-36 / build-tools）"
    sdk_root="$VDS_SDK_DIR"
    vds_mkdir "$VDS_HOME/.android"

    # ── 为什么不再用 repositories.cfg 指向镜像 ─────────────────────────────
    #
    # 旧实现写 $VDS_HOME/.android/repositories.cfg，期望 sdkmanager 改走腾讯云。
    # 实测结论：**这个文件被 sdkmanager 完全忽略**。用本机监听服务接管
    # http://127.0.0.1:PORT/ 后运行 sdkmanager --list，收到 0 个请求，
    # 而包列表照常从 dl.google.com 拉回。cmdline-tools 13114758 的 JAR 里
    # 也搜不到 "repositories.cfg" / "SDK_TEST_BASE_URL" 任何字样，
    # 说明该版本根本没有可用的仓库地址覆盖钩子。
    #
    # 于是国内用户的实际路径永远是「写了个没用的配置文件 → 仍然连
    # dl.google.com → 超时」，报错正是：
    #   Failed to download any source lists! IO exception while downloading manifest
    #   Failed to find package 'platform-tools'
    #
    # 既然 sdkmanager 改不了源，就直接从镜像下载官方包再解压。
    # 腾讯云 AndroidSDK 镜像与 dl.google.com/android/repository 内容一致，
    # 三个包（platform-tools / platform-36 / build-tools-36）的 SHA1
    # 已逐一与官方清单比对通过。
    SDK_REPO_MIRROR="https://mirrors.cloud.tencent.com/AndroidSDK"
    SDK_REPO_OFFICIAL="https://dl.google.com/android/repository"

    # 自定义仓库填的是「基址」（如 https://mirrors.cloud.tencent.com/AndroidSDK），
    # 统一去掉末尾斜杠；为空时下方用 ${var:+...} 展开成空串，不会拼出 /index 这种坏地址。
    sdk_custom_repo="${VDS_CUSTOM_SDK_REPO_URL:-}"
    sdk_custom_repo="${sdk_custom_repo%/}"

    # 从仓库清单里取出某包的归档信息，每行一条：host-os|size|sha1|文件名
    # 参数：清单文件 包路径
    sdk_pkg_meta() {
        awk -v want="$2" '
            function val(l, tag,   s) {
                s = l
                sub(".*<" tag ">", "", s)
                sub("</" tag ">.*", "", s)
                return s
            }
            BEGIN { inpkg = 0; inarch = 0 }
            {
                if (index($0, "<remotePackage path=\"" want "\">") > 0) { inpkg = 1; next }
                if (inpkg && index($0, "</remotePackage>") > 0)        { inpkg = 0; next }
                if (!inpkg) next
                if (index($0, "<archive>") > 0) {
                    inarch = 1; size = ""; cks = ""; url = ""; os = ""; next
                }
                if (inarch && index($0, "</archive>") > 0) {
                    printf "%s|%s|%s|%s\n", os, size, cks, url
                    inarch = 0; next
                }
                if (!inarch) next
                if (index($0, "<size>") > 0)     size = val($0, "size")
                if (index($0, "<checksum>") > 0) cks  = val($0, "checksum")
                if (index($0, "<url>") > 0)      url  = val($0, "url")
                if (index($0, "<host-os>") > 0)  os   = val($0, "host-os")
            }
        ' "$1"
    }

    # 判断某个包的安装结果是否真的可用。
    # 只看「目录存在且非空」会误判：下载被中断时也会留下同名文件，
    # platforms 的 android.jar 尤其常见。一旦误判为已安装，这里就直接跳过，
    # 用户重装多少次都修不好，只能看到「安装完成但组件仍缺失」。
    sdk_pkg_ready() {
        pkg="$1"
        dir="$2"
        [ -d "$dir" ] || return 1
        [ -n "$(ls -A "$dir" 2>/dev/null)" ] || return 1
        case "$pkg" in
            platforms';'*)
                jar="$dir/android.jar"
                [ -f "$jar" ] || return 1
                [ "$(wc -c < "$jar" 2>/dev/null || echo 0)" -ge 10000000 ] || return 1
                ;;
        esac
        return 0
    }

    # 直连下载并安装单个 SDK 包。
    # 参数：包路径 安装相对路径
    #
    # 安装相对路径与包路径不是一回事：压缩包里的顶层目录名由 Google 决定
    # （build-tools 的包解出来是 android-16/，platform 是 android-36-ext19/），
    # 而 sdkmanager 的目录约定是 build-tools/36.0.0、platforms/android-36。
    # 所以解压后统一把唯一顶层目录搬到约定位置。
    sdk_install_pkg() {
        sdk_pkg="$1"
        sdk_dest_rel="$2"
        sdk_dest="$sdk_root/$sdk_dest_rel"

        if sdk_pkg_ready "$sdk_pkg" "$sdk_dest"; then
            vds_ok "$sdk_pkg 已存在"
            return 0
        fi

        sdk_meta=$(sdk_pkg_meta "$sdk_repo_xml" "$sdk_pkg")
        # Android 设备取 linux 归档；platforms 类包没有 host-os 标签，取唯一一条。
        sdk_file=$(printf '%s\n' "$sdk_meta" | awk -F'|' '$1=="linux"{print $4; exit}')
        [ -n "$sdk_file" ] || sdk_file=$(printf '%s\n' "$sdk_meta" | awk -F'|' '$1==""{print $4; exit}')
        if [ -z "$sdk_file" ]; then
            vds_warn "仓库清单中没有可用的 $sdk_pkg 归档"
            return 1
        fi
        sdk_want_size=$(printf '%s\n' "$sdk_meta" | awk -F'|' -v f="$sdk_file" '$4==f{print $2; exit}')
        sdk_want_sha1=$(printf '%s\n' "$sdk_meta" | awk -F'|' -v f="$sdk_file" '$4==f{print $3; exit}')

        sdk_zip="$VDS_DOWNLOAD_DIR/sdk-$(printf '%s' "$sdk_pkg" | tr ';' '-').zip"
        if [ ! -s "$sdk_zip" ]; then
            # shellcheck disable=SC2046
            if ! vds_download_any "$sdk_zip" $(pick_url_candidates \
                "${sdk_custom_repo:+$sdk_custom_repo/$sdk_file}" \
                "$SDK_REPO_MIRROR/$sdk_file" \
                "$SDK_REPO_OFFICIAL/$sdk_file"); then
                vds_warn "$sdk_pkg 下载失败"
                return 1
            fi
        fi

        # 完整性校验。SHA1 来自官方清单，镜像上的文件与官方逐字节一致；
        # 校验失败就丢弃重下，绝不把半截包解压进 SDK 目录。
        if [ -n "$sdk_want_sha1" ] && command -v sha1sum >/dev/null 2>&1; then
            sdk_actual_sha1=$(sha1sum "$sdk_zip" 2>/dev/null | awk '{print $1}')
            if [ -n "$sdk_actual_sha1" ] && [ "$sdk_actual_sha1" != "$sdk_want_sha1" ]; then
                vds_warn "$sdk_pkg 摘要不匹配（期望 $sdk_want_sha1 实际 $sdk_actual_sha1），已丢弃"
                rm -f "$sdk_zip"
                return 1
            fi
        fi
        if [ -n "$sdk_want_size" ]; then
            sdk_actual_size=$(wc -c < "$sdk_zip" 2>/dev/null | tr -d ' ')
            if [ "$sdk_actual_size" != "$sdk_want_size" ]; then
                vds_warn "$sdk_pkg 大小不符（期望 $sdk_want_size 实际 ${sdk_actual_size:-unknown}），已丢弃"
                rm -f "$sdk_zip"
                return 1
            fi
        fi

        # 下载完成不等于压缩包完好。SHA1 校验依赖 sha1sum，精简环境里
        # 该命令可能不存在，此时只剩大小比较，无法发现同长度的损坏。
        # 解压前先做一次完整性测试，坏包直接丢弃，避免解压到一半才失败。
        if command -v unzip >/dev/null 2>&1 && ! unzip -t "$sdk_zip" >/dev/null 2>&1; then
            vds_warn "$sdk_pkg 压缩包损坏（完整性测试未通过），已丢弃重下"
            rm -f "$sdk_zip"
            return 1
        fi

        # 变量一律带 sdk_ 前缀：common.sh 的 vds_download / vds_extract_zip
        # 把 dest、url、tmp 等当作全局变量直接赋值，bash 又是动态作用域，
        # 用同名变量会被覆盖——历史上 dest 就被改成临时目录，
        # 随后的 rm -rf "$dest" 删掉刚解压的内容，mv 才报 cannot stat。
        sdk_tmp="$VDS_TMP/sdk-pkg-$(printf '%s' "$sdk_pkg" | tr ';' '-')"
        rm -rf "$sdk_tmp"
        if ! vds_extract_zip "$sdk_zip" "$sdk_tmp"; then
            rm -rf "$sdk_tmp"
            return 1
        fi

        # 压缩包顶层目录名由上游决定（platform-tools/、android-16/、
        # android-36-ext19/ …），一律不能写死，否则上游改名后 mv 必然失败。
        # 判定规则：顶层恰好只有一个目录时把它当内容根；顶层的散落文件
        # （package.xml、.DS_Store 等）不参与判断，也不会被搬进 SDK 目录。
        if [ -z "$(ls -A "$sdk_tmp" 2>/dev/null)" ]; then
            vds_warn "$sdk_pkg 压缩包结构异常（解压后无内容）"
            rm -rf "$sdk_tmp"
            return 1
        fi
        sdk_dir_count=0
        sdk_only=""
        for sdk_entry in "$sdk_tmp"/* "$sdk_tmp"/.[!.]* "$sdk_tmp"/..?*; do
            [ -d "$sdk_entry" ] || continue
            sdk_dir_count=$((sdk_dir_count + 1))
            sdk_only="$sdk_entry"
        done
        sdk_top="$sdk_tmp"
        [ "$sdk_dir_count" -eq 1 ] && sdk_top="$sdk_only"

        vds_mkdir "$(dirname "$sdk_dest")"
        rm -rf "$sdk_dest"
        # 跨文件系统时 mv 在部分 Android 版本上会失败，退回逐层复制。
        if ! mv "$sdk_top" "$sdk_dest" 2>/dev/null; then
            rm -rf "$sdk_dest"
            if ! cp -R "$sdk_top" "$sdk_dest" 2>/dev/null; then
                vds_warn "$sdk_pkg 安装失败（无法写入 $sdk_dest）"
                rm -rf "$sdk_tmp"
                return 1
            fi
        fi
        rm -rf "$sdk_tmp"
        vds_ok "$sdk_pkg 安装完成"
        return 0
    }

    chmod 755 "$sdkmanager" 2>/dev/null || true

    # 用临时文件接管道输出，避免 | while 在子 shell 中丢失退出码。
    # Android 上没有 /usr/bin/env（退出码 126），必须显式用 bash 调用，
    # 不能直接执行 sdkmanager。同时补齐它对 sh/dirname/basename 的依赖。
    sdk_run() {
        JAVA_HOME="$VDS_JAVA_HOME" \
        ANDROID_HOME="$sdk_root" \
        ANDROID_SDK_ROOT="$sdk_root" \
        ANDROID_USER_HOME="$VDS_HOME/.android" \
        SKIP_JDK_VERSION_CHECK=1 \
        PATH="$VDS_JAVA_HOME/bin:$VDS_PREFIX/bin:$PATH" \
            "$VDS_BASH" "$sdkmanager" "$@"
    }

    # ── 许可：预写许可文件，全程无需任何交互 ─────────────────────────────
    #
    # 用户安装本 App 并使用其内置 Android SDK 工具链，即表示接受 Google 的
    # Android SDK 许可协议（https://developer.android.com/studio/terms）。
    # 这与 Android Studio 首次启动时自动接受许可的行为一致，因此不需要在
    # 终端里逐条敲 y；预先写好 licenses/ 下的摘要文件即可，用户无需任何输入。
    #
    # 历史故障与实测结论，这里每一条都踩过：
    #   1. stdin 接 /dev/null：sdkmanager 读到 EOF 按默认 N 处理，
    #      退出码仍为 0 却一个包都没装 —— 「无报错却仍缺失」的直接原因。
    #   2. 自动灌 y：能装成，但输出走管道会缓冲，"Accept?" 提示迟迟不显示，
    #      且在无终端环境里写不停。
    #   3. 许可放 ANDROID_USER_HOME/licenses：不生效，仍提示并静默跳过所有包。
    #      必须放 $sdk_root/licenses（已实测确认）。
    #   4. 只写 2 份许可：本 App 当前够用，但换版本/加组件会再次提问，
    #      所以按官方完整 8 份一次性写全。
    # 结论：预写许可后 sdkmanager 全程零提示、零跳过，退出码 0 且产物完整。
    sdk_write_licenses() {
        vds_mkdir "$sdk_root/licenses"
        cat > "$sdk_root/licenses/android-sdk-license" <<'EOF'
24333f8a63b6825ea9c5514f83c2829b004d1fee
d56f5187479451eabf01fb78af6dfcb131a6481e
8933bad161af4178b1185d1a37fbf41ea5269c55
EOF
        for lic_pair in \
            "android-sdk-preview-license:84831b9409646a918e30573bab4c9c91346d8abd" \
            "android-googletv-license:601085b94cd77f0b54ff86406957099ebe79c4d6" \
            "android-googlexr-license:ceff83576aac4f7f37cb98fe189e9fb3c49d3b81" \
            "android-sdk-arm-dbt-license:859f317696f67ef3d7f30a50a5560e7834b43903" \
            "google-gdk-license:33b6a2b64607f11b759f320ef9dff4ae5c47d97a" \
            "microxr-sysimage-license:3a7848b1d7366ca5cfa0be477627644ca73f47e3" \
            "mips-android-sysimage-license:e9acab5b5fbb560a72cfaecce8946896ff6aab9d"
        do
            printf '%s\n' "${lic_pair#*:}" > "$sdk_root/licenses/${lic_pair%%:*}"
        done
        vds_dim "已预置 Android SDK 许可（8 份），无需手动确认。"
    }

    sdk_write_licenses

    # 仓库清单：优先镜像，失败再回退官方。清单决定包文件名与 SHA1，
    # 所以必须先拿到；两边都失败才算致命。
    sdk_repo_xml="$VDS_DOWNLOAD_DIR/sdk-repository2-1.xml"
    if ! grep -q '<remotePackage' "$sdk_repo_xml" 2>/dev/null; then
        rm -f "$sdk_repo_xml"
        # shellcheck disable=SC2046
        if ! vds_download_any "$sdk_repo_xml" $(pick_url_candidates \
            "${sdk_custom_repo:+$sdk_custom_repo/repository2-1.xml}" \
            "$SDK_REPO_MIRROR/repository2-1.xml" \
            "$SDK_REPO_OFFICIAL/repository2-1.xml"); then
            vds_err "无法获取 SDK 仓库清单（镜像与官方均失败）"
            vds_dim "请检查网络后重试；国内网络可确认 mirrors.cloud.tencent.com 是否可达"
            return 1
        fi
    fi

    # 三个组件逐个直连安装。任一失败不立刻返回，先把能装的装完，
    # 再决定是否需要 sdkmanager 兜底。
    sdk_direct_failed=""
    sdk_install_pkg "platform-tools"        "platform-tools"        || sdk_direct_failed="$sdk_direct_failed platform-tools"
    sdk_install_pkg "platforms;android-36"  "platforms/android-36"  || sdk_direct_failed="$sdk_direct_failed android-36"
    sdk_install_pkg "build-tools;36.0.0"    "build-tools/36.0.0"    || sdk_direct_failed="$sdk_direct_failed build-tools"

    if [ -n "$sdk_direct_failed" ]; then
        # 直连失败才走 sdkmanager。它只认 dl.google.com，国内大概率仍然失败，
        # 但保留这条路是为了「官方线路 + 国际网络」的场景，以及镜像临时故障时的兜底。
        vds_warn "直连安装未完成：$sdk_direct_failed"
        vds_dim "回退 sdkmanager（官方源）重试…"
        sdk_run --sdk_root="$sdk_root" \
            "platform-tools" "platforms;android-36" "build-tools;36.0.0"
        sdk_exit=$?
        if [ "$sdk_exit" -ne 0 ]; then
            vds_err "SDK 组件安装失败，退出码 $sdk_exit"
            # 126 = 解释器缺失；127 = 命令找不到。给出可操作提示而不是让用户猜。
            case "$sdk_exit" in
                126) vds_dim "sdkmanager 无法启动：缺少 /usr/bin/env 或权限不足" ;;
                127) vds_dim "sdkmanager 依赖的命令缺失（sh/dirname/basename）" ;;
            esac
        fi
    fi

    # 退出码 0 不代表装好了：网络中断、包被跳过都可能返回 0。
    # 必须按 App 的实际判定口径逐个核对产物，否则会给出「安装完成」的假结论。
    sdk_missing=""
    [ -d "$sdk_root/platform-tools" ] || sdk_missing="$sdk_missing platform-tools"
    sdk_jar="$sdk_root/platforms/android-36/android.jar"
    if [ ! -f "$sdk_jar" ]; then
        sdk_missing="$sdk_missing platforms;android-36"
    elif [ "$(wc -c < "$sdk_jar" 2>/dev/null || echo 0)" -lt 10000000 ]; then
        sdk_missing="$sdk_missing platforms;android-36(android.jar 不完整)"
    fi
    [ -d "$sdk_root/build-tools/36.0.0" ] || sdk_missing="$sdk_missing build-tools;36.0.0"
    if [ -n "$sdk_missing" ]; then
        vds_err "SDK 组件仍然缺失：$sdk_missing"
        vds_dim "常见原因：镜像与官方源均不可达、下载被中断，或校验失败后已丢弃重下未成功。"
        vds_dim "可回到菜单选择 3) 仅安装 Android SDK 重试"
        return 1
    fi
    vds_ok "SDK 组件安装完成"
}

# ══════════════════════════════════════════════════════════════════════════════
#  Android NDK / CMake（ACS 原生包）
#
#  不能用 sdkmanager 装这两个：官方仓库里的 NDK/CMake 是 linux-x86_64 宿主工具，
#  在 arm64 安卓上无法执行。ACS 项目提供了按设备 ABI 重新编译的原生包，
#  用 curl + tar 即可安装，机制与 JDK 相同。
#
#  清单地址与 Kotlin 侧 AcsSelfHostedEnvironmentInstaller 保持一致。
# ══════════════════════════════════════════════════════════════════════════════
NDK_VERSION="29.0.14033849"
CMAKE_VERSION="4.1.2"

# 从 ACS 清单取包信息，一次性输出 url / sha256 / filename（每行一个）。
# 参数：包ID 架构 版本
# 清单是扁平 JSON，用 awk 按对象逐个匹配，避免依赖 jq。
# 一次性取回全部字段，避免每个字段都重新下载/解析清单。
acs_pkg_info() {
    pkg_id="$1"; pkg_abi="$2"; pkg_ver="$3"
    manifest_file="$VDS_DOWNLOAD_DIR/acs-manifest.json"
    if [ ! -s "$manifest_file" ]; then
        # 旧版国内线路有 4 个清单候选，逐个尝试直到有一个能取到。
        got=0
        for manifest_url in $(acs_manifest_candidates); do
            vds_dim "ACS 清单：$manifest_url"
            # 清单本身可能就在 GitHub 上，仍走加速逻辑（official 模式下等于直连）。
            if ( vds_download_github "$manifest_url" "$manifest_file" ); then
                got=1
                break
            fi
            rm -f "$manifest_file" "$manifest_file.part" 2>/dev/null || true
            vds_warn "该清单源失败，尝试下一个"
        done
        [ "$got" = "1" ] || { vds_err "所有 ACS 清单地址均不可用"; return 1; }
    fi
    awk -v id="$pkg_id" -v abi="$pkg_abi" -v ver="$pkg_ver" '
        {
            # 逐行累积当前对象，遇到 "id" 开始新对象，遇到 } 结束
            line = $0
            if (line ~ /"id"[[:space:]]*:/) {
                if (match(line, /"id"[[:space:]]*:[[:space:]]*"[^"]*"/)) {
                    obj = substr(line, RSTART, RLENGTH)
                    sub(/.*:[[:space:]]*"/, "", obj); sub(/"$/, "", obj)
                    cur_id = obj
                }
                buf = line
                in_obj = 1
                next
            }
            if (in_obj) buf = buf "\n" line
            if (line ~ /}/) {
                if (in_obj) {
                    ok = (cur_id == id)
                    if (ok) {
                        if (match(buf, /"architecture"[[:space:]]*:[[:space:]]*"[^"]*"/)) {
                            a = substr(buf, RSTART, RLENGTH); sub(/.*:[[:space:]]*"/, "", a); sub(/"$/, "", a)
                            if (a != abi) ok = 0
                        } else ok = 0
                    }
                    if (ok) {
                        if (match(buf, /"version"[[:space:]]*:[[:space:]]*"[^"]*"/)) {
                            a = substr(buf, RSTART, RLENGTH); sub(/.*:[[:space:]]*"/, "", a); sub(/"$/, "", a)
                            if (a != ver) ok = 0
                        } else ok = 0
                    }
                    if (ok) {
                        for (i = 1; i <= 3; i++) {
                            f = (i == 1) ? "url" : (i == 2) ? "sha256" : "filename"
                            pat = "\"" f "\"[[:space:]]*:[[:space:]]*\"[^\"]*\""
                            if (match(buf, pat)) {
                                v = substr(buf, RSTART, RLENGTH)
                                sub(/.*:[[:space:]]*"/, "", v); sub(/"$/, "", v)
                                print v
                            } else {
                                print ""
                            }
                        }
                        # 第 4 行：encrypted（布尔，无引号）。加密封装不能直接解包。
                        if (match(buf, /"encrypted"[[:space:]]*:[[:space:]]*(true|false)/)) {
                            e = substr(buf, RSTART, RLENGTH)
                            sub(/.*:[[:space:]]*/, "", e)
                            print e
                        } else {
                            print "false"
                        }
                        exit
                    }
                }
                in_obj = 0
            }
        }
    ' "$manifest_file"
}

# 通用 ACS 包安装。参数：包ID 版本 目标父目录 期望目录名前缀 校验可执行文件(相对路径)
install_acs_native() {
    pkg_id="$1"; pkg_ver="$2"; target_parent="$3"; dir_prefix="$4"; probe="$5"
    abi="$VDS_ABI"

    final_dir="$target_parent/$pkg_ver"
    if [ -n "$probe" ] && [ -x "$final_dir/$probe" ]; then
        vds_ok "$pkg_id 已就绪：$final_dir"
        return 0
    fi

    # 只解析一次清单，避免重复下载/扫描。
    info=$(acs_pkg_info "$pkg_id" "$abi" "$pkg_ver")
    url=$(printf '%s\n' "$info" | sed -n '1p')
    sha=$(printf '%s\n' "$info" | sed -n '2p')
    fname=$(printf '%s\n' "$info" | sed -n '3p')
    if [ -z "$url" ]; then
        vds_err "ACS 清单中找不到 $pkg_id $pkg_ver ($abi)"
        vds_dim "清单候选：$(acs_manifest_candidates | tr '\n' ' ')"
        vds_dim "可用架构：arm64-v8a / armeabi-v7a / x86_64"
        return 1
    fi

    # 只有 .tar.xz 能用 xz+tar 直接解包。
    # 清单里 armeabi-v7a / x86_64 的包是 *-bundle 形式（不同封装），
    # 旧 Kotlin 实现同样只接受 .tar.xz，这里保持一致，避免解包出一堆垃圾。
    # 同时跳过 encrypted=true 的包：那是加密封装，直接解包必然失败。
    enc=$(printf '%s\n' "$info" | sed -n '4p')
    if [ "$enc" = "true" ]; then
        vds_err "$pkg_id $pkg_ver ($abi) 是加密包，无法直接解包"
        vds_dim "Kotlin 侧同样跳过 encrypted=true 的包，请改用未加密版本或自定义清单。"
        return 1
    fi
    case "$fname" in
        *.tar.xz) ;;
        *)
            vds_err "$pkg_id $pkg_ver ($abi) 的包格式不受支持：${fname:-未知}"
            vds_dim "当前只支持 .tar.xz，请改用 arm64-v8a 设备或提供自定义清单。"
            return 1
            ;;
    esac

    archive="$VDS_DOWNLOAD_DIR/$(basename "$url")"
    # NDK 包近 200MB，直连 github.com 在国内常超时，走加速源逐个重试。
    if [ ! -s "$archive" ] && ! ( vds_download_github "$url" "$archive" ); then
        vds_err "$pkg_id 下载失败"
        return 1
    fi
    if [ -n "$sha" ]; then
        # vds_verify_sha256 失败会 vds_fail（exit 1），必须子 shell 隔离，
        # 这样才能在删掉坏缓存后正常返回 1，而不是终止整个安装。
        if ! ( vds_verify_sha256 "$archive" "$sha" ); then
            rm -f "$archive"
            vds_err "$pkg_id 校验失败，已删除缓存，可重试"
            return 1
        fi
    fi

    vds_require_cmd xz
    vds_require_cmd tar
    stage="$VDS_TMP/acs-$pkg_id-$$"
    rm -rf "$stage"
    vds_mkdir "$stage"
    # NDK 解压要几分钟，期间必须让用户看到还在动，
    # 否则「正在解压」和「卡死」在界面上完全一样。
    vds_info "正在解压（$(vds_human_size "$(wc -c < "$archive" 2>/dev/null | tr -dc '0-9')")），请稍候…"
    if ! xz -d -c "$archive" | tar -xf - -C "$stage"; then
        rm -rf "$stage"
        vds_err "$pkg_id 解包失败"
        vds_dim "压缩包：$archive"
        vds_dim "常见原因：下载被截断（大小不符）、磁盘空间不足。已保留压缩包，可删除后重试。"
        return 1
    fi
    vds_ok "$pkg_id 解压完成"

    # 压缩包顶层通常是一个目录（如 android-ndk-r29 / cmake-4.1.2-...），
    # 取第一个含目标内容的目录，避免依赖固定名字。
    src=""
    for candidate in "$stage"/*; do
        [ -d "$candidate" ] || continue
        if [ -z "$src" ]; then src="$candidate"; fi
        case "$(basename "$candidate")" in
            $dir_prefix*) src="$candidate"; break ;;
        esac
    done
    [ -n "$src" ] || src="$stage"

    vds_mkdir "$target_parent"
    rm -rf "$final_dir"
    if ! mv "$src" "$final_dir" 2>/dev/null; then
        vds_mkdir "$final_dir"
        cp -R "$src/." "$final_dir/" || { rm -rf "$stage"; vds_err "$pkg_id 复制失败"; return 1; }
    fi
    rm -rf "$stage"

    # 解包后修正可执行位：NDK 的 clang/ndk-build、CMake 的 bin/*。
    vds_fix_exec_bits "$final_dir"

    # NDK 的入口在 build/ndk-build，根目录没有 ndk-build。
    # App 的 isUsableNdkDir 同时接受两者，这里补一个根目录启动器，
    # 与旧 Kotlin 实现（updateNdkBuildLauncher）行为一致。
    if [ "$pkg_id" = "android-native-kit" ]; then
        inner="$final_dir/build/ndk-build"
        if [ -f "$inner" ]; then
            chmod 755 "$inner" 2>/dev/null || true
            {
                printf '#!/system/bin/sh\n'
                printf 'DIR=$(cd "$(dirname "$0")" && pwd)\n'
                printf 'if [ ! -x "%s" ]; then\n' "$VDS_BASH"
                printf '  echo "NDK 构建缺少 bash：%s" >&2\n' "$VDS_BASH"
                printf '  exit 127\n'
                printf 'fi\n'
                printf 'exec "%s" "$DIR/build/ndk-build" "$@"\n' "$VDS_BASH"
            } > "$final_dir/ndk-build"
            chmod 755 "$final_dir/ndk-build" 2>/dev/null || true
        fi
    fi

    # source.properties 里的 Pkg.Revision 必须严格等于目录名，
    # 否则 App 的 isUsableNdkDir（revision != dir.name）会判定不可用。
    # 这里强制改写成实际目录名，覆盖上游可能不同的写值。
    if [ "$pkg_id" = "android-native-kit" ]; then
        props="$final_dir/source.properties"
        dir_name=$(basename "$final_dir")
        if [ -f "$props" ]; then
            grep -v '^Pkg\.Revision' "$props" > "$props.tmp" 2>/dev/null || true
            printf 'Pkg.Revision=%s\n' "$dir_name" >> "$props.tmp"
            mv -f "$props.tmp" "$props" 2>/dev/null || printf 'Pkg.Revision=%s\n' "$dir_name" >> "$props"
        else
            printf 'Pkg.Desc=Android NDK\nPkg.Revision=%s\n' "$dir_name" > "$props"
        fi

        # sdkmanager 扫描「已安装包」读的是 package.xml，不是 source.properties。
        # ACS 的 NDK 包内 package.xml 写的是上游 revision（29.0.14206865），
        # 而清单里可用、且实际安装到的目录是 29.0.14033849，于是每次扫描都报
        #   Observed package id 'ndk;29.0.14206865' in inconsistent location ...
        # 把 path 与首个 revision 块改成目录名，二者才一致。
        pkg_xml="$final_dir/package.xml"
        if [ -f "$pkg_xml" ]; then
            rev_major="${dir_name%%.*}"
            rev_rest="${dir_name#*.}"
            rev_minor="${rev_rest%%.*}"
            rev_micro="${rev_rest#*.}"
            awk -v maj="$rev_major" -v min="$rev_minor" -v mic="$rev_micro" -v rel="$dir_name" '
                {
                    if (!done && $0 ~ /<revision>/) inrev = 1
                    if (inrev) {
                        if ($0 ~ /<major>/) sub(/<major>[^<]*<\/major>/, "<major>" maj "</major>")
                        if ($0 ~ /<minor>/) sub(/<minor>[^<]*<\/minor>/, "<minor>" min "</minor>")
                        if ($0 ~ /<micro>/) sub(/<micro>[^<]*<\/micro>/, "<micro>" mic "</micro>")
                        if ($0 ~ /<\/revision>/) { inrev = 0; done = 1 }
                    }
                    if (!done && $0 ~ /path="ndk;[^"]*"/) {
                        sub(/path="ndk;[^"]*"/, "path=\"ndk;" rel "\"")
                    }
                    print
                }
            ' "$pkg_xml" > "$pkg_xml.tmp" 2>/dev/null \
                && mv -f "$pkg_xml.tmp" "$pkg_xml" 2>/dev/null || rm -f "$pkg_xml.tmp"
        fi
    fi

    if [ -n "$probe" ] && [ ! -x "$final_dir/$probe" ]; then
        vds_err "$pkg_id 安装后缺少可执行文件：$final_dir/$probe"
        vds_dim "目录内容：$(ls -1 "$final_dir" 2>/dev/null | head -n8 | tr '\n' ' ')"
        return 1
    fi
    vds_ok "$pkg_id $pkg_ver 安装完成：$final_dir"
    return 0
}

install_ndk() {
    vds_progress "安装 Android NDK $NDK_VERSION"
    # 探测 build/ndk-build（NDK 真实入口），根目录启动器在上一步生成。
    install_acs_native "android-native-kit" "$NDK_VERSION" \
        "$VDS_SDK_DIR/ndk" "android-ndk" "ndk-build"
}

install_cmake() {
    vds_progress "安装 Android CMake $CMAKE_VERSION"
    install_acs_native "android-cmake" "$CMAKE_VERSION" \
        "$VDS_SDK_DIR/cmake" "cmake" "bin/cmake"
}

# ══════════════════════════════════════════════════════════════════════════════
#  Gradle
# ══════════════════════════════════════════════════════════════════════════════
install_gradle() {
    vds_progress "安装 Gradle $GRADLE_VERSION"
    gradle_bin="$VDS_PREFIX/share/gradle/bin/gradle"
    if [ -x "$gradle_bin" ]; then
        vds_ok "Gradle 已就绪：$("$gradle_bin" --version 2>/dev/null | awk '/^Gradle/{print $2; exit}')"
        return 0
    fi

    zip="$VDS_DOWNLOAD_DIR/gradle-bin.zip"
    # shellcheck disable=SC2046
    if [ ! -s "$zip" ] && ! vds_download_any "$zip" $(pick_url_candidates "${VDS_CUSTOM_GRADLE_URL:-}" \
        "https://mirrors.huaweicloud.com/gradle/gradle-${GRADLE_VERSION}-bin.zip" \
        "https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip"); then
        vds_err "Gradle 下载失败"
        return 1
    fi

    share="$VDS_PREFIX/share"
    vds_mkdir "$share"
    if ! vds_extract_zip "$zip" "$share"; then
        vds_err "Gradle 解压失败"
        rm -f "$zip"
        return 1
    fi

    extracted=$(find "$share" -maxdepth 1 -type d -name 'gradle-*' | head -n1)
    if [ -z "$extracted" ]; then
        vds_err "Gradle 压缩包内未找到 gradle-* 目录"
        rm -f "$zip"
        return 1
    fi
    rm -rf "$share/gradle"
    if ! mv "$extracted" "$share/gradle"; then
        vds_err "移动 Gradle 目录失败"
        return 1
    fi
    chmod 755 "$share/gradle/bin/gradle" 2>/dev/null || true

    vds_mkdir "$VDS_PREFIX/bin"
    printf '#!/system/bin/sh\nexec "%s" "$@"\n' "$share/gradle/bin/gradle" > "$VDS_PREFIX/bin/gradle"
    chmod 755 "$VDS_PREFIX/bin/gradle"
    vds_ok "Gradle 安装完成"
}

# ══════════════════════════════════════════════════════════════════════════════
#  Node.js runtime
# ══════════════════════════════════════════════════════════════════════════════
install_node() {
    vds_progress "安装 Node.js 运行时"
    # 目录布局必须与 NodeRuntimeManager 完全一致，否则 App 判定为未安装：
    #   runtimes/node/<abi>/bin/<abi>/libnode.so
    #   runtimes/node/<abi>/vds_node_runtime.json
    #   runtimes/node-deps/<abi>/{libvdsnode.so,libc++_shared.so,triplet.sha256}
    node_root="$VDS_NODE_DIR/$VDS_ABI"
    libnode="$node_root/bin/$VDS_ABI/libnode.so"
    if [ -f "$libnode" ] && [ -f "$node_root/vds_node_runtime.json" ]; then
        vds_ok "Node.js runtime 已就绪"
        return 0
    fi

    # 开源版：Node 运行时直接使用 GitHub 官方 Release（不再使用私有镜像）。
    NODE_MIRROR_URL="https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/nodejs-mobile-v18.20.4-android.zip"
    NODE_GITHUB_URL="https://github.com/nodejs-mobile/nodejs-mobile/releases/download/v18.20.4/nodejs-mobile-v18.20.4-android.zip"
    zip="$VDS_DOWNLOAD_DIR/node-runtime.zip"
    if [ ! -s "$zip" ]; then
        if [ -n "${VDS_CUSTOM_NODE_URL:-}" ]; then
            ( vds_download "$VDS_CUSTOM_NODE_URL" "$zip" ) || { vds_err "Node 下载失败"; return 1; }
        elif ! ( vds_download "$NODE_MIRROR_URL" "$zip" ); then
            vds_warn "Node 镜像失败，改用 GitHub"
            rm -f "$zip" "$zip.part" 2>/dev/null || true
            ( vds_download_github "$NODE_GITHUB_URL" "$zip" ) || { vds_err "Node 下载失败"; return 1; }
        fi
    fi

    stage="$VDS_TMP/node-stage"
    rm -rf "$stage"
    vds_extract_zip "$zip" "$stage"

    found=$(find "$stage" -name 'libnode.so' -path "*$VDS_ABI*" | head -n1)
    [ -n "$found" ] || found=$(find "$stage" -name 'libnode.so' | head -n1)
    if [ -z "$found" ]; then
        rm -rf "$stage"
        vds_err "Node.js 压缩包内未找到 libnode.so"
        return 1
    fi

    vds_mkdir "$node_root/bin/$VDS_ABI"
    if ! cp "$found" "$node_root/bin/$VDS_ABI/libnode.so"; then
        rm -rf "$stage"
        vds_err "复制 libnode.so 失败"
        return 1
    fi
    chmod 755 "$node_root/bin/$VDS_ABI/libnode.so" 2>/dev/null || true
    rm -rf "$stage"

    # libnode 只是运行时；App 还要求 libvdsnode.so / libc++_shared.so 与 triplet 校验。
    case "$VDS_ABI" in
        arm64-v8a)
            native_url="https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/vds-native-arm64-v8a.zip"
            native_sha="1039acae15631c5b93cb3d6196995a578b511eaf07a67ee438e6a88e105e0d83" ;;
        armeabi-v7a)
            native_url="https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/vds-native-armeabi-v7a.zip"
            native_sha="d8aad6035481c4841e5a18686da5cc8ccde11bd64e1cf108419003630ab907f8" ;;
        x86_64)
            native_url="https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/vds-native-x86_64.zip"
            native_sha="3102d05109fc8bb378628f2058c2d8b3449c54c4d9324e2ba6629258f08b33c9" ;;
        *)
            rm -rf "$node_root"
            vds_err "不支持的 Node ABI：$VDS_ABI"
            return 1 ;;
    esac

    native_zip="$VDS_DOWNLOAD_DIR/vds-native-so-$VDS_ABI.zip"
    if [ ! -s "$native_zip" ] && ! ( vds_download "$native_url" "$native_zip" ); then
        vds_err "Node 原生库下载失败"
        return 1
    fi
    # 校验失败时必须删掉缓存，否则下次仍复用坏包，永远卡在同一处。
    if ! ( vds_verify_sha256 "$native_zip" "$native_sha" ); then
        rm -f "$native_zip"
        vds_err "Node 原生库校验失败，已删除缓存，可重试"
        return 1
    fi

    deps_root="$VDS_NODE_DEPS_DIR/$VDS_ABI"
    vds_mkdir "$deps_root"
    native_stage="$VDS_TMP/node-native-stage"
    rm -rf "$native_stage"
    vds_extract_zip "$native_zip" "$native_stage"

    for name in libvdsnode.so libc++_shared.so; do
        src_file=$(find "$native_stage" -name "$name" | head -n1)
        if [ -z "$src_file" ]; then
            rm -rf "$native_stage"
            vds_err "VDS native 包缺少 $name"
            return 1
        fi
        cp "$src_file" "$deps_root/$name" || { rm -rf "$native_stage"; vds_err "复制 $name 失败"; return 1; }
        chmod 755 "$deps_root/$name" 2>/dev/null || true
    done
    rm -rf "$native_stage"

    # triplet 标记：App 用它校验三件套摘要，缺一项即视为未安装。
    {
        printf 'archive=%s\n' "$native_sha"
        printf 'libnode.so=%s\n' "$(sha256sum "$libnode" | awk '{print $1}')"
        printf 'libvdsnode.so=%s\n' "$(sha256sum "$deps_root/libvdsnode.so" | awk '{print $1}')"
        printf 'libc++_shared.so=%s\n' "$(sha256sum "$deps_root/libc++_shared.so" | awk '{print $1}')"
    } > "$deps_root/triplet.sha256"

    cat > "$node_root/vds_node_runtime.json" <<EOF
{
  "version": "18.20.4",
  "abi": "$VDS_ABI",
  "runtimeKind": "nodejs-mobile",
  "libnode": "$libnode"
}
EOF
    vds_ok "Node.js runtime 安装完成"
}

# ══════════════════════════════════════════════════════════════════════════════
#  PHP runtime
# ══════════════════════════════════════════════════════════════════════════════
install_php() {
    vds_progress "安装 PHP 运行时"
    # 布局必须与 PhpRuntimeRepository 一致，否则 App 判定为未安装：
    #   runtimes/php/bundles/<bundleId>/lib.zip
    #   runtimes/php/bundles/<bundleId>/runtime.json
    #   runtimes/php/active  -> <bundleId>
    php_cache="$VDS_PHP_DIR"
    if [ -f "$php_cache/active" ]; then
        active_id=$(cat "$php_cache/active" 2>/dev/null)
        if [ -n "$active_id" ] && [ -f "$php_cache/bundles/$active_id/lib.zip" ]; then
            vds_ok "PHP runtime 已就绪"
            return 0
        fi
    fi

    url="${VDS_CUSTOM_PHP_URL:-https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/lib.zip}"
    expected_sha="b6265a72317fca42abde53e05bed7c598c22bb855981ea19455ce0567d7d1391"
    zip="$VDS_DOWNLOAD_DIR/php-runtime.zip"
    if [ ! -s "$zip" ] && ! ( vds_download "$url" "$zip" ); then
        vds_err "PHP runtime 下载失败"
        return 1
    fi
    # 校验失败必须删缓存，否则坏包会被无限复用。
    if ! ( vds_verify_sha256 "$zip" "$expected_sha" ); then
        rm -f "$zip"
        vds_err "PHP runtime 校验失败，已删除缓存，可重试"
        return 1
    fi

    # 校验压缩包内确有必需条目，避免半包被当作可用。
    if ! unzip -l "$zip" 2>/dev/null | grep -q 'lib/libandroid-support.so'; then
        vds_err "PHP runtime 压缩包缺少 lib/libandroid-support.so"
        return 1
    fi

    bundle_id="bundle-$(date +%s)-$$"
    bundles_dir="$php_cache/bundles"
    vds_mkdir "$bundles_dir"
    staging="$bundles_dir/.$bundle_id.staging"
    rm -rf "$staging"
    vds_mkdir "$staging"
    cp "$zip" "$staging/lib.zip" || { rm -rf "$staging"; vds_err "写入 PHP runtime 失败"; return 1; }

    archive_len=$(wc -c < "$zip" | tr -d ' ')
    cat > "$staging/runtime.json" <<EOF
{"schema":"vds.php-runtime","version":1,"url":"$url","sha256":"$expected_sha","archiveLength":$archive_len}
EOF

    final="$bundles_dir/$bundle_id"
    mv "$staging" "$final" || { rm -rf "$staging"; vds_err "发布 PHP runtime 失败"; return 1; }
    printf '%s' "$bundle_id" > "$php_cache/active"

    # 清理旧 bundle，避免缓存无限增长（保留当前与上一份用于回滚）。
    old_count=0
    for dir in "$bundles_dir"/*; do
        [ -d "$dir" ] || continue
        [ "$dir" = "$final" ] && continue
        old_count=$((old_count + 1))
        if [ "$old_count" -gt 1 ]; then
            rm -rf "$dir"
        fi
    done

    vds_ok "PHP runtime 安装完成"
}

# ══════════════════════════════════════════════════════════════════════════════
#  交互菜单：让用户自己决定装哪些组件，装完回到菜单
# ══════════════════════════════════════════════════════════════════════════════
vds_show_menu() {
    vds_banner "VisioDroid 开发环境"
    printf '\n'
    printf '   %s\n' "请选择要安装的组件："
    printf '\n'
    printf '     %s  %s\n' "1)" "全部安装（JDK + SDK + NDK + CMake + Gradle + Node + PHP）"
    printf '     %s  %s\n' "2)" "仅安装 JDK 17"
    printf '     %s  %s\n' "3)" "仅安装 Android SDK"
    printf '     %s  %s\n' "4)" "仅安装 Android NDK"
    printf '     %s  %s\n' "5)" "仅安装 Android CMake"
    printf '     %s  %s\n' "6)" "仅安装 Gradle"
    printf '     %s  %s\n' "7)" "仅安装 Node.js"
    printf '     %s  %s\n' "8)" "仅安装 PHP"
    printf '     %s  %s\n' "0)" "退出"
    printf '\n'
}

# 返回 0 表示继续循环，1 表示退出
vds_run_choice() {
    choice="$1"
    case "$choice" in
        1) vds_progress_setup 7; vds_install_stages jdk sdk ndk cmake gradle node php ;;
        2) vds_progress_setup 1; install_jdk ;;
        3) vds_progress_setup 1; install_sdk ;;
        4) vds_progress_setup 1; install_ndk ;;
        5) vds_progress_setup 1; install_cmake ;;
        6) vds_progress_setup 1; install_gradle ;;
        7) vds_progress_setup 1; install_node ;;
        8) vds_progress_setup 1; install_php ;;
        0) return 1 ;;
        *) vds_warn "无效选项：$choice"; return 0 ;;
    esac
    return 0
}

# 逐阶段安装并汇总失败。参数：阶段列表
vds_install_stages() {
    failed_stages=""
    for stage in "$@"; do
        if ! install_$stage; then
            failed_stages="$failed_stages $stage"
        fi
    done
    if [ -n "$failed_stages" ]; then
        vds_err "以下组件安装失败：$failed_stages"
        vds_dim "其余组件已就绪，可回到菜单单独重试"
        return 1
    fi
    return 0
}

# ══════════════════════════════════════════════════════════════════════════════
case "$ACTION" in
    jdk|sdk|ndk|cmake|gradle|node|php)
        # 指定了单个组件：直接装，装完结束（供 App 直接调用）。
        vds_banner "VisioDroid 开发环境"
        vds_progress_setup 1
        # 必须转发组件的返回码。旧实现无条件调用 vds_run_finished，
        # 于是 install_sdk 明明因「许可未接受 / 产物缺失」return 1，
        # 终端却照样打印「✓ 安装完成」并以 0 退出，App 据此认为成功——
        # 这正是用户看到的「没报错但组件仍然缺失」。all 分支已有同样的保护，
        # 单组件分支漏掉了。
        if install_$ACTION; then
            vds_run_finished
        else
            exit 1
        fi
        ;;
    all)
        vds_banner "VisioDroid 开发环境安装"
        vds_dim "各组件独立安装，单个失败不影响其余组件"
        vds_progress_setup 7
        if vds_install_stages jdk sdk ndk cmake gradle node php; then
            vds_run_finished
        else
            # 有阶段失败时不能以 0 退出：App 会据此认为安装成功，
            # 用户却仍然看到组件缺失。非零退出让上层能明确判定失败。
            exit 1
        fi
        ;;
    menu)
        # 交互菜单：装完一轮后回到菜单，用户可以继续装别的。
        while true; do
            vds_show_menu
            printf '   请输入数字 [0-8]：'
            if ! read -r choice 2>/dev/null; then
                printf '\n'
                break
            fi
            # 空回车表示退出，绝不解释成「全部安装」。
            #
            # 旧行为是 choice=1（全装）。后果很严重：装完一轮回到菜单后，
            # 任何一次空回车——包括终端自动补发的换行、用户没看清就回车、
            # 以及 App 侧关闭输入后残留的空行——都会重新触发整轮安装，
            # 表现就是「全部装完后又循环装了几遍，然后突然停下」。
            # 重复执行会把正在写入的文件推到半成品状态，所以必须禁止。
            if [ -z "${choice:-}" ]; then
                printf '\n'
                vds_dim "未输入选项，退出安装菜单"
                break
            fi
            if ! vds_run_choice "$choice"; then
                break
            fi
            printf '\n'
        done
        printf '\n'
        vds_dim "已退出安装菜单"
        ;;
    *)
        vds_fail "未知动作：$ACTION（可用：all jdk sdk gradle node php menu）"
        ;;
esac