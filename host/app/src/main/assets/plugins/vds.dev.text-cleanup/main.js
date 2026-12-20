PluginAPI.registerCommand({
  id: "trim_trailing", title: "清理行尾空格", icon: "cleaning_services", onClick: "trimTrailing"
});
PluginAPI.registerCommand({
  id: "collapse_blank", title: "合并多余空行", icon: "compress", onClick: "collapseBlank"
});
PluginAPI.registerCommand({
  id: "tabs_to_spaces", title: "Tab 转 2 空格", icon: "format_indent_increase", onClick: "tabsToSpaces"
});
PluginAPI.registerCommand({
  id: "spaces_to_tabs", title: "2 空格转 Tab", icon: "format_indent_decrease", onClick: "spacesToTabs"
});

function apply(fn, message) {
  var text = PluginAPI.getCurrentFileText();
  if (!text) { PluginAPI.showToast("当前没有可处理的文本"); return; }
  var out = fn(text);
  if (out === text) { PluginAPI.showToast("没有需要修改的内容"); return; }
  if (PluginAPI.setCurrentFileText(out)) {
    PluginAPI.showToast(message + "，减少 " + (text.length - out.length) + " 个字符");
  } else {
    PluginAPI.showToast("当前文件不支持编辑");
  }
}

function trimTrailing() {
  apply(function (t) { return t.replace(/[ \t]+$/gm, ""); }, "已清理行尾空格");
}

function collapseBlank() {
  apply(function (t) { return t.replace(/\n{3,}/g, "\n\n"); }, "已合并多余空行");
}

function tabsToSpaces() {
  apply(function (t) { return t.replace(/\t/g, "  "); }, "已转换为空格缩进");
}

function spacesToTabs() {
  apply(function (t) { return t.replace(/^( {2})+/gm, function (m) { return new Array(m.length / 2 + 1).join("\t"); }); }, "已转换为 Tab 缩进");
}
