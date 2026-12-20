# 赞赏 / 联系作者 / 公告 对接说明

开源版**不内置**任何赞赏、捐赠、收款渠道或联系方式，也不请求任何赞赏名单。
页面保留，但内容全部由 `OpenSourceConfig.kt` 控制，默认空白。

配置文件：`host/app/src/main/kotlin/com/zfsn/visiodroidstudio/OpenSourceConfig.kt`

```kotlin
object OpenSourceConfig {
    /** 项目主页（仓库地址）；留空表示不提供。 */
    const val HOMEPAGE = "https://github.com/<你的账号>/visiodroid-studio"

    /** 更新/公告接口地址；留空表示不启用。 */
    const val UPDATE_ENDPOINT = ""

    /** 作者联系 QQ；留空则相关入口不显示联系方式。 */
    const val AUTHOR_QQ = ""

    /** 赞赏页说明文字；留空显示默认说明。 */
    const val DONATE_TEXT = ""

    /** 赞赏/支持链接；留空不显示按钮。 */
    const val DONATE_URL = ""
}
```

## 1. 自定义赞赏页文字

填写 `DONATE_TEXT`，例如：

```kotlin
const val DONATE_TEXT = "如果这个项目对你有帮助，可以通过下方链接请我喝杯咖啡。"
```

留空时显示默认文案（说明本开源版不内置赞赏渠道）。

## 2. 添加赞赏链接按钮

填写 `DONATE_URL` 后，「支持与致谢」页会出现「前往支持作者」按钮，点击用系统浏览器打开该地址。
可指向爱发电、赞赏码页面、GitHub Sponsors 或你自己的页面。

## 3. 显示 QQ 联系按钮

填写 `AUTHOR_QQ`（纯数字 QQ 号）后显示「QQ 联系作者」按钮，通过 `mqqwpa://` 调起 QQ 临时会话。
留空则按钮不显示。

## 4. 公告

公告数据随更新接口返回（字段 `announcement`），见 `docs/UPDATE_INTEGRATION.md`。
`UPDATE_ENDPOINT` 为空或返回空时，客户端不显示公告。

## 5. 默认行为（不修改配置）

- 无赞赏入口按钮
- 无联系方式
- 无赞赏名单、无「赞助名单补录」等运营内容
- 仅保留说明文字与「开源许可证」入口
