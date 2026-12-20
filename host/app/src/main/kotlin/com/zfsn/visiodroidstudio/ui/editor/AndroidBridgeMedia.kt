package com.zfsn.visiodroidstudio.ui.editor

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * AndroidBridgeMedia — 媒体 / 相机 / 相册 / 音频 原生能力扩展
 *
 * 挂载到 VDS 对象的附加接口，需在宿主中手动注册：
 *   webView.addJavascriptInterface(AndroidBridgeMedia(ctx, webView, projectDir), "VDSMedia")
 *
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * ★ 相机 / 图片选择器使用说明（宿主需配置）★
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 *
 * 步骤 1：在 AndroidManifest.xml 中声明 FileProvider：
 *
 *   <uses-permission android:name="android.permission.CAMERA" />
 *
 *   <provider
 *     android:name="androidx.core.content.FileProvider"
 *     android:authorities="${applicationId}.fileprovider"
 *     android:exported="false"
 *     android:grantUriPermissions="true">
 *     <meta-data
 *       android:name="android.support.FILE_PROVIDER_PATHS"
 *       android:resource="@xml/file_paths" />
 *   </provider>
 *
 *   res/xml/file_paths.xml 内容：
 *   <paths>
 *     <files-path name="camera_tmp" path=".camera_tmp/" />
 *   </paths>
 *
 * 步骤 2：在宿主 Activity/Composable 中配置启动器：
 *
 *   // 拍照启动器
 *   val takePictureLauncher = rememberLauncherForActivityResult(
 *       ActivityResultContracts.TakePicture()
 *   ) { success ->
 *       bridgeMedia.deliverCameraResult(success)
 *   }
 *
 *   // 图片选择器启动器
 *   val pickImageLauncher = rememberLauncherForActivityResult(
 *       ActivityResultContracts.GetContent()
 *   ) { uri ->
 *       // 将 URI 转换为 Base64 并回传
 *       bridgeMedia.deliverImagePickResult(uri, context, maxWidth, maxHeight, quality)
 *   }
 *
 *   // 把启动器注入 Bridge（在 factory 块或 LaunchedEffect 中）
 *   bridgeMedia.onRequestCamera = { outputUri ->
 *       takePictureLauncher.launch(outputUri)
 *   }
 *   bridgeMedia.onRequestImagePicker = { mw, mh, q ->
 *       // 保存 mw/mh/q 到状态，供 deliverImagePickResult 使用
 *       pickImageLauncher.launch("image/ *")   // image MIME type
 *   }
 *
 * ⚠ 所有方法均通过 isCallerTrusted() 校验来源，仅允许 127.0.0.1 调用。
 */
