set -e
source "$LOCAL/bin/utils"
case "$1" in
  --uninstall) npm uninstall -g --prefix /usr yaml-language-server; exit 0;;
  --update) npm_update_global yaml-language-server; exit 0;;
esac
if ! command_exists node || ! command_exists npm; then install_nodejs; fi
npm_install_global yaml-language-server
test -x /usr/bin/yaml-language-server
info 'YAML language server installed successfully.'
