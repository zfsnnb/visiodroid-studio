package com.zfsn.visiodroidstudio

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object GlobalCrashReporter {
    private const val CRASH_DIR = "crash-reports"
    private const val LATEST_FILE = "latest-crash.txt"
    private const val SHELL_CRASH_FILE = "visiodroid_shell_crash.log"
    private const val PREFS_NAME = "global_crash_reporter"
    private const val KEY_DISMISSED_HASH = "dismissed_hash"
    private const val KEY_DISMISSED_SHELL_TIME = "dismissed_shell_time"
    private const val MAX_REPORT_CHARS = 120_000

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { writeCrashReport(appContext, thread, throwable) }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    fun latestReport(context: Context): String? {
        val file = latestReportFile(context)
        if (file.isFile) {
            runCatching { file.readText().take(MAX_REPORT_CHARS) }.getOrNull()
                ?.takeIf { it.isNotBlank() && !isDismissed(context, it) }
                ?.let { return it }
        }
        return latestShellCrashReport(context)?.takeIf { !isDismissed(context, it) }
    }

    fun clearLatestReport(context: Context) {
        latestReport(context)?.let { report ->
            prefs(context).edit()
                .putString(KEY_DISMISSED_HASH, sha256(report))
                .putLong(KEY_DISMISSED_SHELL_TIME, latestShellCrashModifiedTime())
                .apply()
        }
    }

    fun copyLatestReport(context: Context): Boolean {
        val report = latestReport(context)?.takeIf { it.isNotBlank() } ?: return false
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText("VisioDroidStudio crash report", report))
        return true
    }

    /** Materialize the latest report as a shareable cache file. */
    fun createShareFile(context: Context): File? {
        val report = latestReport(context)?.takeIf { it.isNotBlank() } ?: return null
        val dir = File(context.cacheDir, "crash-reports").also { it.mkdirs() }
        return runCatching {
            File(dir, "visiodroidstudio-crash-${System.currentTimeMillis()}.txt").also { it.writeText(report) }
        }.getOrNull()
    }

    private fun writeCrashReport(context: Context, thread: Thread, throwable: Throwable) {
        val dir = File(context.filesDir, CRASH_DIR).also { it.mkdirs() }
        val report = buildCrashReport(context, thread, throwable)
        latestReportFile(context).writeText(report)
        File(dir, "crash-${System.currentTimeMillis()}.txt").writeText(report)
    }

    private fun latestReportFile(context: Context): File = File(File(context.filesDir, CRASH_DIR).also { it.mkdirs() }, LATEST_FILE)

    private fun isDismissed(context: Context, report: String): Boolean =
        prefs(context).getString(KEY_DISMISSED_HASH, "") == sha256(report)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    private fun latestShellCrashReport(context: Context): String? {
        val dismissedShellTime = prefs(context).getLong(KEY_DISMISSED_SHELL_TIME, 0L)
        val reportFile = shellCrashFiles()
            .filter { it.isFile && it.length() > 0L && it.lastModified() > dismissedShellTime }
            .maxByOrNull { it.lastModified() }
            ?: return null
        val text = runCatching { reportFile.readText().take(MAX_REPORT_CHARS) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        return buildString {
            appendLine("VisioDroid Shell Crash Report")
            appendLine("source=${reportFile.absolutePath}")
            appendLine()
            append(text)
        }
    }

    private fun latestShellCrashModifiedTime(): Long = shellCrashFiles()
        .filter { it.isFile && it.length() > 0L }
        .maxOfOrNull { it.lastModified() }
        ?: 0L

    private fun shellCrashFiles(): List<File> {
        val downloadDir = File("/storage/emulated/0/Download/VisioDroid")
        val downloadLogs = downloadDir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("visiodroid_shell_crash") && it.extension.equals("log", ignoreCase = true) }
            .orEmpty()
        return listOf(
            File("/storage/emulated/0", SHELL_CRASH_FILE),
            File(downloadDir, SHELL_CRASH_FILE)
        ) + downloadLogs
    }

    private fun buildCrashReport(context: Context, thread: Thread, throwable: Throwable): String {
        val stack = StringWriter().also { throwable.printStackTrace(PrintWriter(it)) }.toString()
        val packageInfo = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull()
        val versionName = packageInfo?.versionName ?: "unknown"
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo?.longVersionCode?.toString() ?: "unknown"
        } else {
            @Suppress("DEPRECATION")
            packageInfo?.versionCode?.toString() ?: "unknown"
        }
        val runtime = Runtime.getRuntime()
        val usedMemory = runtime.totalMemory() - runtime.freeMemory()

        return buildString {
            appendLine("VisioDroidStudio Crash Report")
            appendLine("time=${SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault()).format(Date())}")
            appendLine("thread=${thread.name}")
            appendLine("exception=${throwable.javaClass.name}")
            appendLine("message=${throwable.message.orEmpty()}")
            appendLine("package=${context.packageName}")
            appendLine("versionName=$versionName")
            appendLine("versionCode=$versionCode")
            appendLine("android=${Build.VERSION.RELEASE} sdk=${Build.VERSION.SDK_INT}")
            appendLine("device=${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("abi=${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine("memoryUsed=$usedMemory")
            appendLine("memoryMax=${runtime.maxMemory()}")
            appendLine()
            appendLine("---- stacktrace ----")
            append(stack)
        }.take(MAX_REPORT_CHARS)
    }
}
