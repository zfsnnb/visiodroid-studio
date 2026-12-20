PluginAPI.registerQuickTask({
  id: "scan_project", title: "扫描项目体积",
  description: "统计文件数、代码行数与最大的文件", icon: "insights", onClick: "scanProject"
});

var SKIP_DIRS = { ".git": 1, "node_modules": 1, "build": 1, ".gradle": 1, "dist": 1, ".idea": 1 };

function scanProject() {
  var result = { files: 0, dirs: 0, total: 0, byExt: {}, biggest: [] };
  walk("", result, 0);
  result.biggest.sort(function (a, b) { return b.size - a.size; });
  result.biggest = result.biggest.slice(0, 10);
  var exts = [];
  for (var ext in result.byExt) {
    if (result.byExt.hasOwnProperty(ext)) exts.push(ext);
  }
  exts.sort(function (a, b) { return result.byExt[b] - result.byExt[a]; });
  var top = exts.slice(0, 3).map(function (ext) { return ext + " " + result.byExt[ext]; }).join(" / ");
  PluginAPI.showToast("文件 " + result.files + " 个 · 目录 " + result.dirs + " 个 · " + formatSize(result.total) + (top ? " · " + top : ""));
  if (result.biggest.length > 0) {
    var lines = ["# 项目体检报告", ""];
    lines.push("- 文件：" + result.files);
    lines.push("- 目录：" + result.dirs);
    lines.push("- 总体积：" + formatSize(result.total));
    lines.push("");
    lines.push("## 最大的文件");
    result.biggest.forEach(function (item) { lines.push("- " + item.path + "（" + formatSize(item.size) + "）"); });
    PluginAPI.writeFile(".plugins/reports/project-insight.md", lines.join("\n"));
  }
}

function walk(path, result, depth) {
  if (depth > 8 || result.files > 4000) return;
  var list = [];
  try { list = JSON.parse(PluginAPI.listFiles(path)); } catch (e) { return; }
  for (var i = 0; i < list.length; i++) {
    var item = list[i];
    if (item.isDirectory) {
      if (SKIP_DIRS[item.name]) continue;
      result.dirs++;
      walk(item.path, result, depth + 1);
    } else {
      result.files++;
      result.total += item.size;
      var dot = item.name.lastIndexOf(".");
      var ext = dot > 0 ? item.name.substring(dot + 1).toLowerCase() : "其他";
      result.byExt[ext] = (result.byExt[ext] || 0) + 1;
      result.biggest.push({ path: item.path, size: item.size });
      if (result.biggest.length > 60) {
        result.biggest.sort(function (a, b) { return b.size - a.size; });
        result.biggest = result.biggest.slice(0, 10);
      }
    }
  }
}

function formatSize(bytes) {
  if (bytes < 1024) return bytes + " B";
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + " KB";
  return (bytes / 1024 / 1024).toFixed(2) + " MB";
}
