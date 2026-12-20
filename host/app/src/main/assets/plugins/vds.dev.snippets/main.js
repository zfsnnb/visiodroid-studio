PluginAPI.registerCommand({
  id: "snippet_html", title: "片段：HTML5 骨架", icon: "html", onClick: "insertHtml"
});
PluginAPI.registerCommand({
  id: "snippet_fetch", title: "片段：fetch 请求", icon: "cloud_download", onClick: "insertFetch"
});
PluginAPI.registerCommand({
  id: "snippet_css", title: "片段：CSS 重置", icon: "css", onClick: "insertCss"
});
PluginAPI.registerCommand({
  id: "snippet_kotlin", title: "片段：Kotlin 数据类", icon: "data_object", onClick: "insertKotlin"
});

var SNIPPETS = {
  html: '<!DOCTYPE html>\n<html lang="zh-CN">\n<head>\n  <meta charset="UTF-8" />\n  <meta name="viewport" content="width=device-width, initial-scale=1.0" />\n  <title>页面标题</title>\n</head>\n<body>\n  \n</body>\n</html>\n',
  fetch: 'async function request(url, options = {}) {\n  const response = await fetch(url, options);\n  if (!response.ok) {\n    throw new Error(`HTTP ${response.status}`);\n  }\n  return response.json();\n}\n',
  css: '*, *::before, *::after { box-sizing: border-box; }\nhtml, body { margin: 0; padding: 0; }\nbody { font-family: system-ui, -apple-system, sans-serif; line-height: 1.6; }\nimg { max-width: 100%; display: block; }\n',
  kotlin: 'data class Item(\n    val id: Long,\n    val title: String,\n    val description: String? = null\n)\n'
};

function insert(kind, label) {
  if (PluginAPI.insertText(SNIPPETS[kind])) {
    PluginAPI.showToast("已插入" + label);
  } else {
    PluginAPI.showToast("当前文件不支持插入");
  }
}

function insertHtml() { insert("html", " HTML5 骨架"); }
function insertFetch() { insert("fetch", " fetch 请求"); }
function insertCss() { insert("css", " CSS 重置"); }
function insertKotlin() { insert("kotlin", " Kotlin 数据类"); }
