package com.zfsn.visiodroidstudio.backup

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPSClient
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class CloudBackupProviderType(val label: String) {
    WEBDAV("WebDAV"),
    CUSTOM_HTTPS("自定义 HTTPS / 预签名 URL"),
    FTP("FTP / FTPS")
}

enum class CloudBackupAuthType(val label: String) {
    NONE("无鉴权"),
    BASIC("用户名和密码"),
    BEARER("Bearer Token")
}

enum class CloudBackupNetworkConstraint(val label: String) {
    ANY("任意网络"),
    WIFI_ONLY("仅 Wi-Fi"),
    UNMETERED("仅非计费网络")
}

enum class CloudBackupFileNamePreset(val label: String) {
    STANDARD("VDS + 范围 + 时间"),
    DATE_FIRST("时间 + VDS + 范围"),
    COMPACT("VDS + 紧凑时间")
}

data class CloudBackupConfig(
    val enabled: Boolean = false,
    val provider: CloudBackupProviderType = CloudBackupProviderType.WEBDAV,
    val endpoint: String = "",
    val remotePath: String = "VisioDroidStudio",
    val authType: CloudBackupAuthType = CloudBackupAuthType.BASIC,
    val username: String = "",
    val secret: String = "",
    val customMethod: String = "PUT",
    val localArchiveRetention: Int = 5,
    val keepLocalAfterUpload: Boolean = true,
    val networkConstraint: CloudBackupNetworkConstraint = CloudBackupNetworkConstraint.UNMETERED,
    val fileNamePreset: CloudBackupFileNamePreset = CloudBackupFileNamePreset.STANDARD,
    /** FTP/FTPS 主机，只填 IP 或域名，不带协议与端口。 */
    val ftpHost: String = "",
    /** FTP/FTPS 端口，0 表示使用协议默认值（FTP 21 / FTPS 990）。 */
    val ftpPort: Int = 0,
    /** true 表示使用 FTPS。 */
    val ftpSecure: Boolean = false
) {
    /** FTP 协议前缀，供 UI 展示与拼接使用。 */
    val ftpScheme: String get() = if (ftpSecure) "ftps" else "ftp"

    /** 由拆散字段拼出完整 endpoint，兼容旧的单字段存储。 */
    fun resolvedEndpoint(): String {
        if (provider != CloudBackupProviderType.FTP) return endpoint.trim()
        val host = ftpHost.trim()
        if (host.isBlank()) return endpoint.trim()
        val scheme = if (ftpSecure) "ftps" else "ftp"
        val port = ftpPort.takeIf { it > 0 }
        return if (port != null) "$scheme://$host:$port" else "$scheme://$host"
    }
}

data class CloudBackupResult(
    val success: Boolean,
    val message: String,
    val localArchivePath: String? = null
)

data class CloudUploadRecord(
    val success: Boolean,
    val message: String,
    val timestamp: Long,
    val archiveName: String?
)

