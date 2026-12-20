package com.rk.utils

import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.os.Handler
import android.widget.Toast
import androidx.annotation.StringRes
import com.rk.VdsTerminalAdapter
import com.rk.file.BuiltinFileType
import com.rk.resources.getQuantityString
import com.rk.resources.getString
import com.rk.resources.plurals
import com.rk.resources.strings
import com.caverock.androidsvg.SVG
import android.graphics.drawable.Drawable
import android.graphics.drawable.PictureDrawable
import java.io.File
import java.io.InputStream

var application: Application? = null

fun getTempDir(): File = File(application!!.cacheDir, "xed-terminal").apply { mkdirs() }
fun isMainThread(): Boolean = Looper.myLooper() == Looper.getMainLooper()
fun dpToPx(dp: Float, ctx: Context): Int = (dp * ctx.resources.displayMetrics.density).toInt()
fun getSourceDirOfPackage(context: Context, packageName: String): String? = runCatching {
    context.packageManager.getApplicationInfo(packageName, 0).sourceDir
}.getOrNull()

/** 显示短提示。LSP/文件操作经常运行在 IO 或 Default 协程，必须切回主线程。 */
fun toast(message: String?) {
    if (message.isNullOrBlank()) return

    val app = application ?: return
    val show = {
        runCatching {
            val context = VdsTerminalAdapter.currentActivity() ?: app
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }.onFailure { it.printStackTrace() }
        Unit
    }

    if (isMainThread()) show() else Handler(Looper.getMainLooper()).post(show)
}
fun toast(@StringRes message: Int) = toast(application?.getString(message))

/**
 * 当前用于承载对话框的 Activity。
 *
 * 优先使用 VDS 主界面 Activity（LSP 的诊断消息弹窗需要显示在编辑器上），
 * 回退到终端 Activity。
 */
private fun currentDialogActivity(): Activity? =
    VdsTerminalAdapter.currentActivity() ?: com.rk.activities.terminal.Terminal.instance

fun errorDialog(@StringRes message: Int) = errorDialog(msg = application?.getString(message).orEmpty())

fun errorDialog(msg: String, activity: Activity? = currentDialogActivity()) {
    activity ?: return
    activity.runOnUiThread {
        AlertDialog.Builder(activity).setTitle(strings.error.getString()).setMessage(msg)
            .setPositiveButton(android.R.string.ok, null).show()
    }
}

fun errorDialog(throwable: Throwable, activity: Activity? = currentDialogActivity()) =
    errorDialog(msg = throwable.message ?: throwable.toString(), activity = activity)

fun dialogRes(
    activity: Activity? = currentDialogActivity(),
    title: String? = null,
    msg: String,
    @StringRes okRes: Int = android.R.string.ok,
    onCancel: () -> Unit = {},
    cancelable: Boolean = true,
    onOk: () -> Unit = {},
) {
    activity ?: return
    activity.runOnUiThread {
        AlertDialog.Builder(activity).apply {
            title?.let(::setTitle)
            setMessage(msg)
            setCancelable(cancelable)
            setNegativeButton(android.R.string.cancel) { _, _ -> onCancel() }
            setPositiveButton(okRes) { _, _ -> onOk() }
        }.show()
    }
}

fun Context.openUrl(url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        if (this@openUrl !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { startActivity(intent) }
        .onFailure {
            it.printStackTrace()
            toast("无法打开链接")
        }
}

/** LSP 设置页顶部信息块跳转的在线文档地址。原封搬迁自上游 `Utils.kt:143`。 */
fun Context.openDocs(page: String) {
    openUrl("https://xed-editor.github.io/Xed-Docs/docs/$page")
}

fun isSystemInDarkTheme(ctx: Context): Boolean =
    (ctx.resources.configuration.uiMode and 0x30) == 0x20

fun copyToClipboard(label: String, text: String, showToast: Boolean = true) {
    val clipboard = application!!.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    if (showToast) {
        toast(strings.copied)
    }
}

fun copyToClipboard(text: String, showToast: Boolean = true) {
    copyToClipboard(label = "VisioDroidStudio", text = text, showToast = showToast)
}

/**
 * 把逗号或空格分隔的扩展名字符串解析为统一的扩展名列表（不含点）。
 *
 * 原封搬迁自上游 `Utils.kt:406`，供外部 LSP 服务器对话框校验扩展名输入。
 */
fun parseExtensions(input: String): List<String> {
    return input.split(",", " ").map { it.trim().trimStart('.') }.filter { it.isNotEmpty() }
}

/**
 * 相对时间描述，用于 LSP 实例卡片显示运行时长。
 *
 * 原封搬迁自上游 `Utils.kt:410`。
 */
fun timeAgo(currentTimeMillis: Long, startTimeMillis: Long): String? {
    if (startTimeMillis == -1L) return null

    val diff = (currentTimeMillis - startTimeMillis)
    if (diff < 0) return null

    val seconds = (diff / 1000).toInt()
    val minutes = seconds / 60
    val hours = minutes / 60
    val days = hours / 24

    if (seconds < 1) return strings.time_just_now.getString()

    return when {
        seconds < 60 -> plurals.time_seconds_ago.getQuantityString(seconds, seconds)
        minutes < 60 -> plurals.time_minutes_ago.getQuantityString(minutes, minutes)
        hours < 24 -> plurals.time_hours_ago.getQuantityString(hours, hours)
        else -> plurals.time_days_ago.getQuantityString(days, days)
    }
}

/** 加载 SVG 为 Drawable。原封搬迁自上游 `Utils.kt:431`。 */
fun loadSvg(inputStream: InputStream): Drawable? {
    val svg =
        try {
            SVG.getFromInputStream(inputStream)
        } catch (_: Exception) {
            return null
        }

    return PictureDrawable(svg.renderToPicture())
}

// ── 二进制文件检测 ─────────────────────────────────────────────────────────
// 原封搬迁自上游 `Utils.kt:342-373`。代码搜索用它跳过二进制文件，
// 避免把图片/压缩包/可执行文件的字节当文本匹配。

/** 按内容判断是否为二进制：含 NUL 字符，或异常控制字符占比超过 30%。 */
fun hasBinaryChars(text: String): Boolean {
    val threshold = 0.3
    val checkedCharacters = 1024

    val checkText = text.take(checkedCharacters)
    if (checkText.isEmpty()) return false

    // Null character
    if (checkText.any { it.code == 0 }) return true

    // Amount of unusual control characters
    val unusualCharCount = checkText.count { c ->
        c.isISOControl() && c.code != 9 && c.code != 10 && c.code != 12 && c.code != 13
    }

    // If the amount of unusual control chars in the file content is over 30%
    return unusualCharCount.toDouble() / checkText.length > threshold
}

private val binaryExtensions: Set<String> =
    (BuiltinFileType.IMAGE.extensions +
            BuiltinFileType.AUDIO.extensions +
            BuiltinFileType.VIDEO.extensions +
            BuiltinFileType.ARCHIVE.extensions +
            BuiltinFileType.APK.extensions +
            BuiltinFileType.EXECUTABLE.extensions)
        .map { it.lowercase() }
        .toSet()

/** 按扩展名判断是否为二进制（图片 / 音频 / 视频 / 压缩包 / APK / 可执行文件）。 */
fun isBinaryExtension(fileExt: String): Boolean {
    return fileExt.lowercase() in binaryExtensions
}

class LoadingPopup(private val activity: Activity?, ignored: Any?) {
    fun show() = Unit
    fun hide() = Unit
}
