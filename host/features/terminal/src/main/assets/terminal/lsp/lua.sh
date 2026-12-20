set -e
source "$LOCAL/bin/utils"
die() {
  printf '%s\n' "$1" >&2
  exit 1
}
ROOT=/opt/lua-language-server
BIN="$ROOT/emmylua_ls"
RAW_BASE="https://raw.githubusercontent.com/RohitKushvaha01/Lua-LSP/main/bin"
MIRROR_BASE="https://ghproxy.net/https://raw.githubusercontent.com/RohitKushvaha01/Lua-LSP/main/bin"
case "$(uname -m)" in
  aarch64|arm64) ARCH="arm64-v8a" ;;
  armv7l|armv8l|arm) ARCH="armeabi-v7a" ;;
  x86_64|amd64) ARCH="x86_64" ;;
  *) die "当前设备 ABI 不受 Lua-LSP 支持：$(uname -m)" ;;
esac
case "$1" in
  --uninstall) rm -rf "$ROOT"; exit 0;;
  --update) rm -rf "$ROOT";;
esac
if ! command_exists curl; then
  die '安装 Lua 语言服务器需要 curl，请先在终端安装 curl。'
fi
mkdir -p "$ROOT"
TMP_BIN="$BIN.download"
rm -f "$TMP_BIN"
downloaded=0
for base in "$MIRROR_BASE" "$RAW_BASE"; do
  if curl -fL --retry 2 --connect-timeout 15 "$base/$ARCH/emmylua_ls" -o "$TMP_BIN"; then
    downloaded=1
    break
  fi
done
if [ "$downloaded" -ne 1 ]; then
  rm -f "$TMP_BIN"
  die 'Lua LSP 下载失败。请检查网络，或开启 VPN 后重试。'
fi
mv "$TMP_BIN" "$BIN"
chmod 755 "$BIN"
test -x "$BIN"
info 'Lua language server installed successfully.'
