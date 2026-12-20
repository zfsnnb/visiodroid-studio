package com.zfsn.visiodroidstudio.update

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import com.zfsn.visiodroidstudio.ApkInstallHelper
import com.zfsn.visiodroidstudio.ui.screens.RemoteUpdateInfo
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val downloaded: Long, val total: Long?) : UpdateDownloadState
    data object Verifying : UpdateDownloadState
    data class Ready(val file: File) : UpdateDownloadState
    data class Failed(val message: String) : UpdateDownloadState
}

object UpdateDownloadCoordinator {
    /** 网络中断时的最大尝试次数（含首次），之后按已下载字节断点续传。 */
    private const val MAX_ATTEMPTS = 4

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        // 重试由本地循环接管，避免 OkHttp 自己从头重下导致进度回退。
        .retryOnConnectionFailure(false)
        .build()
    private val _state = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val state: StateFlow<UpdateDownloadState> = _state.asStateFlow()

    /**
     * 下载进行中的同步闸门。
     * ★ 以前只检查 state，而 state 要等 HTTP 响应头到达后才变成 Downloading，
     *   连接期间按钮仍可点，连点两次会启动两个协程写同一个 .part 文件，
     *   两个协程各自维护 downloaded 计数并交替推送进度，界面就会出现
     *   「下到 50% 突然退回 12%」的跳变。这里用原子标记先占位。
     */
    private val busy = AtomicBoolean(false)