object CloudBackupManager {
    private const val PREFS_NAME = "VisioDroid_Cloud_Backup"
    val retentionOptions = listOf(3, 5, 10, 20)
    private val zipMediaType = "application/zip".toMediaType()
    private val httpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.MINUTES)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    @Suppress("DEPRECATION")
    private fun prefs(context: Context) = EncryptedSharedPreferences.create(
        context,
        PREFS_NAME,
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun load(context: Context): CloudBackupConfig {
        return runCatching {
            val prefs = prefs(context)
            CloudBackupConfig(
            enabled = prefs.getBoolean("enabled", false),
            provider = runCatching {
                CloudBackupProviderType.valueOf(prefs.getString("provider", null).orEmpty())
            }.getOrDefault(CloudBackupProviderType.WEBDAV),
            endpoint = prefs.getString("endpoint", "").orEmpty(),
            remotePath = prefs.getString("remote_path", "VisioDroidStudio").orEmpty(),
            authType = runCatching {
                CloudBackupAuthType.valueOf(prefs.getString("auth_type", null).orEmpty())
            }.getOrDefault(CloudBackupAuthType.BASIC),
            username = prefs.getString("username", "").orEmpty(),
            secret = prefs.getString("secret", "").orEmpty(),
            customMethod = prefs.getString("custom_method", "PUT").orEmpty(),
            localArchiveRetention = prefs.getInt("local_archive_retention", 5)
                .takeIf { it in retentionOptions } ?: 5,
            keepLocalAfterUpload = prefs.getBoolean("keep_local_after_upload", true),
            networkConstraint = enumValueOrDefault(
                prefs.getString("network_constraint", null),
                CloudBackupNetworkConstraint.UNMETERED
            ),
            fileNamePreset = enumValueOrDefault(
                prefs.getString("file_name_preset", null),
                CloudBackupFileNamePreset.STANDARD
            ),
            ftpHost = prefs.getString("ftp_host", "").orEmpty(),
            ftpPort = prefs.getInt("ftp_port", 0),
            ftpSecure = prefs.getBoolean("ftp_secure", false)
            )
        }.getOrDefault(CloudBackupConfig())
    }

    fun save(context: Context, config: CloudBackupConfig): Boolean = runCatching {
        prefs(context).edit()
            .putBoolean("enabled", config.enabled)
            .putString("provider", config.provider.name)
            .putString("endpoint", config.endpoint.trim())
            .putString("remote_path", config.remotePath.trim().trim('/'))
            .putString("auth_type", config.authType.name)
            .putString("username", config.username.trim())
            .putString("secret", config.secret)
            .putString("custom_method", config.customMethod.uppercase(Locale.US))
            .putInt("local_archive_retention", config.localArchiveRetention)
            .putBoolean("keep_local_after_upload", config.keepLocalAfterUpload)
            .putString("network_constraint", config.networkConstraint.name)
            .putString("file_name_preset", config.fileNamePreset.name)
            .putString("ftp_host", config.ftpHost.trim())
            .putInt("ftp_port", config.ftpPort)
            .putBoolean("ftp_secure", config.ftpSecure)
            .commit()
    }.getOrDefault(false)

    fun loadLastUploadResult(context: Context): CloudUploadRecord? = runCatching {
        val stored = prefs(context)
        val timestamp = stored.getLong("last_upload_timestamp", 0L)
        if (timestamp == 0L) return null
        CloudUploadRecord(
            success = stored.getBoolean("last_upload_success", false),
            message = stored.getString("last_upload_message", "").orEmpty(),
            timestamp = timestamp,
            archiveName = stored.getString("last_upload_archive", null)
        )
    }.getOrNull()

    suspend fun testConnection(config: CloudBackupConfig): CloudBackupResult = withContext(Dispatchers.IO) {
        validateConfig(config)?.let { return@withContext CloudBackupResult(false, it) }
        runCatching {
            if (config.provider == CloudBackupProviderType.FTP) {
                withFtpSession(config) { ftp ->
                    ensureFtpDirectories(ftp, config.remotePath)
                    CloudBackupResult(true, "FTP 连接测试成功（${ftp.replyCode}）")
                }
            } else if (config.provider == CloudBackupProviderType.CUSTOM_HTTPS) {
                // A connection test must exercise the configured endpoint, but
                // must never upload a project archive. HEAD is side-effect free;
                // some object-storage gateways reject it, so retry with OPTIONS.
                val endpoint = config.endpoint.trim()
                val head = requestBuilder(config, endpoint).method("HEAD", null).build()
                val headResult = httpClient.newCall(head).execute().use { response ->
                    response.code to response.isSuccessful
                }
                if (headResult.second) {
                    return@runCatching CloudBackupResult(true, "连接测试成功（HTTP ${headResult.first}）")
                }
                if (headResult.first == 405 || headResult.first == 501) {
                    val options = requestBuilder(config, endpoint).method("OPTIONS", null).build()
                    httpClient.newCall(options).execute().use { response ->
                        if (response.isSuccessful) {
                            CloudBackupResult(true, "连接测试成功（HTTP ${response.code}）")
                        } else {
                            CloudBackupResult(false, "连接测试失败（HTTP ${response.code}）")
                        }
                    }
                } else {
                    CloudBackupResult(false, "连接测试失败（HTTP ${headResult.first}）")
                }
            } else {
                val request = requestBuilder(config, webDavUrl(config, null))
                    .method("PROPFIND", okhttp3.RequestBody.create(null, ByteArray(0)))
                    .header("Depth", "0")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful || response.code == 207) {
                        CloudBackupResult(true, "连接测试成功（HTTP ${response.code}）")
                    } else {
                        CloudBackupResult(false, "连接测试失败（HTTP ${response.code}）")
                    }
                }
            }
        }.getOrElse { CloudBackupResult(false, "连接失败：${safeError(it)}") }
    }

    suspend fun backupAndUpload(
        context: Context,
        selectedProjects: Set<String>? = null
    ): CloudBackupResult = withContext(Dispatchers.IO) {
        val config = load(context)
        validateConfig(config)?.let {
            return@withContext saveLastUploadResult(context, CloudBackupResult(false, it))
        }
        networkConstraintError(context, config.networkConstraint)?.let {
            return@withContext saveLastUploadResult(context, CloudBackupResult(false, it))
        }
        val source = BackupManager.getSourceDirectory()
        val projects = source.listFiles()?.filter {
            it.isDirectory && (selectedProjects.isNullOrEmpty() || it.name in selectedProjects)
        }.orEmpty()
        if (projects.isEmpty()) {
            return@withContext saveLastUploadResult(context, CloudBackupResult(false, "没有找到需要备份的项目"))
        }

        val archiveDir = File(BackupManager.getBackupDirectory(context), "CloudUploads")
        if (!archiveDir.exists() && !archiveDir.mkdirs()) {
            return@withContext saveLastUploadResult(
                context,
                CloudBackupResult(false, "无法创建云端备份归档目录")
            )
        }
        val scopeName = if (selectedProjects.isNullOrEmpty()) "all_projects" else "selected_projects"
        val archive = File(archiveDir, buildArchiveName(config.fileNamePreset, scopeName, Date()))
        runCatching { BackupManager.createZipBackup(projects, archive) }
            .onFailure {
                return@withContext saveLastUploadResult(
                    context,
                    CloudBackupResult(false, "压缩失败：${safeError(it)}")
                )
            }

        // 所有选中的项目统一打进同一个 zip，上传时只有一个归档文件。
        val archiveSummary = "${projects.size} 个项目 · ${BackupManager.formatFileSize(archive.length())}"

        if (config.provider == CloudBackupProviderType.FTP) {
            val result = runCatching {
                withFtpSession(config) { ftp ->
                    ensureFtpDirectories(ftp, config.remotePath)
                    archive.inputStream().buffered().use { input ->
                        ftp.storeFile(archive.name, input)
                    }.also { uploaded ->
                        if (!uploaded) error("FTP 上传失败（${ftp.replyCode}）")
                    }
                }
                CloudBackupResult(true, "FTP 云端备份上传成功：${archive.name}（$archiveSummary）", archive.absolutePath)
            }.getOrElse { CloudBackupResult(false, "FTP 上传失败：${safeError(it)}", archive.absolutePath) }
            return@withContext saveLastUploadResult(context, result, archive.name)
        }
        val uploadUrl = when (config.provider) {
            CloudBackupProviderType.WEBDAV -> webDavUrl(config, archive.name)
            CloudBackupProviderType.CUSTOM_HTTPS -> config.endpoint.trim()
            CloudBackupProviderType.FTP -> error("unreachable")
        }
        if (config.provider == CloudBackupProviderType.WEBDAV) {
            val directoryError = ensureWebDavDirectories(config)
            if (directoryError != null) {
                return@withContext saveLastUploadResult(
                    context,
                    CloudBackupResult(false, directoryError, archive.absolutePath),
                    archive.name
                )
            }
        }
        val request = requestBuilder(config, uploadUrl)
            .method(
                if (config.provider == CloudBackupProviderType.WEBDAV) "PUT" else config.customMethod,
                archive.asRequestBody(zipMediaType)
            )
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    if (config.keepLocalAfterUpload) {
                        pruneCloudArchives(archiveDir, config.localArchiveRetention)
                    } else {
                        archive.delete()
                    }
                    saveLastUploadResult(
                        context,
                        CloudBackupResult(
                            true,
                            "云端备份上传成功：${archive.name}（$archiveSummary）",
                            archive.takeIf { it.exists() }?.absolutePath
                        ),
                        archive.name
                    )
                } else {
                    saveLastUploadResult(
                        context,
                        CloudBackupResult(false, "上传失败（HTTP ${response.code}）", archive.absolutePath),
                        archive.name
                    )
                }
            }
        }.getOrElse {
            saveLastUploadResult(
                context,
                CloudBackupResult(false, "上传失败：${safeError(it)}", archive.absolutePath),
                archive.name
            )
        }
    }

    /**
     * 判断主机是否为本机或常见内网地址。
     * 仅这些地址允许使用 HTTP，公网地址仍必须 HTTPS。
     */
    internal fun isPrivateNetworkHost(host: String): Boolean {
        val normalized = host.trim().lowercase().removePrefix("[").removeSuffix("]")
        if (normalized == "localhost" || normalized == "::1" || normalized == "0.0.0.0") return true
        if (normalized.endsWith(".local") || normalized.endsWith(".lan")) return true
        val parts = normalized.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val first = octets[0]
        val second = octets[1]
        return first == 10 ||
            first == 127 ||
            (first == 192 && second == 168) ||
            (first == 172 && second in 16..31) ||
            (first == 169 && second == 254)
    }

    fun validateConfig(config: CloudBackupConfig): String? {
        val endpoint = config.endpoint.trim()
        if (config.provider == CloudBackupProviderType.FTP) {
            val ftpUrl = runCatching { java.net.URI(endpoint) }.getOrNull()
                ?: return "FTP 地址格式无效"
            if (ftpUrl.scheme !in setOf("ftp", "ftps") || ftpUrl.host.isNullOrBlank()) return "FTP 地址必须使用 ftp:// 或 ftps://"
            if (config.authType == CloudBackupAuthType.BEARER) return "FTP 不支持 Bearer Token，请选择用户名和密码"
            if (config.authType == CloudBackupAuthType.BASIC && config.username.isBlank()) return "请填写 FTP 用户名"
            if (config.authType == CloudBackupAuthType.NONE && config.username.isNotBlank()) return "匿名 FTP 不需要填写用户名"
            if (config.remotePath.split('/').any { it == "." || it == ".." }) return "远端目录不能包含 . 或 .. 路径段"
            if (config.localArchiveRetention !in retentionOptions) return "本地归档保留数量必须是 3、5、10 或 20"
            return null
        }
        val scheme = endpoint.substringBefore("://", "").lowercase()
        if (scheme != "https" && scheme != "http") return "服务器地址必须以 https:// 或 http:// 开头"
        val parsed = runCatching { endpoint.toHttpUrl() }.getOrNull() ?: return "服务器地址格式无效"
        if (parsed.host.isBlank()) return "服务器地址必须包含主机名"
        // 公网仍强制 HTTPS；本机/内网调试允许 HTTP，避免局域网 WebDAV 无法保存。
        if (parsed.scheme != "https" && !isPrivateNetworkHost(parsed.host)) {
            return "公网地址必须使用 HTTPS，HTTP 仅允许本机或内网地址"
        }
        if (config.provider == CloudBackupProviderType.CUSTOM_HTTPS && config.customMethod !in setOf("PUT", "POST")) {
            return "自定义上传仅支持 PUT 或 POST"
        }
        if (config.authType == CloudBackupAuthType.BASIC && config.username.isBlank()) return "请填写用户名"
        if (config.authType != CloudBackupAuthType.NONE && config.secret.isBlank()) return "请填写密码或 Token"
        if (config.provider == CloudBackupProviderType.WEBDAV &&
            config.remotePath.split('/').any { it == "." || it == ".." }
        ) return "远端目录不能包含 . 或 .. 路径段"
        if (config.localArchiveRetention !in retentionOptions) return "本地归档保留数量必须是 3、5、10 或 20"
        return null
    }

    fun buildArchiveName(preset: CloudBackupFileNamePreset, scopeName: String, date: Date): String {
        val safeScope = scopeName.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(date)
        return when (preset) {
            CloudBackupFileNamePreset.STANDARD -> "VDS_${safeScope}_$stamp.zip"
            CloudBackupFileNamePreset.DATE_FIRST -> "${stamp}_VDS_$safeScope.zip"
            CloudBackupFileNamePreset.COMPACT -> "VDS_$stamp.zip"
        }
    }

    fun previewArchiveName(
        preset: CloudBackupFileNamePreset,
        scopeName: String = "all_projects",
        date: Date = Date()
    ): String = buildArchiveName(preset, scopeName, date)

    private fun networkConstraintError(
        context: Context,
        constraint: CloudBackupNetworkConstraint
    ): String? {
        if (constraint == CloudBackupNetworkConstraint.ANY) return null
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return "无法读取当前网络状态"
        val network = connectivity.activeNetwork ?: return "当前没有可用网络"
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return "无法读取当前网络能力"
        return when (constraint) {
            CloudBackupNetworkConstraint.ANY -> null
            CloudBackupNetworkConstraint.WIFI_ONLY -> if (
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            ) null else "当前配置仅允许通过 Wi-Fi 上传"
            CloudBackupNetworkConstraint.UNMETERED -> if (
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            ) null else "当前网络可能计费，已暂停云端上传"
        }
    }

    private fun pruneCloudArchives(directory: File, keepCount: Int) {
        directory.listFiles()
            ?.filter { it.isFile && it.extension.equals("zip", true) }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(keepCount)
            ?.forEach { it.delete() }
    }

    private fun saveLastUploadResult(
        context: Context,
        result: CloudBackupResult,
        archiveName: String? = result.localArchivePath?.let(::File)?.name
    ): CloudBackupResult {
        runCatching {
            prefs(context).edit()
                .putBoolean("last_upload_success", result.success)
                .putString("last_upload_message", result.message)
                .putLong("last_upload_timestamp", System.currentTimeMillis())
                .putString("last_upload_archive", archiveName)
                .commit()
        }
        return result
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(value: String?, default: T): T =
        runCatching { enumValueOf<T>(value.orEmpty()) }.getOrDefault(default)

    private fun requestBuilder(config: CloudBackupConfig, url: String): Request.Builder {
        val builder = Request.Builder().url(url)
        when (config.authType) {
            CloudBackupAuthType.NONE -> Unit
            CloudBackupAuthType.BASIC -> builder.header("Authorization", Credentials.basic(config.username, config.secret))
            CloudBackupAuthType.BEARER -> builder.header("Authorization", "Bearer ${config.secret}")
        }
        return builder
    }

    private fun webDavUrl(config: CloudBackupConfig, fileName: String?): String {
        val segments = buildList {
            addAll(config.remotePath.split('/').filter { it.isNotBlank() })
            if (fileName != null) add(fileName)
        }
        val builder = (config.endpoint.trim().trimEnd('/') + "/").toHttpUrl().newBuilder()
        segments.forEach(builder::addPathSegment)
        return builder.build().toString()
    }

    private fun ensureWebDavDirectories(config: CloudBackupConfig): String? {
        val segments = config.remotePath.split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) return null
        val builder = (config.endpoint.trim().trimEnd('/') + "/").toHttpUrl().newBuilder()
        for (segment in segments) {
            builder.addPathSegment(segment)
            val request = requestBuilder(config, builder.build().toString())
                .method("MKCOL", okhttp3.RequestBody.create(null, ByteArray(0)))
                .build()
            val error = runCatching {
                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful || response.code == 405) null
                    else "创建远端目录失败（HTTP ${response.code}）"
                }
            }.getOrElse { "创建远端目录失败：${safeError(it)}" }
            if (error != null) return error
        }
        return null
    }

    private fun ftpSession(config: CloudBackupConfig): FTPClient {
        // 优先使用拆分字段（协议 / 地址 / 端口），旧配置回退到完整 endpoint。
        var host: String
        var port: Int
        var secure: Boolean
        if (config.ftpHost.isNotBlank()) {
            host = config.ftpHost.trim()
            secure = config.ftpSecure
            port = config.ftpPort.takeIf { it > 0 } ?: if (secure) 990 else 21
        } else {
            val raw = config.endpoint.trim()
            // 用户可能漏写协议前缀，这里补一个再解析。
            val normalized = if (raw.contains("://")) raw else "ftp://$raw"
            val uri = runCatching { java.net.URI(normalized) }.getOrElse {
                error("FTP 地址格式不正确：$raw")
            }
            if (uri.host.isNullOrBlank()) error("FTP 地址缺少主机名：$raw")
            host = uri.host
            secure = uri.scheme.equals("ftps", ignoreCase = true)
            port = if (uri.port > 0) uri.port else if (secure) 990 else 21
        }
        val ftp: FTPClient = if (secure) FTPSClient(true) else FTPClient()
        ftp.connect(host, port)
        if (!ftp.login(if (config.authType == CloudBackupAuthType.NONE) "anonymous" else config.username, if (config.authType == CloudBackupAuthType.NONE) "anonymous@visiodroid.local" else config.secret)) {
            ftp.disconnect()
            error("FTP 用户名或密码错误")
        }
        if (secure && ftp is FTPSClient) {
            ftp.execPBSZ(0)
            ftp.execPROT("P")
        }
        ftp.enterLocalPassiveMode()
        ftp.setFileType(FTP.BINARY_FILE_TYPE)
        return ftp
    }

    private inline fun <T> withFtpSession(config: CloudBackupConfig, block: (FTPClient) -> T): T {
        val ftp = ftpSession(config)
        return try {
            block(ftp)
        } finally {
            runCatching { if (ftp.isConnected) ftp.logout() }
            runCatching { if (ftp.isConnected) ftp.disconnect() }
        }
    }

    private fun ensureFtpDirectories(ftp: FTPClient, remotePath: String) {
        remotePath.split('/').filter { it.isNotBlank() }.forEach { segment ->
            if (!ftp.changeWorkingDirectory(segment) && !ftp.makeDirectory(segment) && !ftp.changeWorkingDirectory(segment)) {
                error("无法创建 FTP 目录：$segment")
            }
        }
    }

    private fun safeError(error: Throwable): String = when (error) {
        is java.net.SocketTimeoutException -> "连接超时"
        is java.net.UnknownHostException -> "无法解析服务器地址"
        is javax.net.ssl.SSLException -> "TLS 证书验证失败"
        else -> error.message?.take(160) ?: "未知错误"
    }
}
