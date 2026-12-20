PluginAPI.registerCommand({
  id: "color_to_rgb", title: "颜色：HEX 转 RGB", icon: "palette", onClick: "toRgb"
});
PluginAPI.registerCommand({
  id: "color_to_hex", title: "颜色：RGB 转 HEX", icon: "colorize", onClick: "toHex"
});

function selectedColor() {
  var text = PluginAPI.getSelectionText().trim();
  if (!text) { PluginAPI.showToast("请先选中一个颜色值"); return ""; }
  return text;
}

function toRgb() {
  var value = selectedColor();
  if (!value) return;
  var hex = value.replace(/^#/, "");
  if (hex.length === 3) {
    hex = hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
  }
  if (!/^[0-9a-fA-F]{6}$/.test(hex)) { PluginAPI.showToast("不是合法的 HEX 颜色：" + value); return; }
  var r = parseInt(hex.substring(0, 2), 16);
  var g = parseInt(hex.substring(2, 4), 16);
  var b = parseInt(hex.substring(4, 6), 16);
  var out = "rgb(" + r + ", " + g + ", " + b + ")";
  if (PluginAPI.replaceSelection(out)) {
    PluginAPI.writeClipboard(out);
    PluginAPI.showToast("已转换为 " + out + "，并复制到剪贴板");
  }
}

function toHex() {
  var value = selectedColor();
  if (!value) return;
  var match = /rgba?\(\s*(\d{1,3})\s*,\s*(\d{1,3})\s*,\s*(\d{1,3})/i.exec(value);
  if (!match) { PluginAPI.showToast("不是合法的 RGB 颜色：" + value); return; }
  var out = "#" + [match[1], match[2], match[3]].map(function (part) {
    var n = Math.max(0, Math.min(255, parseInt(part, 10)));
    var hex = n.toString(16).toUpperCase();
    return hex.length === 1 ? "0" + hex : hex;
  }).join("");
  if (PluginAPI.replaceSelection(out)) {
    PluginAPI.writeClipboard(out);
    PluginAPI.showToast("已转换为 " + out + "，并复制到剪贴板");
  }
}
