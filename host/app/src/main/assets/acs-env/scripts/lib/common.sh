#!/system/bin/sh
# 公共函数库：彩色输出、下载、校验、解包。
# 由 install-*.sh 通过 . "$VDS_SCRIPT_DIR/lib/common.sh" 引入。
# 运行环境：App 私有 Termux bash，PATH 由 Kotlin 注入。

set -u

# TMPDIR 由 Kotlin 注入；缺失时退回 VDS_TMP，避免 unbound variable。
: "${TMPDIR:=${VDS_TMP:-/tmp}}"
export TMPDIR

VDS_GREEN='\033[1;32m'
VDS_RED='\033[1;31m'
VDS_YELLOW='\033[1;33m'
VDS_BLUE='\033[1;34m'
VDS_DIM='\033[2m'
VDS_BOLD='\033[1m'
VDS_RESET='\033[0m'

# 所有提示一律写 stderr。
#
# 这不是风格问题，是正确性问题：脚本里有
#   info=$(acs_pkg_info ...)
#   candidates=$(github_accelerator_candidates)
# 这类「把函数输出当数据捕获」的写法。如果提示写到 stdout，
# 就会被一并捕获成数据。曾因此触发真实故障：
#   curl: (3) bad range in position 4
#   ACS 清单：https://... ^
# 原因是 vds_dim 输出 "\033[2m   ACS 清单：..."，被 $(...) 捕获后
# sed -n '1p' 取到的「URL」其实是这行提示，curl 把 "\033[2m" 里的
# "[2m" 当成 URL 区间语法解析。
#
# 约定：数据走 stdout，提示走 stderr。捕获方只管 stdout，界面两路都会显示
# （Terminal 与 App 的 redirectErrorStream(true) 都会合并）。
vds_step()  { printf "\n${VDS_BLUE}▸${VDS_RESET} ${VDS_BOLD}%s${VDS_RESET}\n" "$*" >&2; }
vds_info()  { printf "   %s\n" "$*" >&2; }
vds_ok()    { printf "${VDS_GREEN}   ✓${VDS_RESET} %s\n" "$*" >&2; }
vds_warn()  { printf "${VDS_YELLOW}   !${VDS_RESET} %s\n" "$*" >&2; }
vds_err()   { printf "${VDS_RED}   ✗${VDS_RESET} %s\n" "$*" >&2; }
vds_dim()   { printf "${VDS_DIM}   %s${VDS_RESET}\n" "$*" >&2; }

vds_fail() {
    vds_err "$*"
    exit 1
}

vds_require_cmd() {
    command -v "$1" >/dev/null 2>&1 || vds_fail "缺少必需命令：$1"
}

# ── 修复 curl 的 CA 证书路径（退出码 77） ────────────────────────────────────
#
# Termux 的 curl 在编译期把 CA 包路径硬编码为：
#   /data/data/com.termux/files/usr/etc/tls/cert.pem
# 而本 App 的前缀在 /data/user/0/<包名>/files/usr，该文件并不存在，
# 于是任何 HTTPS 请求都失败：
#   curl: (77) error adding trust anchors from file: .../cert.pem
#
# 用户的设备本来就有公共根证书（安卓系统自带），只是位置随版本不同，
# 且是「目录 + 散装 .0 文件」，不能直接喂给 curl。这里的策略是：
#   1. 前缀里已有证书（之前装过 ca-certificates）→ 直接用
#   2. App 随包内置的 Mozilla CA 包 → 合并系统证书后生成一份 PEM
#   3. 系统 CA 目录 → 逐个合并成 PEM
# 三者都不需要额外联网，避免「用 curl 下载证书」的死循环。
VDS_CA_FILE_NAME="ca-bundle.pem"

# 系统 CA 目录随安卓版本变化，全部列出（不存在的会被跳过）：
#   /system/etc/security/cacerts       Android 4.x ~ 13 主流位置
#   /apex/com.android.conscrypt/cacerts Android 14+ 移入 APEX 模块
#   /system/etc/security/cacerts_google 部分厂商补充
vds_system_ca_dirs() {
    printf '%s\n' \
        "/system/etc/security/cacerts" \
        "/apex/com.android.conscrypt/cacerts" \
        "/system/etc/security/cacerts_google"
}

