PluginAPI.registerCommand({
  id: "format_json", title: "JSON：格式化当前文件", icon: "data_object", onClick: "formatJson"
});
PluginAPI.registerCommand({
  id: "minify_json", title: "JSON：压缩当前文件", icon: "compress", onClick: "minifyJson"
});
PluginAPI.registerQuickTask({
  id: "validate_json", title: "校验 JSON 语法",
  description: "检查当前文件是否为合法 JSON", icon: "check_circle", onClick: "validateJson"
});

function transform(fn, successText) {
  var text = PluginAPI.getCurrentFileText();
  if (!text) { PluginAPI.showToast("当前没有可处理的文本"); return; }
  try {
    var out = fn(text);
    if (PluginAPI.setCurrentFileText(out)) {
      PluginAPI.showToast(successText + "，共 " + out.length + " 个字符");
    } else {
      PluginAPI.showToast("当前文件不支持编辑");
    }
  } catch (e) {
    PluginAPI.showToast("JSON 解析失败：" + (e && e.message ? e.message : e));
  }
}

function formatJson() {
  transform(function (raw) { return JSON.stringify(JSON.parse(raw), null, 2); }, "格式化完成");
}

function minifyJson() {
  transform(function (raw) { return JSON.stringify(JSON.parse(raw)); }, "压缩完成");
}

function validateJson() {
  var text = PluginAPI.getCurrentFileText();
  if (!text) { PluginAPI.showToast("当前没有可检查的文本"); return; }
  try {
    var value = JSON.parse(text);
    var type = Object.prototype.toString.call(value).slice(8, -1);
    PluginAPI.showToast("JSON 合法，根节点类型：" + type);
  } catch (e) {
    PluginAPI.showToast("JSON 语法错误：" + (e && e.message ? e.message : e));
  }
}
