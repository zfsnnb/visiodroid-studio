# shellcheck disable=SC2034
force_color_prompt=yes
shopt -s checkwinsize

export PATH=/bin:/sbin:/usr/bin:/usr/sbin:/usr/games:/usr/local/bin:/usr/local/sbin:$LOCAL/bin:$PATH
export SHELL="bash"
export PS1="\[\e[1;32m\]\u@\h\[\e[0m\]:\[\e[1;34m\]\w\[\e[0m\] \\$ "

source "$LOCAL/bin/utils"

# PRoot 的 -0 只是「假 root」，没有真实的 CAP_SETUID。apt 的 http/https
# 下载方法默认会 fork 出子进程并把身份降到 _apt 用户（setresuid），
# 这种降权在 PRoot 里必然失败，于是 apt update / apt install 全部报
#   W: Failed to set new user ids - setresuid (1: Operation not permitted)
# 并把失败当成方法进程死亡。把沙箱用户固定为 root，方法进程不再调用
# setresuid，行为与容器内安装软件包一致，功能不受影响。
if [ -d /etc/apt/apt.conf.d ]; then
    printf '%s\n' 'APT::Sandbox::User "root";' > /etc/apt/apt.conf.d/99proot-sandbox-user
fi

ln -sfn "$NATIVE_LIB_DIR/libxed_cli.so" "$LOCAL/bin/xed"

if [ -f "$LOCAL/.sandbox_degraded" ]; then
    warn "Running in degraded mode. Some features may not work. Please reinstall the terminal"
fi

# Set timezone
CONTAINER_TIMEZONE="UTC"  # or any timezone like "Asia/Kolkata"

# Symlink /etc/localtime to the desired timezone
ln -snf "/usr/share/zoneinfo/$CONTAINER_TIMEZONE" /etc/localtime

# Write the timezone string to /etc/timezone
echo "$CONTAINER_TIMEZONE" > /etc/timezone

# Reconfigure tzdata to apply without prompts
DEBIAN_FRONTEND=noninteractive dpkg-reconfigure -f noninteractive tzdata >/dev/null 2>&1


if [[ -f ~/.bashrc ]]; then
    # shellcheck disable=SC1090
    source ~/.bashrc
fi


# ── APT 镜像与 DNS 兜底 ───────────────────────────────────────────────────────
# 背景：PRoot 沙箱不会继承 Android netd 的 DNS，rootfs 里的 /etc/resolv.conf
# 可能是空的，也可能是指向 systemd-resolved（127.0.0.53）的悬空链接。仅检查
# "文件里有没有 nameserver" 会漏掉后一种情况，表现为 apt 报
#   Temporary failure resolving 'ports.ubuntu.com'
# 因此这里改为「先验证解析是否真的可用，不可用再逐组替换并重新验证」。
#
# 镜像：Ubuntu 24.04 (noble) 的 arm64/armhf 仓库位于 ubuntu-ports，内容与官方
# 完全一致，仅域名不同。所有条目均已实测 noble / noble-updates / noble-backports /
# noble-security 四个套件返回 200。
#
# 两阶段策略（解决 ca-certificates 死锁）：
#   ubuntu-base 最小镜像不含 CA 证书，直接用 https 会握手失败；而安装
#   ca-certificates 本身又依赖 apt。因此：
#     1) 缺证书时用 http 完成引导安装（apt 仍校验 GPG 签名与包哈希）；
#     2) 装好 ca-certificates 后，后续一律走 https。
#   腾讯镜像的 http 会 302 强制跳 https（缺证书时同样失败），故不收录。
VDS_APT_MIRRORS_HTTPS=(
    "https://mirrors.aliyun.com/ubuntu-ports"
    "https://mirrors.huaweicloud.com/ubuntu-ports"
    "https://mirrors.ustc.edu.cn/ubuntu-ports"
    "http://ports.ubuntu.com/ubuntu-ports"
)
VDS_APT_MIRRORS_HTTP=(
    "http://mirrors.aliyun.com/ubuntu-ports"
    "http://mirrors.huaweicloud.com/ubuntu-ports"
    "http://mirrors.ustc.edu.cn/ubuntu-ports"
    "http://ports.ubuntu.com/ubuntu-ports"
)