class AndroidBridgeMedia(
    private val context: Context,
    private val webView: WebView,
    private val projectDir: File
) {

    @Volatile private var _currentPageUrl: String = ""
    internal fun onPageUrl(url: String) { _currentPageUrl = url }

    private fun isCallerTrusted(): Boolean {
        return isTrustedPreviewTopLevelUrl(_currentPageUrl)
    }

    private fun runOnMain(block: () -> Unit) = webView.post(block)

    private fun evalJs(script: String) {
        runOnMain {
            if (!isTrustedPreviewTopLevelUrl(_currentPageUrl)) return@runOnMain
            webView.evaluateJavascript(script, null)
        }
    }

    private fun buildCallback(callbackName: String?, vararg args: String): String {
        if (callbackName.isNullOrBlank()) return ""
        val joined = args.joinToString(",")
        return "(function(){try{if(typeof window[${JSONObject.quote(callbackName)}]==='function')" +
                "{window[${JSONObject.quote(callbackName)}]($joined);}}catch(e){console.error(e);}})();"
    }

    private fun buildErrorJson(msg: String) =
        JSONObject().apply { put("success", false); put("error", msg) }.toString()

    // ══════════════════════════════════════════════════════════════════════════
    // 相机 / 图库 — 宿主回调钩子（必须在宿主中赋值，否则调用时返回错误）
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 宿主需将此属性设置为实际调用 ActivityResultLauncher<Uri> 的函数。
     * 参数 outputUri：FileProvider URI，传入 ActivityResultContracts.TakePicture().launch(outputUri)
     *
     * 示例（Compose）：
     *   bridgeMedia.onRequestCamera = { uri -> takePictureLauncher.launch(uri) }
     */
    var onRequestCamera: ((outputUri: Uri) -> Unit)? = null

    /**
     * 宿主需将此属性设置为申请相机权限的函数。
     * 当 takePhoto() 检测到缺少 CAMERA 权限时，会调用此回调。
     * 宿主申请权限成功后，应再次调用 JS 侧的 takePhoto()，或直接调用 bridgeMedia.takePhoto(...)。
     *
     * 示例（Compose）：
     *   bridgeMedia.onRequestCameraPermission = {
     *       cameraPermLauncher.launch(Manifest.permission.CAMERA)
     *   }
     */
    var onRequestCameraPermission: (() -> Unit)? = null

    /**
     * 宿主需将此属性设置为实际调用图片选择器 Launcher 的函数。
     * 参数 maxWidth / maxHeight / quality 供宿主在 deliver 时使用。
     *
     * 示例（Compose）：
     *   bridgeMedia.onRequestImagePicker = { mw, mh, q ->
     *       pickQuality = q; pickImageLauncher.launch("image/ *")   // image MIME type
     *   }
     */
    var onRequestImagePicker: ((maxWidth: Int, maxHeight: Int, quality: Int) -> Unit)? = null

    // 内部：记录当前待处理的拍照/选图请求
    @Volatile private var pendingCameraCallback: String = ""
    @Volatile private var pendingCameraFilePath: String = ""
    @Volatile private var pendingPickCallback: String = ""
    @Volatile private var pendingPickQuality: Int = 80

    internal fun cancelPendingCallbacks() {
        pendingCameraCallback = ""
        pendingCameraFilePath = ""
        pendingPickCallback = ""
        pendingPickQuality = 80
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 20. 相机 / 相册
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 打开系统相机拍照。
     *
     * 宿主必须先设置 onRequestCamera（见类头部说明），否则返回错误。
     * 宿主在 ActivityResultLauncher 回调中调用 deliverCameraResult(success) 回传结果。
     *
     * @param callbackFn JS 函数名，参数为 {success, filePath, error}
     *
     * JS 示例：
     *   VDSMedia.takePhoto("onPhotoResult");
     *   function onPhotoResult(jsonStr) {
     *     var r = JSON.parse(jsonStr);
     *     if (r.success) document.getElementById("img").src = "file://" + r.filePath;
     *     else console.error(r.error);
     *   }
     */
    @JavascriptInterface
    fun takePhoto(callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val hasCamera = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
            if (!hasCamera) return buildErrorJson("设备不支持相机")

            // ── 权限检查：先确认 CAMERA 权限已授予，否则请求权限后返回 ──────────
            val cameraGranted = ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            if (!cameraGranted) {
                // 通知宿主去申请权限（主线程），本次调用返回 needPermission 错误
                val permLauncher = onRequestCameraPermission
                if (permLauncher != null) {
                    runOnMain { permLauncher() }
                }
                return JSONObject().apply {
                    put("success", false)
                    put("needPermission", true)
                    put("error", "需要相机权限，已发起权限申请，授权后请重试")
                }.toString()
            }

            val launcher = onRequestCamera
                ?: return buildErrorJson(
                    "相机启动器未配置。请在宿主中设置 bridgeMedia.onRequestCamera，" +
                    "详见 AndroidBridgeMedia 类头部注释。"
                )

            // 创建临时输出文件
            val photoDir = File(context.filesDir, ".camera_tmp").also { it.mkdirs() }
            val photoFile = File(photoDir, "photo_${System.currentTimeMillis()}.jpg")

            // 通过 FileProvider 获取安全 URI（需在 AndroidManifest.xml 配置 FileProvider）
            val outputUri = try {
                androidx.core.content.FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    photoFile
                )
            } catch (e: Exception) {
                return buildErrorJson(
                    "FileProvider 未配置或 authorities 不匹配: ${e.message}。" +
                    "请检查 AndroidManifest.xml 中的 <provider> 声明。"
                )
            }

            // 记录待处理状态
            pendingCameraCallback = callbackFn
            pendingCameraFilePath = photoFile.absolutePath

            // 通知宿主启动相机（主线程）
            runOnMain { launcher(outputUri) }

            JSONObject().apply {
                put("success", true)
                put("pending", true)
                put("info", "相机已启动，等待拍照结果")
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "启动相机失败")
        }
    }

    /**
     * 宿主在拍照 ActivityResultLauncher 回调中调用此方法，将结果回传给 JS。
     *
     * @param success 是否成功拍照（ActivityResultContracts.TakePicture 返回的 Boolean）
     *
     * 宿主调用示例：
     *   val takePictureLauncher = rememberLauncherForActivityResult(
     *       ActivityResultContracts.TakePicture()
     *   ) { success -> bridgeMedia.deliverCameraResult(success) }
     */
    fun deliverCameraResult(success: Boolean) {
        val cb = pendingCameraCallback
        val path = pendingCameraFilePath
        pendingCameraCallback = ""
        pendingCameraFilePath = ""

        if (cb.isBlank()) return

        val json = if (success && File(path).exists()) {
            JSONObject().apply {
                put("success", true)
                put("filePath", path)
            }.toString()
        } else {
            buildErrorJson(if (success) "图片文件不存在: $path" else "用户取消拍照")
        }
        evalJs(buildCallback(cb, JSONObject.quote(json)))
    }

    /**
     * 权限授予后由宿主调用：若存在待处理的拍照请求（pendingCameraCallback 非空），
     * 则自动重试启动相机，无需 JS 侧再次调用 takePhoto()。
     * 若无待处理请求，则静默忽略。
     */
    fun retryTakePhotoIfPending() {
        val cb = pendingCameraCallback
        if (cb.isBlank()) return   // 没有待处理请求，忽略

        val launcher = onRequestCamera ?: return

        val cameraGranted = ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.CAMERA
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!cameraGranted) return  // 权限仍未授予，等待下次回调

        try {
            val photoDir = File(context.filesDir, ".camera_tmp").also { it.mkdirs() }
            val photoFile = File(photoDir, "photo_${System.currentTimeMillis()}.jpg")
            val outputUri = androidx.core.content.FileProvider.getUriForFile(
                context, "${context.packageName}.fileprovider", photoFile
            )
            // 更新待处理的文件路径（callback 保持不变）
            pendingCameraFilePath = photoFile.absolutePath
            runOnMain { launcher(outputUri) }
        } catch (_: Exception) {
            // FileProvider 异常：回传错误给 JS
            val errJson = buildErrorJson("权限已授予但启动相机失败，请重试")
            evalJs(buildCallback(cb, JSONObject.quote(errJson)))
            pendingCameraCallback = ""
            pendingCameraFilePath = ""
        }
    }

    /**
     * 打开系统图库选择图片，通过回调返回 Base64 数据。
     *
     * 宿主必须先设置 onRequestImagePicker（见类头部说明），否则返回错误。
     * 宿主在 ActivityResultLauncher 回调中调用 deliverImagePickResult(uri, context, mw, mh, q)。
     *
     * @param maxWidth   最大宽度（像素），0 = 不限制
     * @param maxHeight  最大高度（像素），0 = 不限制
     * @param quality    JPEG 质量 0-100，默认 80
     * @param callbackFn JS 回调函数名，参数为 {success, base64, mimeType, error}
     *
     * JS 示例：
     *   VDSMedia.pickImage(800, 600, 80, "onImagePicked");
     *   function onImagePicked(jsonStr) {
     *     var r = JSON.parse(jsonStr);
     *     if (r.success) document.getElementById("img").src = "data:" + r.mimeType + ";base64," + r.base64;
     *   }
     */
    @JavascriptInterface
    fun pickImage(maxWidth: Int = 0, maxHeight: Int = 0, quality: Int = 80, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")

        val launcher = onRequestImagePicker
            ?: return buildErrorJson(
                "图片选择器未配置。请在宿主中设置 bridgeMedia.onRequestImagePicker，" +
                "详见 AndroidBridgeMedia 类头部注释。"
            )

        pendingPickCallback = callbackFn
        pendingPickQuality = quality.coerceIn(1, 100)

        runOnMain { launcher(maxWidth, maxHeight, quality.coerceIn(1, 100)) }

        return JSONObject().apply {
            put("success", true)
            put("pending", true)
            put("info", "图片选择器已启动")
        }.toString()
    }

    /**
     * 宿主在图片选择 ActivityResultLauncher 回调中调用此方法，将结果回传给 JS。
     *
     * @param uri      选择的图片 URI（可能为 null，表示用户取消）
     * @param ctx      Context，用于读取 ContentResolver
     * @param maxWidth 最大宽度，0 = 不限
     * @param maxHeight 最大高度，0 = 不限
     * @param quality  JPEG 压缩质量
     *
     * 宿主调用示例：
     *   val pickImageLauncher = rememberLauncherForActivityResult(
     *       ActivityResultContracts.GetContent()
     *   ) { uri -> bridgeMedia.deliverImagePickResult(uri, context, 0, 0, pickQuality) }
     */
    fun deliverImagePickResult(uri: Uri?, ctx: Context, maxWidth: Int = 0, maxHeight: Int = 0, quality: Int = 80) {
        val cb = pendingPickCallback
        pendingPickCallback = ""

        if (cb.isBlank()) return

        if (uri == null) {
            evalJs(buildCallback(cb, JSONObject.quote(buildErrorJson("用户取消选择"))))
            return
        }

        Thread {
            val json = try {
                val inputStream = ctx.contentResolver.openInputStream(uri)
                    ?: throw Exception("无法打开图片流")
                var bitmap = BitmapFactory.decodeStream(inputStream)
                    ?: throw Exception("无法解码图片")

                // 缩放处理
                if (maxWidth > 0 || maxHeight > 0) {
                    val w = if (maxWidth > 0) maxWidth else bitmap.width
                    val h = if (maxHeight > 0) maxHeight else bitmap.height
                    if (bitmap.width > w || bitmap.height > h) {
                        val scaleW = w.toFloat() / bitmap.width
                        val scaleH = h.toFloat() / bitmap.height
                        val scale = minOf(scaleW, scaleH)
                        val newW = (bitmap.width * scale).toInt()
                        val newH = (bitmap.height * scale).toInt()
                        val scaled = Bitmap.createScaledBitmap(bitmap, newW, newH, true)
                        bitmap.recycle()
                        bitmap = scaled
                    }
                }

                val baos = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(1, 100), baos)
                bitmap.recycle()
                val base64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

                val mimeType = ctx.contentResolver.getType(uri) ?: "image/jpeg"
                JSONObject().apply {
                    put("success", true)
                    put("base64", base64)
                    put("mimeType", mimeType)
                    put("size", baos.size())
                }.toString()
            } catch (e: Exception) {
                buildErrorJson(e.message ?: "图片处理失败")
            }
            evalJs(buildCallback(cb, JSONObject.quote(json)))
        }.start()
    }

    /**
     * 将文件路径指向的图片转换为 Base64 字符串。
     *
     * @param filePath 图片文件绝对路径
     * @param quality  JPEG 压缩质量 0-100
     * @return JSON: {success, base64, width, height, size, mimeType}
     *
     * JS: var r = JSON.parse(VDSMedia.imageFileToBase64("/sdcard/photo.jpg", 75));
     *     document.getElementById("img").src = "data:" + r.mimeType + ";base64," + r.base64;
     */
    @JavascriptInterface
    fun imageFileToBase64(filePath: String, quality: Int = 80): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val file = File(filePath)
            if (!file.exists()) return buildErrorJson("文件不存在: $filePath")
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(filePath, opts)
            val width = opts.outWidth
            val height = opts.outHeight
            val bitmap = BitmapFactory.decodeFile(filePath)
                ?: return buildErrorJson("无法解码图片")
            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(1, 100), baos)
            bitmap.recycle()
            val base64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            JSONObject().apply {
                put("success", true)
                put("base64", base64)
                put("width", width)
                put("height", height)
                put("size", baos.size())
                put("mimeType", "image/jpeg")
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "转换失败")
        }
    }

    /**
     * 将 Base64 图片数据保存到系统相册。
     *
     * @param base64      图片 Base64 字符串（不含 data:image/... 头）
     * @param fileName    保存的文件名（不含扩展名）
     * @param callbackFn  JS 回调，参数为 {success, uri, error}
     *
     * JS: VDSMedia.saveImageToGallery(base64Str, "screenshot", "onSaved");
     */
    @JavascriptInterface
    fun saveImageToGallery(base64: String, fileName: String = "vds_image", callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: return buildErrorJson("Base64 解码失败，无效图片数据")
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "$fileName.jpg")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES)
                }
                val resolver = context.contentResolver
                val imgUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                imgUri?.let {
                    resolver.openOutputStream(it)?.use { os ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, os)
                    }
                }
                imgUri
            } else {
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                dir.mkdirs()
                val file = File(dir, "$fileName.jpg")
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                Uri.fromFile(file)
            }
            bitmap.recycle()
            val json = JSONObject().apply {
                put("success", uri != null)
                put("uri", uri?.toString() ?: "")
                put("error", if (uri == null) "保存失败" else "")
            }.toString()
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
            json
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "保存失败")
        }
    }

    /**
     * 获取图片文件的基本元数据（尺寸、大小、格式）。
     *
     * @param filePath 图片文件绝对路径
     * @return JSON: {success, width, height, size, mimeType}
     *
     * JS: var meta = JSON.parse(VDSMedia.getImageInfo("/sdcard/photo.jpg"));
     */
    @JavascriptInterface
    fun getImageInfo(filePath: String): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val file = File(filePath)
            if (!file.exists()) return buildErrorJson("文件不存在")
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(filePath, opts)
            JSONObject().apply {
                put("success", true)
                put("width", opts.outWidth)
                put("height", opts.outHeight)
                put("size", file.length())
                put("mimeType", opts.outMimeType ?: "unknown")
                put("fileName", file.name)
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "读取图片信息失败")
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 21. 音量 / 音频
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 获取系统各类音量信息（媒体、铃声、通知、闹钟）。
     *
     * @return JSON: {mediaVolume, mediaMax, ringerVolume, ringerMax,
     *               notificationVolume, notificationMax, alarmVolume, alarmMax,
     *               ringerMode}
     *
     * JS: var vol = JSON.parse(VDSMedia.getVolumeInfo());
     */
    @JavascriptInterface
    fun getVolumeInfo(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val ringerMode = when (am.ringerMode) {
                AudioManager.RINGER_MODE_SILENT  -> "silent"
                AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
                else                             -> "normal"
            }
            JSONObject().apply {
                put("success", true)
                put("mediaVolume",        am.getStreamVolume(AudioManager.STREAM_MUSIC))
                put("mediaMax",           am.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
                put("ringerVolume",       am.getStreamVolume(AudioManager.STREAM_RING))
                put("ringerMax",          am.getStreamMaxVolume(AudioManager.STREAM_RING))
                put("notificationVolume", am.getStreamVolume(AudioManager.STREAM_NOTIFICATION))
                put("notificationMax",    am.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION))
                put("alarmVolume",        am.getStreamVolume(AudioManager.STREAM_ALARM))
                put("alarmMax",           am.getStreamMaxVolume(AudioManager.STREAM_ALARM))
                put("ringerMode",         ringerMode)
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "获取音量失败")
        }
    }

    /**
     * 设置媒体音量（需要 MODIFY_AUDIO_SETTINGS 权限）。
     *
     * @param volume 目标音量值（0 ~ getVolumeInfo().mediaMax）
     * @return JSON: {success, currentVolume, error}
     *
     * JS: var r = JSON.parse(VDSMedia.setMediaVolume(8));
     */
    @JavascriptInterface
    fun setMediaVolume(volume: Int): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val v = volume.coerceIn(0, max)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
            JSONObject().apply {
                put("success", true)
                put("currentVolume", am.getStreamVolume(AudioManager.STREAM_MUSIC))
                put("max", max)
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "设置音量失败")
        }
    }

    /**
     * 播放系统通知音。
     *
     * @param type "notification"（默认）/ "ringtone" / "alarm"
     * @return JSON: {success, error}
     *
     * JS: VDSMedia.playSystemSound("notification");
     */
    @JavascriptInterface
    fun playSystemSound(type: String = "notification"): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val ringtoneType = when (type.lowercase()) {
                "ringtone" -> RingtoneManager.TYPE_RINGTONE
                "alarm"    -> RingtoneManager.TYPE_ALARM
                else       -> RingtoneManager.TYPE_NOTIFICATION
            }
            val uri = RingtoneManager.getDefaultUri(ringtoneType)
            val ringtone = RingtoneManager.getRingtone(context, uri)
            ringtone?.play()
            JSONObject().apply { put("success", true); put("type", type) }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "播放失败")
        }
    }

    /**
     * 播放本地音频文件（支持 MP3/OGG/WAV 等 Android 原生格式）。
     * 注意：播放是异步的，此方法立即返回。
     *
     * @param filePath   音频文件绝对路径
     * @param callbackFn 播放完成后的 JS 回调函数名
     * @return JSON: {success, duration, error}
     *
     * JS: VDSMedia.playAudioFile("/sdcard/music/song.mp3", "onPlayComplete");
     */
    @JavascriptInterface
    fun playAudioFile(filePath: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val file = File(filePath)
            if (!file.exists()) return buildErrorJson("文件不存在: $filePath")
            val player = MediaPlayer().apply {
                setDataSource(filePath)
                prepare()
                if (callbackFn.isNotBlank()) {
                    setOnCompletionListener {
                        val json = JSONObject().apply {
                            put("success", true); put("completed", true)
                        }.toString()
                        evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
                        release()
                    }
                }
                start()
            }
            JSONObject().apply {
                put("success", true)
                put("duration", player.duration)
                put("filePath", filePath)
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "播放失败")
        }
    }

    /**
     * 扫描并获取设备外部存储中的图片列表。
     *
     * @param limit    最大返回数量，默认 20
     * @param offset   偏移量，用于分页，默认 0
     * @return JSON: {success, total, items: [{id, name, path, size, dateAdded}]}
     *
     * JS: var r = JSON.parse(VDSMedia.getGalleryImages(10, 0));
     *     r.items.forEach(img => console.log(img.name, img.path));
     */
    @JavascriptInterface
    fun getGalleryImages(limit: Int = 20, offset: Int = 0): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val items = JSONArray()
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATA,
                MediaStore.Images.Media.SIZE,
                MediaStore.Images.Media.DATE_ADDED
            )
            val cursor = context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection, null, null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )
            val total = cursor?.count ?: 0
            cursor?.use {
                var skipped = 0
                var collected = 0
                while (it.moveToNext()) {
                    if (skipped < offset) { skipped++; continue }
                    if (collected >= limit) break
                    items.put(JSONObject().apply {
                        put("id",        it.getLong(0))
                        put("name",      it.getString(1) ?: "")
                        put("path",      it.getString(2) ?: "")
                        put("size",      it.getLong(3))
                        put("dateAdded", it.getLong(4))
                    })
                    collected++
                }
            }
            JSONObject().apply {
                put("success", true)
                put("total", total)
                put("limit", limit)
                put("offset", offset)
                put("items", items)
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "获取图片列表失败")
        }
    }

    /**
     * 列出所有可用媒体接口。
     *
     * JS: var apis = JSON.parse(VDSMedia.listMediaApis());
     */
    @JavascriptInterface
    fun listMediaApis(): String {
        if (!isCallerTrusted()) return "[]"
        return JSONArray(listOf(
            "takePhoto", "pickImage", "imageFileToBase64", "saveImageToGallery", "getImageInfo",
            "getVolumeInfo", "setMediaVolume", "playSystemSound", "playAudioFile",
            "getGalleryImages", "listMediaApis"
        )).toString()
    }
}
