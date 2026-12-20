set -e
source "$LOCAL/bin/utils"
case "$1" in
  --uninstall) npm uninstall -g --prefix /usr pyright; exit 0;;
  --update) npm_update_global pyright; exit 0;;
esac
if ! command_exists node || ! command_exists npm; then install_nodejs; fi
npm_install_global pyright
test -x /usr/bin/pyright-langserver
info 'Python language server installed successfully.'