# DNS 候选组：国内公共解析优先，海外仅作兜底。
VDS_DNS_GROUPS=(
    "223.5.5.5 223.6.6.6"
    "119.29.29.29 182.254.116.116"
    "180.76.76.76 114.114.114.114"
    "8.8.8.8 1.1.1.1"
)
VDS_DNS_PROBE_HOST="mirrors.aliyun.com"

vds_apt_fix_nsswitch() {
    # 部分精简 rootfs 缺少 NSS 配置，getent 会直接放弃解析。
    if [ ! -s /etc/nsswitch.conf ]; then
        printf 'passwd: files\ngroup: files\nshadow: files\nhosts: files dns\n' \
            > /etc/nsswitch.conf 2>/dev/null || true
    fi
}

vds_apt_reset_resolv() {
    local conf=/etc/resolv.conf
    # rootfs 中常见的悬空符号链接无法直接写入，先替换为实体文件。
    if [ -L "$conf" ]; then
        rm -f "$conf" 2>/dev/null || true
    fi
    : > "$conf" 2>/dev/null || true
}

vds_apt_dns_works() {
    vds_apt_fix_nsswitch
    if command -v getent >/dev/null 2>&1; then
        getent hosts "$VDS_DNS_PROBE_HOST" >/dev/null 2>&1
        return $?
    fi
    # 没有 getent 时无法在本地判定，交由调用方的 apt-get update 决定。
    return 1
}

vds_apt_write_dns() {
    local servers="$1" s
    vds_apt_reset_resolv
    for s in $servers; do
        printf 'nameserver %s\n' "$s" >> /etc/resolv.conf 2>/dev/null || true
    done
    printf 'options timeout:2 attempts:2\n' >> /etc/resolv.conf 2>/dev/null || true
}

vds_apt_ensure_resolv_conf() {
    if vds_apt_dns_works; then
        return 0
    fi
    warn "DNS 解析不可用，尝试切换公共 DNS"
    local group
    for group in "${VDS_DNS_GROUPS[@]}"; do
        vds_apt_write_dns "$group"
        if vds_apt_dns_works; then
            info "DNS 已切换: $group"
            return 0
        fi
        warn "DNS 不可用，降级到下一组: $group"
    done
    warn "所有公共 DNS 均无法解析，继续尝试 APT（可能受系统私有 DNS 或网络限制）"
    return 1
}

vds_apt_write_sources() {
    local base="$1"
    # 24.04 默认使用 deb822 格式，改写前先停用，避免同一仓库被重复定义。
    if [ -f /etc/apt/sources.list.d/ubuntu.sources ]; then
        mv -f /etc/apt/sources.list.d/ubuntu.sources \
              /etc/apt/sources.list.d/ubuntu.sources.disabled 2>/dev/null || true
    fi
    rm -f /etc/apt/sources.list.d/vds.sources 2>/dev/null || true
    cat > /etc/apt/sources.list <<EOF
deb $base noble main restricted universe multiverse
deb $base noble-updates main restricted universe multiverse
deb $base noble-backports main restricted universe multiverse
deb $base noble-security main restricted universe multiverse
EOF
}

vds_apt_fix_dirs() {
    # 精简 rootfs 可能缺少 apt 的工作目录，缺目录时索引无法落盘。
    mkdir -p /var/lib/apt/lists/partial \
             /var/cache/apt/archives/partial \
             /var/lib/dpkg 2>/dev/null || true
}

vds_apt_write_sources_deb822() {
    # 兜底：极少数 rootfs 的 apt 会忽略 sources.list（Dir::Etc::sourcelist 被改），
    # 此时用 24.04 原生的 deb822 格式再写一份。
    local base="$1"
    : > /etc/apt/sources.list 2>/dev/null || true
    mkdir -p /etc/apt/sources.list.d 2>/dev/null || true
    cat > /etc/apt/sources.list.d/vds.sources <<EOF
Types: deb
URIs: $base
Suites: noble noble-updates noble-backports noble-security
Components: main restricted universe multiverse
EOF
}

