PluginAPI.registerQuickTask({
  id: "collect_todo", title: "收集项目 TODO",
  description: "扫描注释中的待办并写入报告", icon: "checklist", onClick: "collectTodos"
});

var CODE_EXTS = { html: 1, htm: 1, css: 1, scss: 1, less: 1, js: 1, jsx: 1, ts: 1, tsx: 1, kt: 1, kts: 1, java: 1, py: 1, go: 1, rs: 1, md: 1, json: 1, xml: 1 };
var SKIP_DIRS = { ".git": 1, "node_modules": 1, "build": 1, ".gradle": 1, "dist": 1 };
var MAX_FILES = 300;

function collectTodos() {
  var hits = [];
  var scanned = 0;
  walk("", hits, 0, { count: 0 });
  function walk(path, hits, depth, state) {
    if (depth > 8 || state.count > MAX_FILES) return;
    var list = [];
    try { list = JSON.parse(PluginAPI.listFiles(path)); } catch (e) { return; }
    for (var i = 0; i < list.length; i++) {
      var item = list[i];
      if (item.isDirectory) {
        if (!SKIP_DIRS[item.name]) walk(item.path, hits, depth + 1, state);
        continue;
      }
      var dot = item.name.lastIndexOf(".");
      var ext = dot > 0 ? item.name.substring(dot + 1).toLowerCase() : "";
      if (!CODE_EXTS[ext] || item.size > 200 * 1024) continue;
      state.count++;
      scanned++;
      if (state.count > MAX_FILES) return;
      var text = PluginAPI.readFile(item.path);
      if (!text) continue;
      var lines = text.split("\n");
      for (var line = 0; line < lines.length; line++) {
        var match = /(TODO|FIXME|HACK)\b[:：\s]*(.*)/.exec(lines[line]);
        if (match) {
          hits.push({ file: item.path, line: line + 1, tag: match[1], text: match[2].trim() });
        }
      }
    }
  }

  if (hits.length === 0) {
    PluginAPI.showToast("扫描 " + scanned + " 个文件，没有发现待办");
    return;
  }
  var report = ["# TODO 清单", "", "扫描 " + scanned + " 个文件，共 " + hits.length + " 条待办。", ""];
  hits.forEach(function (hit) {
    report.push("- [" + hit.tag + "] " + hit.file + ":" + hit.line + " — " + (hit.text || "（无描述）"));
  });
  PluginAPI.writeFile(".plugins/reports/todo-list.md", report.join("\n"));
  PluginAPI.showToast("发现 " + hits.length + " 条待办，已写入 .plugins/reports/todo-list.md");
}
