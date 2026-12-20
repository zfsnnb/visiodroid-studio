PluginAPI.registerCommand({
  id: "html_balance", title: "HTML：检查标签配对", icon: "code", onClick: "checkBalance"
});
PluginAPI.registerCommand({
  id: "html_meta", title: "HTML：插入移动端与 SEO 标签", icon: "add", onClick: "insertMeta"
});

var VOID_TAGS = { area: 1, base: 1, br: 1, col: 1, embed: 1, hr: 1, img: 1, input: 1, link: 1, meta: 1, param: 1, source: 1, track: 1, wbr: 1 };

function checkBalance() {
  var text = PluginAPI.getCurrentFileText();
  if (!text) { PluginAPI.showToast("当前没有可检查的文本"); return; }
  var stack = [];
  var errors = 0;
  var regex = /<\/?([a-zA-Z][\w-]*)(?:\s[^>]*)?>/g;
  var match;
  while ((match = regex.exec(text)) !== null) {
    var isClose = match[0].charAt(1) === "/";
    var tag = match[1].toLowerCase();
    if (VOID_TAGS[tag] || match[0].slice(-2) === "/>") continue;
    if (!isClose) {
      stack.push(tag);
    } else if (stack.length === 0) {
      errors++;
    } else if (stack[stack.length - 1] === tag) {
      stack.pop();
    } else {
      errors++;
    }
  }
  if (errors === 0 && stack.length === 0) {
    PluginAPI.showToast("标签配对正常");
  } else {
    PluginAPI.showToast("发现 " + (errors + stack.length) + " 处可能未闭合的标签");
  }
}

function insertMeta() {
  var block = '<meta name="viewport" content="width=device-width, initial-scale=1.0" />\n' +
    '<meta name="description" content="" />\n' +
    '<meta property="og:title" content="" />\n' +
    '<meta property="og:description" content="" />\n';
  if (PluginAPI.insertText(block)) {
    PluginAPI.showToast("已插入移动端与 SEO 标签");
  } else {
    PluginAPI.showToast("当前文件不支持插入");
  }
}
