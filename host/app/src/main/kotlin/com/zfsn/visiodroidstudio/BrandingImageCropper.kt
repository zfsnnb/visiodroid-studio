package com.zfsn.visiodroidstudio

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.yalantis.ucrop.UCrop
import java.io.File
import java.util.UUID
import kotlinx.coroutines.launch

private const val BRANDING_CROP_OUTPUT_SIZE = 512

/** Optional guidance surface for hosts that want to explain the shared uCrop flow. */
@Composable
internal fun BrandingImageCropperDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onChooseImage: () -> Unit,
) {
    if (!visible) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择应用图标") },
        text = { Text("支持正方形预览，PNG/JPEG/WebP，最大 5MiB，原图建议 48-2048px。选择后会进入 uCrop 裁剪页面。") },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onChooseImage() }) { Text("选择图片") }
        },
    )
}

/** Maintained crop UI; output still goes through the existing validation pipeline. */
@Composable
internal fun rememberBrandingImagePicker(
    onCropped: (BrandingImageSnapshot) -> Unit,
    onError: (String) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cropOutputFile by remember { mutableStateOf<File?>(null) }
    val cropLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val outputFile = cropOutputFile
        cropOutputFile = null
        if (result.resultCode != Activity.RESULT_OK) {
            if (result.resultCode == UCrop.RESULT_ERROR) {
                val error = result.data?.let(UCrop::getError)
                onError("图片裁剪失败：${error?.message ?: "未知错误"}")
            }
            outputFile?.delete()
            return@rememberLauncherForActivityResult
        }
        val outputUri = result.data?.let(UCrop::getOutput) ?: run {
            outputFile?.delete()
            onError("图片裁剪未返回结果")
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val validated = readAndValidateBrandingImage(context, outputUri)
            validated.error?.let(onError) ?: validated.image?.let { image ->
                if (image.width != BRANDING_CROP_OUTPUT_SIZE || image.height != BRANDING_CROP_OUTPUT_SIZE) {
                    onError("裁剪结果尺寸异常")
                } else {
                    onCropped(image)
                }
            }
            outputFile?.delete()
        }
    }
    val pickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val validation = readAndValidateBrandingImage(context, uri)
            validation.error?.let(onError) ?: run {
                val outputFile = File(
                    context.cacheDir,
                    "branding-crop-${UUID.randomUUID()}.png"
                )
                val outputUri = runCatching {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        outputFile
                    )
                }.getOrElse {
                    onError("无法创建裁剪输出文件：${it.message ?: "未知错误"}")
                    return@run
                }
                cropOutputFile = outputFile
                val options = UCrop.Options().apply {
                    setCompressionFormat(Bitmap.CompressFormat.PNG)
                    setCompressionQuality(100)
                    setToolbarTitle("裁剪应用图标")
                    setToolbarColor(0xFF101418.toInt())
                    setStatusBarColor(0xFF101418.toInt())
                    setToolbarWidgetColor(0xFFFFFFFF.toInt())
                    setActiveControlsWidgetColor(0xFF80CBC4.toInt())
                    setShowCropFrame(true)
                    setShowCropGrid(true)
                    setHideBottomControls(false)
                    setFreeStyleCropEnabled(false)
                }
                UCrop.of(uri, outputUri)
                    .withAspectRatio(1f, 1f)
                    .withMaxResultSize(BRANDING_CROP_OUTPUT_SIZE, BRANDING_CROP_OUTPUT_SIZE)
                    .withOptions(options)
                    .getIntent(context)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    .also(cropLauncher::launch)
            }
        }
    }
    return remember(pickerLauncher) {
        { pickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }
}
