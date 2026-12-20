# 更新与公告对接

开源版保留"检查更新"与"公告"界面，但不内置任何官方服务。默认实现返回"已是最新 / 无公告"，
你只需实现一个数据接口即可对接任意平台（GitHub Releases、Gitee、自建 API、应用商店）。

## 1. 接口约定

建议提供一个 GET 接口，返回如下 JSON：

```json
{
  "showUpdate": true,
  "update": {
    "version": "1.2.0",
    "versionCode": 120,
    "downloadUrl": "https://example.com/app-1.2.0.apk",
    "changelog": "本次更新内容，一句话说明。",
    "releaseDate": "2026-12-20",
    "md5": "d41d8cd98f00b204e9800998ecf8427e",
    "force": false,
    "optional": true,
    "dialogTitle": "发现新版本"
  },
  "history": [
    {
      "ver": "1.2.0",
      "date": "2026-12-20",
      "desc": "本次更新内容，一句话说明。"
    }
  ],
  "announcement": {
    "id": "announcement-001",
    "title": "公告标题",
    "content": "纯文本内容",
    "htmlContent": "<p>富文本内容（可选，优先于 content）</p>",
    "releaseDate": "2026-12-20",
    "important": false
  }
}
```

字段说明：

| 字段 | 必填 | 说明 |
|---|---|---|
| `showUpdate` | 是 | `false` 时客户端不提示更新 |
| `versionCode` | 是 | 与 `BuildConfig.VERSION_CODE` 比较，大于当前值才提示 |
| `downloadUrl` | 是 | 必须是可直接下载 APK 的直链 |
| `md5` | 否 | 提供后客户端会校验下载完整性 |
| `force` / `optional` | 否 | `force=true` 时不可跳过 |
| `announcement` | 否 | 为 `null` 时不显示公告 |

## 2. 对接 GitHub Releases 示例

```kotlin
// 伪代码：把 releases/latest 映射为本项目的数据模型
val release = api.getLatestRelease("owner/repo")
RemoteUpdateInfo(
    version = release.tagName.removePrefix("v"),
    versionCode = release.tagName.removePrefix("v").toVersionCode(),
    downloadUrl = release.assets.first { it.name.endsWith(".apk") }.browserDownloadUrl,
    changelog = release.body.lineSequence().first(),
    releaseDate = release.publishedAt.take(10),
    md5 = ""
)
```

## 3. 对接应用商店

若不自行分发 APK，可让 `downloadUrl` 指向应用商店页面，并在代码中改为
`Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl))` 打开，无需下载逻辑。

## 4. 关闭更新检查

在 `UpdateScreen` 的入口处直接返回，或让接口恒返回 `showUpdate=false`。
建议保留界面，方便后续启用。
