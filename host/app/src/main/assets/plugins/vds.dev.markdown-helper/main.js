PluginAPI.registerCommand({
  id: "markdown_toc", title: "Markdown：生成目录", icon: "list", onClick: "generateToc"
});
PluginAPI.registerCommand({
  id: "markdown_stats", title: "Markdown：统计字数", icon: "analytics", onClick: "showStats"
});

function generateToc() {
  var text = PluginAPI.getCurrentFileText();
  if (!text) { PluginAPI.showToast("当前没有可处理的文本"); return; }
  var lines = text.split("\n");
  var items = [];
  var inCode = false;
  for (var i = 0; i < lines.length; i++) {
    var line = lines[i];
    if (/^\s*(```|~~~)/.test(line)) { inCode = !inCode; continue; }
    if (inCode) continue;
    var match = /^(#{1,6})\s+(.+?)\s*$/.exec(line);
    if (!match) continue;
    var level = match[1].length;
    var title = match[2].replace(/[`*_]/g, "").trim();
    if (!title) continue;
    var indent = "";
    for (var j = 1; j < level; j++) indent += "  ";
    items.push(indent + "- [" + title + "](#" + anchorOf(title) + ")");
  }
  if (items.length === 0) { PluginAPI.showToast("没有找到 Markdown 标题"); return; }
  var block = "\n" + items.join("\n") + "\n";
  if (PluginAPI.insertText(block)) {
    PluginAPI.showToast("已插入 " + items.length + " 条目录");
  } else {
    PluginAPI.showToast("当前文件不支持插入");
  }
}

function anchorOf(title) {
  return title.toLowerCase()
    .replace(/[^\w\u4e00-\u9fff\s-]/g, "")
    .replace(/\s+/g, "-");
}

function showStats() {
  var text = PluginAPI.getCurrentFileText();
  if (!text) { PluginAPI.showToast("当前没有可统计的文本"); return; }
  var chars = text.replace(/\s/g, "").length;
  var lines = text.split("\n").length;
  var headings = (text.match(/^#{1,6}\s+/gm) || []).length;
  var minutes = Math.max(1, Math.ceil(chars / 400));
  PluginAPI.showToast(chars + " 字 · " + lines + " 行 · " + headings + " 个标题 · 约 " + minutes + " 分钟");
}
