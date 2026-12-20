# VisioDroid Studio 插件开发指南

本指南面向在 VisioDroid Studio 中开发、调试和分发扩展的开发者。插件运行在宿主提供的 Rhino JavaScript 沙箱中，通过 `PluginAPI` 声明界面贡献、读取编辑器上下文并提供操作入口。

> 适用版本：VisioDroid Studio 1.0.47 及以后。界面扩展遵循 Material 3 的色调、间距与触控规范。

## 1. 插件目录

每个插件放在项目根目录的 `.plugins` 下，使用独立子目录。目录名建议与 `plugin.json` 中的 `id` 一致。

```text
.plugins/
└── my-plugin/
    ├── plugin.json
    ├── main.js
    └── assets/
```

插件也可以安装到全局目录，在多个项目之间复用。全局插件与项目插件使用同一套清单格式；插件中心支持切换作用域、启用、禁用和删除。

## 2. 最小可用插件

### 2.1 plugin.json

```json
{
  "id": "my-plugin",
  "name": "我的插件",
  "version": "1.0.0",
  "author": "your-name",
  "description": "一句话说明插件解决的问题",
  "main": "main.js",
  "permissions": ["editor", "toast", "ui"]
}
```

字段说明：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | String | 是 | 全局唯一标识，建议使用 kebab-case |
| `name` | String | 是 | 插件中心显示的标题 |
| `version` | String | 是 | 建议遵循语义化版本 |
| `author` | String | 否 | 作者或团队名称 |
| `description` | String | 否 | 插件卡片中的一句话简介 |
| `main` | String | 是 | 入口脚本，相对于插件目录 |
| `permissions` | Array | 否 | 声明插件需要的宿主能力 |

### 2.2 main.js

```javascript
PluginAPI.registerTopBarAction({
  id: "hello",
  title: "打个招呼",
  icon: "waving_hand",
  onClick: "sayHello"
});

function sayHello() {
  PluginAPI.showToast("插件已运行");
}
```

保存后回到插件中心，点击刷新；插件应出现在“已安装插件”列表。若出现加载错误，卡片会显示宿主返回的具体原因。

## 3. 生命周期与作用域

- 插件在宿主刷新、项目切换或应用启动时加载。
- `main.js` 顶层代码应只做注册，不应执行耗时任务。
- 插件按 `id` 唯一识别；重复安装可能覆盖同一作用域中的旧版本。
- 项目插件只对当前项目生效；全局插件跨项目生效。
- 删除插件会移除插件目录，宿主不会保留插件内部状态。

建议在入口脚本中先注册全部贡献，再定义被回调的函数。宿主按 `order` 升序排列同一位置的操作。

## 4. UI 贡献 API

### 4.1 统一贡献入口

```javascript
PluginAPI.registerContribution({
  id: "format_current",
  placement: "toolbar",
  title: "格式化当前文件",
  icon: "auto_fix_high",
  color: "primary",
  order: 20,
  visibleWhen: "file_open & editable",
  enabledWhen: "editable",
  onClick: "formatCurrentFile"
});
```

`placement` 支持 `toolbar`、`overflow_menu`、`file_context`、`status_bar`、`sidebar`、`tab_action` 与 `console_action`。`visibleWhen` 和 `enabledWhen` 支持上下文标志、`!`、`&`、`|` 组合。

### 4.2 顶部工具栏按钮

```javascript
PluginAPI.registerTopBarAction({
  id: "run_fmt",
  title: "格式化代码",
  icon: "auto_fix_high",
  onClick: "onFormatClick",
  enabled: true
});
```

每个插件建议最多注入 2 个顶栏按钮。顶栏空间有限，低频操作应放到更多菜单。

### 4.3 更多菜单

```javascript
PluginAPI.registerOverflowMenuItem({
  id: "about_plugin",
  title: "关于此插件",
  icon: "info",
  onClick: "onAboutClick"
});
```

### 4.4 编辑器横幅

```javascript
PluginAPI.registerEditorBanner({
  id: "lint_warning",
  title: "发现 3 处语法警告",
  subtitle: "点击查看详情并一键修复",
  icon: "warning",
  actionLabel: "查看",
  onClick: "onLintClick"
});
```

横幅适合持续性提示。短期通知优先使用 `PluginAPI.showToast`，不要每帧刷新横幅。

### 4.5 UI 插槽

```javascript
PluginAPI.registerUiSlot({
  id: "git_status",
  anchor: "editor.tabs.after",
  kind: "card",
  title: "Git: main 分支",
  subtitle: "2 个文件已修改，尚未提交",
  icon: "commit",
  actionLabel: "提交",
  onClick: "onGitCommit",
  priority: 5
});
```

`kind` 可为 `card`、`chip` 或 `banner`。`priority` 越大越靠前。

### 4.6 支持的锚点

| 锚点 | 位置 | 适用场景 |
|---|---|---|
| `editor.header` | 编辑器内容区顶部 | 全局提示、任务进度 |
| `editor.tabs.after` | 标签栏正下方 | 分组信息、快捷开关 |
| `editor.footer` | 编辑器内容区底部 | 汇总信息、日志入口 |
| `editor.status.after` | 状态栏后 | 编码、换行符等轻量状态 |
| `drawer.top` | 左侧文件树顶部 | 文件搜索、项目筛选 |
| `drawer.bottom` | 左侧文件树底部 | 存储用量、快捷创建 |

