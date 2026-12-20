set -e
source "$LOCAL/bin/utils"
case "$1" in
  --uninstall) npm uninstall -g --prefix /usr vscode-langservers-extracted; exit 0;;
  --update) npm_update_global vscode-langservers-extracted; exit 0;;
esac
if ! command_exists node || ! command_exists npm; then install_nodejs; fi
npm_install_global vscode-langservers-extracted
test -x /usr/bin/vscode-json-language-server
info 'JSON language server installed successfully.'