# 把系统 CA 目录里的散装证书合并成一个 PEM。参数：输出文件
# 返回 0 表示至少合并成功一张证书。
vds_merge_system_cas() {
    out_file="$1"
    merged=0
    : > "$out_file"
    for ca_dir in $(vds_system_ca_dirs); do
        [ -d "$ca_dir" ] || continue
        for cert in "$ca_dir"/*; do
            [ -f "$cert" ] || continue
            # 系统证书是 DER 格式的裸文件，转成 PEM 才能拼进 bundle。
            if command -v openssl >/dev/null 2>&1; then
                openssl x509 -inform DER -in "$cert" -outform PEM >> "$out_file" 2>/dev/null \
                    && merged=$((merged + 1))
            else
                # 没有 openssl 时只能取已经是 PEM 的证书。
                if head -n1 "$cert" 2>/dev/null | grep -q 'BEGIN CERTIFICATE'; then
                    cat "$cert" >> "$out_file"
                    merged=$((merged + 1))
                fi
            fi
        done
    done
    [ "$merged" -gt 0 ]
}

# 选中证书并导出 curl 需要的环境变量。
# 顺序：已有的 CURL_CA_BUNDLE → 前缀内的 ca-certificates → 内置包+系统 → 仅系统
vds_setup_ca_bundle() {
    if [ -n "${CURL_CA_BUNDLE:-}" ] && [ -f "${CURL_CA_BUNDLE}" ]; then
        return 0
    fi

    prefix="${VDS_PREFIX:-${PREFIX:-}}"
    scripts="${VDS_SCRIPT_DIR:-}"

    # 1. 前缀里已装好 ca-certificates（依赖树安装时会带进来）
    if [ -n "$prefix" ]; then
        for candidate in \
            "$prefix/etc/tls/cert.pem" \
            "$prefix/etc/ssl/certs/ca-certificates.crt" \
            "$prefix/etc/ssl/cert.pem"; do
            if [ -f "$candidate" ]; then
                vds_export_ca "$candidate"
                return 0
            fi
        done
    fi

    # 2. 内置证书包（随 APK 分发，无需联网）。
    #    释放位置：$VDS_SCRIPT_DIR/../certs/cert.pem
    builtin=""
    for candidate in \
        "$scripts/../certs/cert.pem" \
        "$scripts/certs/cert.pem" \
        "${VDS_HOME:-}/../scripts/../certs/cert.pem"; do
        [ -f "$candidate" ] && { builtin="$candidate"; break; }
    done

    cache_dir=""
    [ -n "$scripts" ] && cache_dir="$(dirname "$scripts")/ca"
    [ -z "$cache_dir" ] && [ -n "$prefix" ] && cache_dir="$prefix/etc/vds-ca"
    [ -z "$cache_dir" ] && cache_dir="$TMPDIR/vds-ca"

    if [ -n "$builtin" ]; then
        # 已经有可用缓存就直接复用，避免每次启动都重新合并。
        if [ -f "$cache_dir/$VDS_CA_FILE_NAME" ] && [ -s "$cache_dir/$VDS_CA_FILE_NAME" ]; then
            vds_export_ca "$cache_dir/$VDS_CA_FILE_NAME"
            return 0
        fi
        if mkdir -p "$cache_dir" 2>/dev/null && [ -w "$cache_dir" ]; then
            merged_file="$cache_dir/$VDS_CA_FILE_NAME"
            # 内置包覆盖绝大多数公共站点；再补上系统里额外的厂商根证书。
            cat "$builtin" > "$merged_file" 2>/dev/null
            system_extra="$cache_dir/.system-extra.pem"
            if vds_merge_system_cas "$system_extra" 2>/dev/null; then
                cat "$system_extra" >> "$merged_file" 2>/dev/null
            fi
            rm -f "$system_extra"
            if [ -s "$merged_file" ]; then
                vds_export_ca "$merged_file"
                return 0
            fi
        fi
        # 缓存目录不可写时直接用内置包。
        vds_export_ca "$builtin"
        return 0
    fi

    # 3. 没有内置包时，退化为只用系统证书。
    if [ -n "$cache_dir" ] && mkdir -p "$cache_dir" 2>/dev/null; then
        system_file="$cache_dir/$VDS_CA_FILE_NAME"
        if vds_merge_system_cas "$system_file" 2>/dev/null; then
            vds_export_ca "$system_file"
            return 0
        fi
        rm -f "$system_file"
    fi

    # 都没找到时不导出让 curl 报出真实原因，而不是静默失败。
    return 0
}

# 参数：证书文件路径
vds_export_ca() {
    CURL_CA_BUNDLE="$1"
    SSL_CERT_FILE="$1"
    export CURL_CA_BUNDLE SSL_CERT_FILE
}

# 加载时先探测一次；但 ca-certificates 可能稍后才被装进前缀，
# 所以 vds_download 每次都会再调用一次，确保证书就位后立即生效。
# 放在文件末尾调用，确保所依赖的函数都已定义（bash 需先定义后调用）。

vds_mkdir() {
    mkdir -p "$1" || vds_fail "无法创建目录：$1"
}

# 补齐 CA 证书。
#
# 注意：不能用 curl 去下载证书——curl 正因为没有证书才失败（退出码 77），
# 那是个死循环。所以这里只做本地来源：
#   1) 内在优先级见 vds_setup_ca_bundle（前缀 → 内置包 + 系统证书）
#   2) 重新探测一次，让证书生效
# 参数：无。成功返回 0 且 CURL_CA_BUNDLE 指向有效文件。
vds_ensure_ca_certificates() {
    # 清掉可能指向已失效文件的旧值，强制重新探测。
    if [ -n "${CURL_CA_BUNDLE:-}" ] && [ ! -f "${CURL_CA_BUNDLE}" ]; then
        unset CURL_CA_BUNDLE SSL_CERT_FILE
    fi
    vds_setup_ca_bundle
    if [ -n "${CURL_CA_BUNDLE:-}" ] && [ -s "${CURL_CA_BUNDLE}" ]; then
        return 0
    fi
    return 1
}
# 下载到文件，最多重试 3 次。参数：url 目标路径
vds_download() {
    url="$1"
    dest="$2"
    # 目标父目录可能尚未创建（首次安装 / 自定义路径），必须先建。
    parent=$(dirname "$dest")
    [ -d "$parent" ] || vds_mkdir "$parent"
    # 证书可能在上一次下载后才被装进前缀，每次下载前重新探测。
    vds_setup_ca_bundle
    tmp="$dest.part"
    attempt=1
    ca_retry_used=0
    while [ "$attempt" -le 3 ]; do
        rm -f "$tmp"
        if [ "$attempt" -eq 1 ]; then
            vds_info "下载 $(basename "$dest")"
        else
            vds_dim "重试 $((attempt - 1))/2"
        fi
        # 注意：在 if 条件里执行后 $? 会被重置为 0，因此先落盘再判断。
        vds_download_run "$url" "$tmp"
        curl_code=$?
        if [ "$curl_code" -eq 0 ]; then
            mv -f "$tmp" "$dest" || { rm -f "$tmp"; vds_fail "重命名下载文件失败：$dest"; }
            return 0
        fi
        rm -f "$tmp"

        # 77 = 找不到 CA 证书。先重新探测（前缀可能刚装上证书），
        # 仍然不行就明确报错——不能再用 curl 去下载证书，那只会重演同一个失败。
        if [ "$curl_code" -eq 77 ]; then
            if [ "$ca_retry_used" -eq 0 ]; then
                ca_retry_used=1
                if vds_ensure_ca_certificates; then
                    vds_dim "已重新载入证书：${CURL_CA_BUNDLE}"
                    continue
                fi
            fi
            vds_err "TLS 证书不可用，无法建立 HTTPS 连接"
            vds_dim "证书路径：${CURL_CA_BUNDLE:-<未找到可用证书>}"
            vds_dim "内置证书应位于：$VDS_SCRIPT_DIR/../certs/cert.pem"
            vds_dim "若该文件缺失，请重新安装 APK（证书随包分发）"
            vds_fail "下载中止：$url"
        fi

        vds_err "下载失败（curl 退出码 $curl_code）"
        attempt=$((attempt + 1))
        sleep 2
    done
    vds_fail "下载失败（已重试 3 次，最后 curl 退出码 ${curl_code:-unknown}）：$url"
}

# 把字节数格式化成易读形式。
vds_human_size() {
    awk -v b="${1:-0}" 'BEGIN {
        if (b == "") b = 0;
        if (b >= 1073741824) printf "%.2f GB", b / 1073741824;
        else if (b >= 1048576) printf "%.1f MB", b / 1048576;
        else if (b >= 1024) printf "%.1f KB", b / 1024;
        else printf "%d B", b;
    }' 2>/dev/null || printf '0 B'
}

# 取远端文件大小；取不到返回 0（例如服务端不返回 Content-Length）。
# 参数：url
vds_remote_size() {
    curl -fsIL --connect-timeout 15 --max-time 25 "$1" 2>/dev/null \
        | tr 'A-Z' 'a-z' \
        | awk '/^content-length:/ { gsub(/\r/, "", $2); n = $2 } END { print (n == "" ? 0 : n) }'
}

# 带实时进度的单次下载。参数：url 目标文件
# 返回 curl 的退出码（0 成功）。
#
# 两个必须遵守的约束：
#  1. 进度写 stderr——否则会被 $(...) 捕获成数据（见文件顶部的说明）。
#  2. 每条进度必须独占一行。App 侧用 BufferedReader.readLine() 读取，
#     curl 原生的 "\r" 式进度条在 App 里根本不会刷新，用户看到的是
#     长时间毫无输出，无法区分「正在下载」和「卡死」。
vds_download_run() {
    dl_url="$1"
    dl_dest="$2"
    dl_total=$(vds_remote_size "$dl_url")
    dl_code_file="$dl_dest.rc"
    dl_err_file="$dl_dest.err"
    rm -f "$dl_code_file" "$dl_err_file"

    (
        dl_http=$(curl -fL --retry 2 --retry-delay 2 -sS \
            --connect-timeout 30 --max-time 1800 \
            -o "$dl_dest" -w '%{http_code}' "$dl_url" 2>"$dl_err_file")
        # 赋值语句的退出码即命令替换里 curl 的退出码；
        # 显式落盘，避免依赖调用方时机。
        dl_rc=$?
        printf '%s %s\n' "$dl_rc" "$dl_http" > "$dl_code_file"
    ) &
    dl_pid=$!

    dl_ticks=0
    dl_last_pct=-1
    dl_last_bytes=0
    # 用「完成标记文件」而不是 kill -0 判断结束：
    # 子进程退出后若未被回收仍是僵尸，kill -0 依然返回成功，会死循环。
    while [ ! -f "$dl_code_file" ]; do
        sleep 2
        dl_ticks=$((dl_ticks + 1))
        dl_bytes=$(wc -c < "$dl_dest" 2>/dev/null | tr -dc '0-9')
        [ -n "$dl_bytes" ] || dl_bytes=0
        if [ "$dl_total" -gt 0 ]; then
            dl_pct=$((dl_bytes * 100 / dl_total))
            # 百分比每前进 5% 报一次，既能看到在走，又不会刷屏。
            if [ "$dl_last_pct" -lt 0 ] || [ "$dl_pct" -ge $((dl_last_pct + 5)) ]; then
                vds_info "进度 ${dl_pct}%（$(vds_human_size "$dl_bytes") / $(vds_human_size "$dl_total")）"
                dl_last_pct=$dl_pct
            fi
        else
            # 拿不到总大小时退化为「已下载量」，至少能看出是否还在增长。
            if [ "$dl_ticks" -le 1 ] || [ $((dl_bytes - dl_last_bytes)) -ge 1048576 ] \
                || [ $((dl_ticks % 5)) -eq 0 ]; then
                vds_info "已下载 $(vds_human_size "$dl_bytes")（总大小未知）"
                dl_last_bytes=$dl_bytes
            fi
        fi
    done

    wait "$dl_pid" 2>/dev/null
    dl_result=$(cat "$dl_code_file" 2>/dev/null || echo "1 000")
    rm -f "$dl_code_file"
    dl_code=${dl_result%% *}
    dl_http_code=${dl_result##* }
    [ -n "$dl_code" ] || dl_code=1

    # 成功时清掉错误记录，失败时把 curl 的原始报错和 HTTP 码一并给出，
    # 让用户能判断是地址错了、被墙了，还是服务端 5xx。
    if [ "$dl_code" -eq 0 ]; then
        rm -f "$dl_err_file"
        return 0
    fi
    vds_err "下载失败：HTTP ${dl_http_code:-?}，curl 退出码 $dl_code"
    if [ -s "$dl_err_file" ]; then
        sed -n '1,5p' "$dl_err_file" | while IFS= read -r dl_line; do
            [ -n "$dl_line" ] && vds_dim "$dl_line"
        done
    fi
    dl_bytes=$(wc -c < "$dl_dest" 2>/dev/null | tr -dc '0-9')
    if [ -n "$dl_bytes" ] && [ "$dl_bytes" -gt 0 ]; then
        vds_dim "已收到 $(vds_human_size "$dl_bytes") 后中断"
    fi
    vds_dim "源地址：$dl_url"
    rm -f "$dl_err_file"
    return "$dl_code"
}

# 校验 SHA-256。参数：文件 期望值（小写十六进制）
vds_verify_sha256() {
    file="$1"
    expected="${2:-}"
    [ -n "$expected" ] || return 0
    actual=$(sha256sum "$file" 2>/dev/null | awk '{print $1}')
    file_size=$(wc -c < "$file" 2>/dev/null | tr -d ' ')
    if [ "$actual" != "$expected" ]; then
        vds_fail "摘要不匹配：$(basename "$file") 文件大小=${file_size:-unknown} 期望=$expected 实际=${actual:-<无法计算>}"
    fi
    vds_ok "摘要校验通过：$(basename "$file")（$(vds_human_size "${file_size:-0}")）"
}

# 纯 shell 解包 ar 归档（.deb 就是 ar 格式）。
# 参数：归档文件 输出目录
#
# Termux 的 binutils 2.47 起不再随包提供 ar，硬性依赖会让引导阶段
# 永远卡在「缺少 ar」。这里直接按 ar 规范解析：
#   8 字节魔数 "!<arch>\n"，之后每个成员 = 60 字节头 + 数据（2 字节对齐）。
# 头部字段：名称[0,16) 时间[16,28) uid[28,34) gid[34,40) 模式[40,48) 大小[48,58) 结束符[58,60)
vds_ar_extract() {
    ar_file="$1"
    ar_out="$2"
    [ -f "$ar_file" ] || { vds_err "文件不存在：$ar_file"; return 1; }

    magic=$(head -c 8 "$ar_file" 2>/dev/null)
    if [ "$magic" != "!<arch>" ]; then
        vds_err "不是有效的 ar 归档：$(basename "$ar_file")"
        return 1
    fi

    total=$(wc -c < "$ar_file" 2>/dev/null | tr -d ' ')
    case "$total" in ''|*[!0-9]*) vds_err "无法读取文件大小：$ar_file"; return 1 ;; esac

    offset=8
    extracted=0
    while [ "$offset" -lt "$total" ]; do
        [ $((offset + 60)) -le "$total" ] || break

        # 只取 60 字节头部，tr 去掉换行避免字段跨行错位。
        header=$(tail -c +$((offset + 1)) "$ar_file" | head -c 60 | tr -d '\n')

        name=$(printf '%s' "$header" | cut -c1-16 | tr -d ' ')
        name=${name%/}
        size_field=$(printf '%s' "$header" | cut -c49-58 | tr -d ' ')
        case "$size_field" in ''|*[!0-9]*) vds_err "成员头解析失败（大小字段异常）：$name"; return 1 ;; esac

        data_start=$((offset + 60))

        # GNU 符号表成员（"/"）与长名表（"//"）无需落盘。
        if [ "$name" = "/" ] || [ "$name" = "//" ] || [ -z "$name" ]; then
            offset=$((data_start + size_field + (size_field % 2)))
            continue
        fi

        tail -c +$((data_start + 1)) "$ar_file" | head -c "$size_field" > "$ar_out/$name" \
            || { vds_err "成员写入失败：$name"; return 1; }
        extracted=$((extracted + 1))

        offset=$((data_start + size_field + (size_field % 2)))
    done

    [ "$extracted" -gt 0 ] || { vds_err "归档中没有任何可提取成员：$(basename "$ar_file")"; return 1; }
    return 0
}

# 从 .deb 提取 data.tar.* 并解包到目标目录。参数：deb 目标目录
vds_extract_deb() {
    deb="$1"
    dest="$2"
    work="$TMPDIR/vds-deb-$$"
    rm -rf "$work"
    vds_mkdir "$work"

    vds_require_cmd xz
    vds_require_cmd tar

    # 不依赖 ar 命令：Termux 的 binutils 2.47 起不再随包提供 ar，
    # 硬性依赖会让引导阶段永远卡在「缺少 ar」。
    # .deb 就是标准 ar 归档，格式简单，这里直接解析：
    #   8 字节魔数 "!<arch>\n"，之后每个成员是 60 字节头 + 数据（2 字节对齐）。
    vds_ar_extract "$deb" "$work"
    ar_code=$?
    if [ "$ar_code" -ne 0 ]; then
        rm -rf "$work"
        vds_fail "解包 deb 归档失败（退出码 $ar_code）：$(basename "$deb") 大小=$(wc -c < "$deb" 2>/dev/null | tr -d ' ')"
    fi

    data_tar=""
    for candidate in data.tar.xz data.tar.gz data.tar; do
        if [ -f "$work/$candidate" ]; then
            data_tar="$work/$candidate"
            break
        fi
    done
    [ -n "$data_tar" ] || { rm -rf "$work"; vds_fail "deb 中未找到 data.tar：$deb"; }

    # Termux deb 内路径固定为 ./data/data/com.termux/files/usr/...
    # 解包时直接剥掉 5 层，落到标准前缀（bin/lib/share/...），
    # 避免解包后再整目录搬迁带来的权限与软链风险。
    case "$data_tar" in
        *.xz)  xz -d -c "$data_tar" | tar -xf - -C "$dest" --strip-components=6 ;;
        *.gz)  gzip -d -c "$data_tar" | tar -xf - -C "$dest" --strip-components=6 ;;
        *)     tar -xf "$data_tar" -C "$dest" --strip-components=6 ;;
    esac
    ret=$?
    rm -rf "$work"
    [ "$ret" -eq 0 ] || vds_fail "解包 data.tar 失败（退出码 $ret）：$(basename "$deb") 目标=$dest"
}

# 解压 zip 到目录。参数：zip 目标目录
vds_extract_zip() {
    zip_file="$1"
    dest="$2"
    vds_require_cmd unzip
    vds_mkdir "$dest"
    unzip -q -o "$zip_file" -d "$dest"
    unzip_code=$?
    if [ "$unzip_code" -ne 0 ]; then
        vds_fail "解压失败（退出码 $unzip_code）：$(basename "$zip_file") 大小=$(wc -c < "$zip_file" 2>/dev/null | tr -d ' ') 目标=$dest"
    fi
}

# 递归赋予可执行权限（限定 bin/libexec 与 ELF/so）
vds_fix_exec_bits() {
    root="$1"
    [ -d "$root" ] || return 0
    find "$root" -type f \( -name '*.so' -o -name 'jexec' -o -name 'jspawnhelper' \) -exec chmod 755 {} + 2>/dev/null || true
    # 任意层级的 bin/ 都要给可执行位：JDK 在 lib/jvm/<版本>/bin/ 下，
    # 只处理顶层 bin 会让 java 永远没有执行权限。
    find "$root" -type d -name bin -exec sh -c '
        for d in "$@"; do find "$d" -type f -exec chmod 755 {} + 2>/dev/null || true; done
    ' sh {} + 2>/dev/null || true
    for d in "$root/libexec"; do
        [ -d "$d" ] || continue
        find "$d" -type f -exec chmod 755 {} + 2>/dev/null || true
    done
}

vds_have() {
    [ -e "$1" ]
}

# ── 总体进度 ────────────────────────────────────────────────────────────────
# 用法：vds_progress_setup 5，然后每个阶段前调用 vds_progress "安装 JDK 17"
VDS_PROGRESS_TOTAL=0
VDS_PROGRESS_INDEX=0

vds_progress_setup() {
    VDS_PROGRESS_TOTAL="$1"
    VDS_PROGRESS_INDEX=0
}

vds_progress() {
    VDS_PROGRESS_INDEX=$((VDS_PROGRESS_INDEX + 1))
    if [ "$VDS_PROGRESS_TOTAL" -gt 0 ]; then
        printf "\n${VDS_BOLD}[%d/%d]${VDS_RESET} ${VDS_BOLD}%s${VDS_RESET}\n" \
            "$VDS_PROGRESS_INDEX" "$VDS_PROGRESS_TOTAL" "$*"
    else
        printf "\n${VDS_BOLD}%s${VDS_RESET}\n" "$*"
    fi
}

vds_banner() {
    printf "\n${VDS_BOLD}%s${VDS_RESET}\n" "$*"
    printf "${VDS_DIM}────────────────────────────────────────────${VDS_RESET}\n"
}

vds_run_finished() {
    printf "\n${VDS_GREEN}${VDS_BOLD}✓ 全部安装完成${VDS_RESET}\n"
}

# ── 启动时固定 CA 证书 ──────────────────────────────────────────────────────
# 必须放在文件末尾：bash 要求被调用的函数先定义。
# 放在这里可保证 vds_export_ca / vds_merge_system_cas / vds_mkdir 都已就绪。
vds_setup_ca_bundle