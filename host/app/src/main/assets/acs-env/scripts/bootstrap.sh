#!/usr/bin/env bash
# 引导环境：确保 shell 脚本所需的下载与解包工具可用。
# 只补齐工具链，不装业务组件；JDK/SDK/Gradle/Node/PHP 由各自脚本负责。
# 依赖 Kotlin 侧事先安装好 Termux 基础包（bash/coreutils）。

set -u
. "$VDS_SCRIPT_DIR/lib/common.sh"

vds_step "检查引导工具"

missing=""
for cmd in curl sha256sum tar xz unzip gzip awk sed grep find; do
    if ! command -v "$cmd" >/dev/null 2>&1; then
        missing="$missing $cmd"
    fi
done

if [ -n "$missing" ]; then
    vds_warn "缺少工具：$missing"
    vds_info "Kotlin 侧会补齐 Termux 基础包后重试本脚本。"
    exit 42
fi

vds_ok "curl $(curl --version 2>/dev/null | head -n1 | awk '{print $2}')"
vds_ok "xz $(xz --version 2>/dev/null | head -n1 | awk '{print $NF}')"
vds_ok "内置 ar 解析器就绪（无需 binutils）"
vds_ok "unzip 可用"

vds_mkdir "$VDS_DOWNLOAD_DIR"
vds_mkdir "$VDS_PREFIX"
vds_mkdir "$VDS_TMP"

vds_have "$VDS_PREFIX/bin" || vds_mkdir "$VDS_PREFIX/bin"

vds_run_finished