vds_apt_verified_update() {
    local base="$1" out
    # 关键：DNS 故障时 apt 可能已写入残缺或 0 字节的索引，之后它会认为
    # "已是最新"而不再下载 Packages，最终表现为 update 成功、install 却报
    #   E: Unable to locate package
    # 因此每次切源都先清空索引，再更新，并校验 Packages 索引确实存在。
    rm -rf /var/lib/apt/lists/* 2>/dev/null || true
    vds_apt_fix_dirs
    if ! out=$(apt-get update 2>&1); then
        warn "apt-get update 失败（$base）："
        printf '%s\n' "$out" | tail -n 12 | sed 's/^/    /'
        return 1
    fi
    if ! ls /var/lib/apt/lists/*_Packages* >/dev/null 2>&1; then
        warn "APT 索引未生成（$base），以下为诊断信息："
        printf '%s\n' "$out" | tail -n 12 | sed 's/^/    /'
        printf '    架构=%s\n' "$(dpkg --print-architecture 2>/dev/null)"
        printf '    lists 文件数=%s\n' "$(ls -1 /var/lib/apt/lists 2>/dev/null | wc -l)"
        printf '    lists 路径=%s\n' "$(apt-config dump 2>/dev/null | grep -i '^Dir::State::lists' | head -n 1)"
        printf '    源配置：\n'
        sed 's/^/      /' /etc/apt/sources.list 2>/dev/null
        return 1
    fi
    return 0
}

vds_apt_seed_ca_bundle() {
    # 直接用内置的 Mozilla CA 包填上证书，避免 http 引导这一步。
    local target=/etc/ssl/certs/ca-certificates.crt src
    if [ -s "$target" ]; then
        return 0
    fi
    for src in "$LOCAL/share/cacert.pem" "$LOCAL/bin/cacert.pem"; do
        [ -s "$src" ] || continue
        mkdir -p /etc/ssl/certs 2>/dev/null || true
        if cp -f "$src" "$target" 2>/dev/null; then
            info "已写入内置 CA 证书"
            return 0
        fi
    done
    return 1
}

vds_apt_has_certs() {
    [ -s /etc/ssl/certs/ca-certificates.crt ] || \
    [ -s /etc/pki/tls/certs/ca-certificates.crt ]
}

vds_apt_try_mirrors() {
    local base
    for base in "$@"; do
        vds_apt_write_sources "$base"
        if vds_apt_verified_update "$base"; then
            info "APT 镜像: $base"
            return 0
        fi
        # 少数 rootfs 的 apt 会忽略 sources.list，用 deb822 再试一次。
        vds_apt_write_sources_deb822 "$base"
        if vds_apt_verified_update "$base"; then
            info "APT 镜像（deb822）: $base"
            return 0
        fi
        warn "APT 镜像不可用，降级到下一个: $base"
    done
    return 1
}

vds_apt_prepare_sources() {
    vds_apt_ensure_resolv_conf
    vds_apt_seed_ca_bundle || true
    if vds_apt_has_certs; then
        vds_apt_try_mirrors "${VDS_APT_MIRRORS_HTTPS[@]}" && return 0
        warn "https 镜像全部不可用，改用 http 重试"
    else
        info "系统缺少 CA 证书，先用 http 镜像完成引导安装"
    fi
    vds_apt_try_mirrors "${VDS_APT_MIRRORS_HTTP[@]}" && return 0
    error "所有 APT 镜像均不可用，请检查网络或 DNS"
    return 1
}

# 每次进入终端都校验一次 DNS：解析正常时只是一次 getent，开销可忽略；
# 异常则当场修复，避免用户后续手动 apt install 才遇到解析失败。
vds_apt_ensure_resolv_conf || true

ensure_packages_once() {
    local marker_file="/.cache/.packages_ensured"
    local PACKAGES=("command-not-found" "sudo" "xkb-data" "libjemalloc-dev" "ca-certificates")

    # Exit early if already done
    [[ -f "$marker_file" ]] && return 0

    echo 'APT::Install-Recommends "false";' > /etc/apt/apt.conf.d/99norecommends
    echo 'APT::Install-Suggests "false";' >> /etc/apt/apt.conf.d/99norecommends

    # Create cache dir
    mkdir -p "/.cache"

    # Check for missing packages
    local MISSING=()
    for pkg in "${PACKAGES[@]}"; do
        if ! dpkg -s "$pkg" >/dev/null 2>&1; then
            MISSING+=("$pkg")
        fi
    done

    # If nothing missing, just mark as done
    if [ ${#MISSING[@]} -eq 0 ]; then
        touch "$marker_file"
        return 0
    fi

    info "Installing missing packages: ${MISSING[*]}"

    if export DEBIAN_FRONTEND=noninteractive && \
       vds_apt_prepare_sources && \
       apt install -y "${MISSING[@]}"; then
       touch "$marker_file"
       apt-get clean 2>/dev/null || true
       clear
       info "Setup complete."
    else
        # 把环境信息落盘，用户反馈时可直接提供该文件，无需再手工排查。
        {
            echo "time=$(date '+%Y-%m-%d %H:%M:%S')"
            echo "arch=$(dpkg --print-architecture 2>/dev/null)"
            echo "os=$(head -n 3 /etc/os-release 2>/dev/null | tr '\n' ' ')"
            echo "resolv.conf:"; sed 's/^/  /' /etc/resolv.conf 2>/dev/null
            echo "lists 文件数=$(ls -1 /var/lib/apt/lists 2>/dev/null | wc -l)"
            echo "lists 路径=$(apt-config dump 2>/dev/null | grep -i '^Dir::State::lists' | head -n 1)"
            echo "sources.list:"; sed 's/^/  /' /etc/apt/sources.list 2>/dev/null
            echo "sources.list.d:"; ls -1 /etc/apt/sources.list.d 2>/dev/null | sed 's/^/  /'
            echo "apt-cache policy:"; apt-cache policy 2>/dev/null | head -n 20 | sed 's/^/  /'
        } > "/.cache/vds_apt_diag.log" 2>&1 || true
        error "Failed to install packages."
        info "诊断已保存到 /.cache/vds_apt_diag.log，重新打开终端会自动重试。"
        return 1
    fi

    # Update command-not-found database
    update-command-not-found 2>/dev/null || true
}


ensure_packages_once
unset -f ensure_packages_once

if [ ! -f "/.cache/.vds_welcome_shown" ]; then
    VDS_ASCII_ART='██╗   ██╗██████╗ ███████╗
██║   ██║██╔══██╗██╔════╝
██║   ██║██║  ██║███████╗
╚██╗ ██╔╝██║  ██║╚════██║
 ╚████╔╝ ██████╔╝███████║
  ╚═══╝  ╚═════╝ ╚══════╝'

    C_CYAN='\033[38;5;30m'
    C_DIM='\033[38;5;245m'
    C_GRAY='\033[38;5;244m'
    C_GREEN='\033[38;5;35m'
    C_RESET='\033[0m'

    printf '\n'
    printf "${C_DIM}  ╭──────────────────────────────────────╮${C_RESET}\n"
    printf '\n'
    printf "${C_CYAN}%s${C_RESET}\n" "$VDS_ASCII_ART" | sed 's/^/  /'
    printf '\n'
    printf "  ${C_GRAY}VisioDroid Studio${C_RESET} ${C_DIM}· 环境就绪${C_RESET}\n"
    printf '\n'
    printf "${C_DIM}  ╰──────────────────────────────────────╯${C_RESET}\n"
    printf '\n'
    printf "  ${C_GRAY}移动端前端最强IDE，内置终端，支持编辑${C_RESET}\n"
    printf '\n'

    mkdir -p "/.cache"
    touch "/.cache/.vds_welcome_shown"
fi

if [ -x /usr/lib/command-not-found -o -x /usr/share/command-not-found/command-not-found ]; then
	function command_not_found_handle {
	        # check because c-n-f could've been removed in the meantime
                if [ -x /usr/lib/command-not-found ]; then
		   /usr/lib/command-not-found -- "$1"
                   return $?
                elif [ -x /usr/share/command-not-found/command-not-found ]; then
		   /usr/share/command-not-found/command-not-found -- "$1"
                   return $?
		else
		   printf "%s: command not found\n" "$1" >&2
		   return 127
		fi
	}
fi


alias ls='ls --color=auto'
alias grep='grep --color=auto'
alias egrep='egrep --color=auto'
alias fgrep='fgrep --color=auto'
alias pkg='apt'

if [[ -f /initrc ]]; then
    # shellcheck disable=SC1090
    source /initrc
fi

# PRoot 启动时已经用 -w 设置好工作目录，这里只是兜底。chdir 在部分内核
# 上会被 seccomp 拦掉（表现为 "Function not implemented"），所以静默降级，
# 不要在每次打开终端时打印错误。
# shellcheck disable=SC2164
cd "${WKDIR:-}" 2>/dev/null || cd "${HOME:-/}" 2>/dev/null || true
