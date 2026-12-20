package com.zfsn.visiodroidstudio.utils

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.zfsn.visiodroidstudio.ProjectInfo
import com.zfsn.visiodroidstudio.ProjectSigningCredentialStore
import com.zfsn.visiodroidstudio.ProjectConfigSigningSanitizer
import com.zfsn.visiodroidstudio.PackagingConfigCodec
import com.zfsn.visiodroidstudio.PackagingConfigState
import com.zfsn.visiodroidstudio.ProjectType
import com.zfsn.visiodroidstudio.ProtectionOption
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object ProjectFileCreator {

    fun createProject(context: Context, info: ProjectInfo, rootDir: String): String {
        val projectDir = File(rootDir, info.appName)
        if (!projectDir.exists()) projectDir.mkdirs()
        val projectId = UUID.randomUUID().toString()
        val signingReference = if (info.enableCustomSignature && info.keystoreFileUri != null) {
            ProjectSigningCredentialStore.store(
                context,
                projectId,
                info.keystoreFileUri,
                info.keystoreAlias,
                info.keystoreStorePwd,
                info.keystoreKeyPwd,
                info.signingReference
            )
        } else info.signingReference

        // ── 1. 规范化图标保存 ───────────────────────────────────
        var savedIconPath = ""
        info.iconUri?.let { uri ->
            val extension = getFileExtension(context, uri) ?: "png"
            val safeAppName = info.appName
                .replace(Regex("[^a-zA-Z0-9_]"), "_")
                .lowercase()
            val iconFileName = "project_icon_${safeAppName}.$extension"

            val iconFolder = File(projectDir, "assets/icon")
            iconFolder.mkdirs()

            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(File(iconFolder, iconFileName)).use { output ->
                        input.copyTo(output)
                    }
                }
                savedIconPath = "assets/icon/$iconFileName"
            } catch (_: Exception) { /* 图标保存失败不中断流程 */ }
        }
        val savedSplashPath = saveSplashImage(context, projectDir, info.splashImagePath)

        val now     = System.currentTimeMillis()
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(now))

        // ── 2. ★ FIX: 写入 project.json（ProjectManager 读取元数据依赖此文件） ──
        val projectJson = JSONObject().apply {
            put("id", projectId)
            put("appName",       info.appName)
            put("packageName",   info.packageName)
            put("versionName",   info.versionName)
            put("versionCode",   info.versionCode)
            put("projectType",   info.projectType.name)
            put("websiteUrl",    info.websiteUrl)
            put("webSourcePath", info.webSourcePath)
            put("entryFileName", info.entryFileName)
            put("protectionOptions", JSONArray().apply { info.protectionOptions.forEach { put(it.name) } })
            put("startupPerformanceMode", info.startupPerformanceMode.name)
            put("iconPath",      savedIconPath)
            put("splashImagePath", savedSplashPath)
            put("createTime",    now)
            put("createDate",    dateStr)
            put("lastModified",  now)
            put("generatedBy",   "VisioDroid Studio")
        }
        PackagingConfigCodec.writeInto(projectJson, PackagingConfigState(info.projectType, info.packagingMode, info.resourceMode, info.enablePackageProtection, info.protectionOptions))
        File(projectDir, "project.json").writeText(ProjectConfigSigningSanitizer.sanitize(projectJson).toString(2))

        // ── 3. ★ FIX: 写入 project_config.json（详细功能配置，含签名信息） ──
        val configJson = buildDetailedConfig(projectId, info.copy(signingReference = signingReference), savedIconPath, savedSplashPath, now)
        File(projectDir, "project_config.json").writeText(ProjectConfigSigningSanitizer.sanitize(configJson).toString(2))
        createInitialSourceFiles(projectDir, info)

        return projectDir.absolutePath
    }

    private fun saveSplashImage(context: Context, projectDir: File, source: String): String {
        if (source.isBlank()) return ""
        return try {
            val uri = Uri.parse(source)
            val extension = getFileExtension(context, uri) ?: "png"
            val targetDir = File(projectDir, "assets/branding").apply { mkdirs() }
            val fileName = "splash_image.$extension"
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(File(targetDir, fileName)).use { output -> input.copyTo(output) }
            } ?: return ""
            "assets/branding/$fileName"
        } catch (_: Exception) {
            source.takeIf { !it.startsWith("content:") && !it.startsWith("file:") }.orEmpty()
        }
    }

    private fun createInitialSourceFiles(projectDir: File, info: ProjectInfo) {
        val sourceDir = File(projectDir, safeSourceDir(info.webSourcePath, defaultSourceDirName(info.projectType)))
        sourceDir.mkdirs()
        if (info.projectType == ProjectType.NODEJS) {
            File(sourceDir, "package.json").takeUnless { it.exists() }?.writeText(nodePackageJson(info))
            File(sourceDir, "server.js").takeUnless { it.exists() }?.writeText(nodeServerJs(info))
            val publicDir = File(sourceDir, "public").apply { mkdirs() }
            File(publicDir, "index.html").takeUnless { it.exists() }?.writeText(nodeTemplate(info))
            return
        }
        val entryFile = safeEntryFile(info.entryFileName, if (info.projectType == ProjectType.PHP) "index.php" else "index.html")
        val target = File(sourceDir, entryFile)
        if (target.exists()) return
        target.parentFile?.mkdirs()
        target.writeText(
            when (info.projectType) {
                ProjectType.PHP -> phpTemplate(info)
                ProjectType.NODEJS -> nodeTemplate(info)
                else -> appTemplate(info)
            }
        )
    }

    // ── 构建详细配置 JSON ──────────────────────────────────────────
    private fun buildDetailedConfig(projectId: String, info: ProjectInfo, iconPath: String, splashImagePath: String, now: Long): JSONObject {
        val json = JSONObject()
        json.put("id", projectId)
        PackagingConfigCodec.writeInto(json, PackagingConfigState(info.projectType, info.packagingMode, info.resourceMode, info.enablePackageProtection, info.protectionOptions))
        json.put("projectType",  info.projectType.name)
        json.put("appName",      info.appName)
        json.put("packageName",  info.packageName)
        json.put("versionName",  info.versionName)
        json.put("versionCode",  info.versionCode)
        json.put("websiteUrl",    info.websiteUrl)
        json.put("webSourcePath", info.webSourcePath)
        json.put("entryFileName", info.entryFileName)
        json.put("minSdk", info.minSdk.coerceIn(26, 36))
        json.put("targetSdk", info.targetSdk.coerceIn(maxOf(33, info.minSdk.coerceIn(26, 36)), 36))
        json.put("compileSdk", 36)
        json.put("startupPerformanceMode", info.startupPerformanceMode.name)
        json.put("selectedPermissions", JSONArray().apply {
            info.selectedPermissions.distinct().sorted().forEach { put(it) }
        })
        json.put("splashImagePath", splashImagePath)
        json.put("iconPath",      iconPath)
        json.put("createTime",    now)
        json.put("lastModified",  now)

        val opts = info.protectionOptions
        val prot = JSONObject().apply {
            put("enabled", info.enablePackageProtection)
            put("options", JSONArray().apply { opts.forEach { put(it.name) } })
            put("aesEncryption", ProtectionOption.AES_256_GCM in opts)
            put("keyTransform", ProtectionOption.KEY_DERIVATION in opts)
            put("memoryOnly", ProtectionOption.MEMORY_ONLY in opts)
            put("antiDebug", ProtectionOption.ANTI_DEBUG in opts)
            put("filenameHash", ProtectionOption.FILENAME_HASH in opts)
            put("junkInjection", ProtectionOption.JUNK_INJECTION in opts)
            put("configObfuscate", ProtectionOption.CONFIG_OBFUSCATE in opts)
            put("signatureVerify", ProtectionOption.SIGNATURE_VERIFY in opts)
            put("rootDetect", ProtectionOption.ROOT_DETECT in opts)
            put("emulatorDetect", ProtectionOption.EMULATOR_DETECT in opts)
            put("hookDetect", ProtectionOption.HOOK_DETECT in opts)
            put("integrityCheck", ProtectionOption.INTEGRITY_CHECK in opts)
            put("screenshotProtect", ProtectionOption.SCREENSHOT_PROTECT in opts)
            put("vpnProxyDetect", ProtectionOption.VPN_PROXY_DETECT in opts)
            put("cloneAppDetect", ProtectionOption.CLONE_APP_DETECT in opts)
        }
        json.put("protectionOptions", JSONArray().apply { opts.forEach { put(it.name) } })
        json.put("packageProtection", prot)

        when (info.projectType) {
            ProjectType.WEB -> {
                val features = JSONObject().apply {
                    put("htmlTemplate", true)
                    put("cssTemplate",  true)
                    put("jsTemplate",   true)
                }
                json.put("features", features)
            }

            ProjectType.APK, ProjectType.PHP -> {
                val display = JSONObject().apply {
                    put("enableFullscreenMode",  info.enableFullscreenMode)
                    put("enableImmersiveMode",   info.enableImmersiveMode)
                    put("enableKeepScreenOn",    info.enableKeepScreenOn)
                    put("enableOrientationLock", info.enableOrientationLock)
                    put("selectedOrientation",   info.selectedOrientation)
                    put("enablePullToRefresh",   info.enablePullToRefresh)
                    put("enableLoadingAnimation", info.enableLoadingAnimation)
                    put("enableCrashReport",     info.enableCrashReport)
                    put("statusBarColor",         info.statusBarColor)
                    put("statusBarAutoAdapt",     info.statusBarAutoAdapt)
                    put("statusBarColorSource",   info.statusBarColorSource)
                }
                json.put("display", display)

                json.put("securityPolicy", info.securityPolicy.toJson())
                json.put("startupPerformanceMode", info.startupPerformanceMode.name)

                val sig = JSONObject().apply {
                    put("enableCustomSignature", info.enableCustomSignature)
                    put("signingReference",      info.signingReference)
                    put("hasKeystore",           info.signingReference.isNotBlank())
                }
                json.put("signature", sig)
            }

            ProjectType.NODEJS -> {
                val wv = JSONObject().apply {
                    put("enableJavaScript",                  info.enableJavaScript)
                    put("enableDomStorage",                  info.enableDomStorage)
                    put("enableWebViewZoom",                 info.enableWebViewZoom)
                    put("enableCache",                       info.enableCache)
                    put("enableCookies",                     info.enableCookies)
                    put("enableDatabase",                    info.enableDatabase)
                    put("enableGeolocation",                 info.enableGeolocation)
                    put("enableMixedContent",                info.enableMixedContent)
                    put("enableFileAccess",                  info.enableFileAccess)
                    put("enableContentAccess",               info.enableContentAccess)
                    put("enableFileAccessFromFileURLs",      info.enableFileAccessFromFileURLs)
                    put("enableUniversalAccessFromFileURLs", info.enableUniversalAccessFromFileURLs)
                    put("selectedUserAgent",                 info.selectedUserAgent)
                    put("customUserAgent",                   info.customUserAgent)
                }
                json.put("webviewSettings", wv)
                val display = JSONObject().apply {
                    put("enableFullscreenMode",  info.enableFullscreenModeWv)
                    put("enableImmersiveMode",   info.enableImmersiveModeWv)
                    put("enableKeepScreenOn",    info.enableKeepScreenOnWv)
                    put("enableOrientationLock", info.enableOrientationLockWv)
                    put("selectedOrientation",   info.selectedOrientationWv)
                    put("enablePullToRefresh",   info.enablePullToRefreshWv)
                    put("enableLoadingAnimation", info.enableLoadingAnimationWv)
                    put("enableCrashReport",     info.enableCrashReport)
                    put("statusBarColor",         info.statusBarColorWv)
                    put("statusBarAutoAdapt",     info.statusBarAutoAdaptWv)
                    put("statusBarColorSource",   info.statusBarColorSourceWv)
                }
                json.put("display", display)

                json.put("securityPolicy", info.securityPolicy.toJson())
                json.put("startupPerformanceMode", info.startupPerformanceMode.name)

                val sig = JSONObject().apply {
                    put("enableCustomSignature", info.enableCustomSignature)
                    put("signingReference",      info.signingReference)
                    put("hasKeystore",           info.signingReference.isNotBlank())
                }
                json.put("signature", sig)
            }
        }

        return json
    }

    private fun com.zfsn.visiodroidstudio.ShellSecurityPolicy.toJson(): JSONObject = JSONObject().apply {
        put("disableBackup", disableBackup)
        put("disableWebViewDebugging", disableWebViewDebugging)
        put("disableProtectedFileAccess", disableProtectedFileAccess)
        put("blockViewSourceScheme", blockViewSourceScheme)
        put("openExternalLinksInBrowser", openExternalLinksInBrowser)
        put("noStoreProtectedResponses", noStoreProtectedResponses)
        put("enableSafeBrowsing", enableSafeBrowsing)
        put("blockCleartextNetwork", blockCleartextNetwork)
        put("enforceHttpsForRemote", enforceHttpsForRemote)
        put("blockIntentScheme", blockIntentScheme)
        put("blockExternalDownloads", blockExternalDownloads)
        put("disableGeolocation", disableGeolocation)
        put("blockMixedContent", blockMixedContent)
    }

    // ── 工具：从 Uri 获取文件扩展名 ────────────────────────────────
    private fun getFileExtension(context: Context, uri: Uri): String? {
        return context.contentResolver.getType(uri)?.substringAfterLast("/")
    }

    private fun safeSourceDir(path: String, fallback: String): String {
        val normalized = path.trim().replace('\\', '/').trim('/')
        if (normalized.isBlank()) return ""
        val segments = normalized.split('/')
            .map { segment -> segment.trim().filter { it.isLetterOrDigit() || it == '_' || it == '-' || it == '.' } }
            .filter { it.isNotBlank() && it != "." && it != ".." }
        return segments.joinToString("/").takeIf { it.isNotBlank() } ?: fallback
    }

    private fun safeEntryFile(path: String, fallback: String): String {
        val normalized = path.trim().replace('\\', '/').trim('/')
        return normalized.takeIf { it.isNotBlank() && !it.contains("..") } ?: fallback
    }

    private fun defaultSourceDirName(projectType: ProjectType): String = when (projectType) {
        ProjectType.APK, ProjectType.PHP -> "app"
        ProjectType.WEB -> "web"
        ProjectType.NODEJS -> "app"
    }

    private fun appTemplate(info: ProjectInfo): String = """
        <!DOCTYPE html>
        <html lang="zh-CN">
        <head><meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1.0"><title>${info.appName}</title></head>
        <body><h1>${info.appName}</h1><p>VisioDroid Studio App Project</p></body>
        </html>
    """.trimIndent()

    private fun phpTemplate(info: ProjectInfo): String = """
        <?php
        header('Content-Type: text/html; charset=utf-8');
        ?>
        <!DOCTYPE html>
        <html lang="zh-CN"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1.0"><title>${info.appName}</title></head><body><h1>${info.appName}</h1><p>PHP runtime ready.</p></body></html>
    """.trimIndent()

    private fun nodeTemplate(info: ProjectInfo): String = """
        <!DOCTYPE html>
        <html lang="zh-CN">
        <head><meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1.0"><title>${info.appName}</title></head>
        <body><h1>${info.appName}</h1><p>Node.js 项目模板。请在 package.json 中配置 start 或 dev 脚本。</p></body>
        </html>
    """.trimIndent()

    private fun nodePackageJson(info: ProjectInfo): String = """
        {
          "name": "${info.appName.lowercase().replace(Regex("[^a-z0-9_-]"), "-")}",
          "version": "${info.versionName}",
          "scripts": {
            "dev": "node server.js",
            "start": "node server.js"
          },
          "dependencies": {}
        }
    """.trimIndent()

    private fun nodeServerJs(info: ProjectInfo): String = """
        const http = require('http');
        const fs = require('fs');
        const path = require('path');

        const port = Number(process.env.PORT || 3000);
        const publicDir = path.join(__dirname, 'public');

        http.createServer((req, res) => {
          const targetPath = (req.url || '/') === '/' ? '/index.html' : (req.url || '/').split('?')[0];
          const file = path.normalize(path.join(publicDir, decodeURIComponent(targetPath)));
          if (!file.startsWith(publicDir)) {
            res.writeHead(403);
            res.end('Forbidden');
            return;
          }
          fs.readFile(file, (err, data) => {
            if (err) {
              res.writeHead(404);
              res.end('Not Found');
              return;
            }
            res.writeHead(200);
            res.end(data);
          });
        }).listen(port, '127.0.0.1', () => console.log('${info.appName} running on ' + port));
    """.trimIndent()
}
