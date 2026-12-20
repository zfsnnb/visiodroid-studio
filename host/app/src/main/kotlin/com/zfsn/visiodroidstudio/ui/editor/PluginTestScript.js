// 保存为 main.js 后放进插件目录即可测试
// manifest 示例：
// {
//   "id": "demo.plugin",
//   "name": "Demo Plugin",
//   "main": "main.js",
//   "version": "1.0.0"
// }

print("Demo plugin loaded: " + PluginAPI.getPluginName() + " (" + PluginAPI.getPluginId() + ")")
PluginAPI.showToast("Demo plugin started")

PluginAPI.registerEditorBanner({
  id: "demo_banner",
  title: "开发测试插件已启用",
  subtitle: "用于验证插件 UI 注入是否正常",
  actionLabel: "提示",
  icon: "info",
  onClick: "onBannerClick"
})

PluginAPI.registerTopBarAction({
  id: "demo_topbar",
  title: "Demo",
  icon: "build",
  onClick: "onTopBarClick"
})
PluginAPI.registerUiSlotItem({
  id: "demo_title_slot",
  slot: "editor.topbar.title",
  label: "DEV",
  icon: "settings",
  style: "chip",
  onClick: "onSlotClick"
})

PluginAPI.registerUiSlotItem({
  id: "demo_tabs_slot",
  slot: "editor.tabs.after",
  label: "Tabs After",
  icon: "add",
  style: "button",
  onClick: "onSlotClick"
})

PluginAPI.registerUiSlotItem({
  id: "demo_header_slot",
  slot: "editor.editor.header",
  label: "Header Card",
  subtitle: "Editor header injection",
  icon: "palette",
  style: "card",
  onClick: "onSlotClick"
})

PluginAPI.registerUiSlotItem({
  id: "demo_footer_slot",
  slot: "editor.editor.footer",
  label: "Footer Chip",
  style: "chip",
  onClick: "onSlotClick"
})

PluginAPI.registerStatusBarItem({
  id: "demo_status",
  label: "Demo Ready",
  icon: "code",
  onClick: "onStatusClick"
})

PluginAPI.registerBreadcrumbBadge({
  id: "demo_badge",
  text: "DEV",
  color: "primary",
  onClick: "onBadgeClick"
})

PluginAPI.registerFabAction({
  id: "demo_fab",
  title: "Demo FAB",
  icon: "add",
  onClick: "onFabClick"
})

function onTopBarClick() {
  PluginAPI.showToast("Top bar clicked")
}
function onSlotClick() {
  PluginAPI.showToast("UI slot clicked")
}
function onStatusClick() {
  PluginAPI.showToast("Status bar clicked")
}
function onBadgeClick() {
  PluginAPI.showToast("Badge clicked")
}
function onFabClick() {
  PluginAPI.showToast("FAB clicked")
}
function onBannerClick() {
  PluginAPI.showToast("Banner clicked")
}