### 4.7 状态栏、FAB、命令与侧栏

```javascript
PluginAPI.registerStatusBarItem({
  id: "word_count",
  label: "128 字",
  icon: "text_fields",
  onClick: "onWordCount"
});

PluginAPI.registerFabAction({
  id: "quick_task",
  title: "快捷任务",
  icon: "bolt",
  onClick: "onQuickTask"
});

PluginAPI.registerCommand({
  id: "plugin_hello",
  title: "插件：打招呼",
  onClick: "sayHello"
});

PluginAPI.registerSidebar({
  id: "plugin_sidebar",
  title: "扩展面板",
  icon: "widgets",
  onClick: "onOpenSidebar"
});
```

其余可用注册方法：`registerBreadcrumbBadge`、`registerSymbolKey`、`registerEditorNotice`、`registerContextAction`、`registerQuickTask`。

## 5. 编辑器数据 API

| 方法 | 作用 |
|---|---|
| `PluginAPI.getCurrentFileText()` | 读取当前打开文件的文本 |
| `PluginAPI.setCurrentFileText(text)` | 替换当前文件内容 |
| `PluginAPI.getSelectionText()` | 读取当前选区 |
| `PluginAPI.replaceSelection(text)` | 替换当前选区 |
| `PluginAPI.readFile(path)` | 读取项目内文件 |
| `PluginAPI.writeFile(path, content)` | 写入项目内文件 |
| `PluginAPI.listFiles(path)` | 列出目录内容 |
| `PluginAPI.deleteFile(path)` | 删除文件，调用前应让用户确认 |
| `PluginAPI.getSavedData(key, default)` | 读取插件持久化数据 |
| `PluginAPI.saveData(key, value)` | 保存插件数据 |
| `PluginAPI.readClipboard()` / `writeClipboard(text)` | 读取或写入剪贴板 |
| `PluginAPI.projectPath` | 当前项目绝对路径 |
| `PluginAPI.pluginId` / `pluginName` | 当前插件标识与名称 |

示例：在光标处插入当前时间。

```javascript
const now = new Date().toISOString();
const selected = PluginAPI.getSelectionText();
PluginAPI.replaceSelection(selected + now);
PluginAPI.showToast("已插入时间");
```

## 6. 权限模型

插件只能使用清单中声明的能力。未声明的权限不会生效。

| 权限键 | 中文含义 | 能力边界 |
|---|---|---|
| `editor` | 编辑文件 | 修改当前文件内容 |
| `editor.selection` | 编辑选区 | 替换或插入选中文字 |
| `file` | 读取项目 | 读取项目内文件 |
| `write` | 写入文件 | 新建或覆盖项目文件 |
| `toast` | 界面提示 | 显示轻提示 |
| `clipboard` | 剪贴板 | 读取或写入剪贴板 |
| `network` | 网络 | 发起网络请求 |
| `ui` | 界面组件 | 注入界面贡献 |
| `storage` | 本地数据 | 保存插件配置 |

原则：只申请完成功能所必需的权限；涉及删除、覆盖和外部网络时，应提供明确的操作提示。

## 7. 样式与交互建议

- 使用宿主提供的界面贡献，不要自绘整套编辑器外壳。
- 操作文字简洁明确；图标只作为补充，不替代无障碍说明。
- 高频操作放在工具栏，低频操作放入更多菜单。
- 对破坏性操作使用确认流程，不要依赖一次点击立即删除。
- 避免在 `onClick` 内执行长耗时同步任务；优先触发宿主已有的异步流程。
- 插件 UI 应适配浅色、深色和动态取色主题，不要在业务中硬编码品牌色。

## 8. 调试与错误处理

1. 在插件中心查看插件卡片的错误信息。
2. 缩小问题范围：先保留一个注册调用，再逐步添加其他贡献。
3. 检查 `plugin.json` 是否为合法 JSON，`id` 是否与其他插件冲突。
4. 检查回调函数是否已在 `main.js` 中定义，函数名大小写是否一致。
5. 若插件未出现在列表，尝试刷新或重新打开当前项目。

插件沙箱不提供 Android 系统 API、真实文件系统对象或编辑器内核对象。尝试访问这些对象会导致加载或运行失败。

## 9. 导出与分享

开发文档页支持以下操作：

- **打开 Markdown**：读取设备上的 `.md` 文件并在界面中渲染。
- **导出 Markdown**：通过系统文件选择器保存当前文档。
- **分享**：调用 Android 分享面板发送 Markdown 原文。
- **复制**：复制当前 Markdown 原文到剪贴板。

建议在分享前检查文档中是否包含本地路径、密钥、Token 或内部接口地址。

## 10. 发布前检查清单

- [ ] `plugin.json` 的 `id`、`name`、`version` 完整且唯一
- [ ] 只声明实际使用的权限
- [ ] 所有回调函数均存在且无拼写错误
- [ ] 深色主题和大字体下界面无截断
- [ ] 破坏性操作有确认步骤
- [ ] 插件目录可被完整删除，不依赖项目外路径
- [ ] 在干净项目中完成一次安装、启用、禁用与卸载验证

---

如有新的宿主 API 或锚点加入，以插件中心内的实时文档和当前版本说明为准。