    fun start(context: Context, info: RemoteUpdateInfo) {
        if (!busy.compareAndSet(false, true)) return
        val app = context.applicationContext
        val directory = File(app.cacheDir, "updates")
        val part = File(directory, "vds-${info.versionCode}.apk.part")
        val target = File(directory, "vds-${info.versionCode}.apk")
        scope.launch {
            try {
                val url = info.downloadUrl.trim()
                require(url.startsWith("https://")) { "更新地址必须使用 HTTPS" }
                require(directory.isDirectory || directory.mkdirs()) { "无法创建更新缓存目录" }
                // 只清理其它版本残留，保留当前版本的半成品用于断点续传。
                pruneStaleFiles(directory, keep = setOf(part.name, target.name))

                try {
                    download(url, part) { downloaded, total ->
                        _state.value = UpdateDownloadState.Downloading(downloaded, total)
                    }
                } catch (error: Throwable) {
                    // 网络类失败保留 .part，用户再次点击可从断点继续。
                    runCatching { target.delete() }
                    _state.value = UpdateDownloadState.Failed(error.message ?: "更新下载失败")
                    return@launch
                }

                _state.value = UpdateDownloadState.Verifying
                if (info.md5.isNotBlank()) require(part.digest("MD5").equals(info.md5.trim(), true)) { "安装包摘要校验失败" }
                val packageFlags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
                val packageInfo = if (Build.VERSION.SDK_INT >= 33) app.packageManager.getPackageArchiveInfo(part.absolutePath, PackageManager.PackageInfoFlags.of(packageFlags.toLong())) else @Suppress("DEPRECATION") app.packageManager.getPackageArchiveInfo(part.absolutePath, packageFlags)
                require(packageInfo?.packageName == app.packageName) { "安装包包名不匹配" }
                val archiveCode = if (Build.VERSION.SDK_INT >= 28) packageInfo.longVersionCode else @Suppress("DEPRECATION") packageInfo.versionCode.toLong()
                val installedInfo = if (Build.VERSION.SDK_INT >= 33) app.packageManager.getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(packageFlags.toLong())) else @Suppress("DEPRECATION") app.packageManager.getPackageInfo(app.packageName, packageFlags)
                val installedCode = if (Build.VERSION.SDK_INT >= 28) installedInfo.longVersionCode else @Suppress("DEPRECATION") installedInfo.versionCode.toLong()
                require(archiveCode > installedCode) { "安装包版本没有提升" }
                val archiveSigningDigest = packageInfo.signaturesForVerification().map { it.sha256() }.toSet()
                val installedSigningDigest = installedInfo.signaturesForVerification().map { it.sha256() }.toSet()
                require(archiveSigningDigest.isNotEmpty() && archiveSigningDigest == installedSigningDigest) { "安装包签名不匹配" }
                val published = part.renameTo(target) || part.copyTo(target, overwrite = true).length() == part.length()
                require(published) { "无法保存安装包" }
                if (part.exists() && target.exists()) part.delete()
                _state.value = UpdateDownloadState.Ready(target)
            } catch (error: Throwable) {
                // 摘要/签名/包名/版本任一校验不通过，都不留下任何安装包。
                runCatching { part.delete() }
                runCatching { target.delete() }
                _state.value = UpdateDownloadState.Failed(error.message ?: "更新下载失败")
            } finally {
                busy.set(false)
            }
        }
    }

    /**
     * 下载安装包，支持 Range 断点续传与有限次重试。
     * 网络抖动（Wi-Fi/移动数据切换）时从中断处继续，进度只会前进，不会退回。
     */
    private suspend fun download(url: String, part: File, onProgress: (Long, Long?) -> Unit) {
        var downloaded = if (part.exists()) part.length() else 0L
        var expectedTotal: Long? = null
        var attempt = 0
        while (true) {
            attempt++
            try {
                val builder = Request.Builder().url(url).get()
                if (downloaded > 0) builder.header("Range", "bytes=$downloaded-")
                client.newCall(builder.build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("下载失败：HTTP ${response.code}")
                    val body = response.body ?: throw IOException("服务器未返回安装包")
                    if (response.code == 206) {
                        // 断点续传成功，总长度从 Content-Range 尾部的 "/总长" 取回。
                        expectedTotal = response.header("Content-Range")
                            ?.substringAfterLast('/')?.trim()?.toLongOrNull()?.takeIf { it > 0 }
                    } else {
                        // 服务器不支持续传，只能从头开始。
                        downloaded = 0L
                        runCatching { part.delete() }
                        expectedTotal = body.contentLength().takeIf { it > 0 }
                    }
                    onProgress(downloaded, expectedTotal)
                    body.byteStream().use { input ->
                        FileOutputStream(part, downloaded > 0).buffered().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                onProgress(downloaded, expectedTotal)
                            }
                        }
                    }
                }
                // 完整性校验用非 IOException，避免被重试循环吞掉反复重试。
                check(expectedTotal == null || part.length() == expectedTotal) { "安装包下载不完整" }
                return
            } catch (error: IOException) {
                if (attempt >= MAX_ATTEMPTS) throw error
                delay(1_000L * attempt)
                // 以落盘字节为准重新计算断点。
                downloaded = if (part.exists()) part.length() else 0L
            }
        }
    }

    fun install(context: Context) { (state.value as? UpdateDownloadState.Ready)?.let { ApkInstallHelper.install(context, it.file) } }

    /**
     * 清理上一次会话留下的更新包。
     * 安装完成后新版本启动时会调用；下载失败/版本未提升时也会在失败分支清理。
     */
    fun cleanupCachedUpdates(context: Context) {
        val directory = File(context.applicationContext.cacheDir, "updates")
        if (directory.isDirectory) cleanupDirectory(directory)
    }

    fun reset() { _state.value = UpdateDownloadState.Idle }

    private fun pruneStaleFiles(directory: File, keep: Set<String>) {
        directory.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in keep) runCatching { file.delete() }
        }
    }

    private fun cleanupDirectory(directory: File) {
        directory.listFiles()?.forEach { file ->
            if (file.isFile) runCatching { file.delete() }
        }
    }
}

private fun android.content.pm.PackageInfo.signaturesForVerification(): Array<out Signature> =
    if (Build.VERSION.SDK_INT >= 28) {
        signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }.orEmpty()
    } else {
        @Suppress("DEPRECATION")
        signatures.orEmpty()
    }

private fun Signature.sha256(): String = MessageDigest.getInstance("SHA-256")
    .digest(toByteArray()).joinToString("") { "%02x".format(it) }

private fun File.digest(algorithm: String): String {
    val digest = MessageDigest.getInstance(algorithm)
    inputStream().buffered().use { input -> val buffer = ByteArray(64 * 1024); while (true) { val read = input.read(buffer); if (read < 0) break; digest.update(buffer, 0, read) } }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
