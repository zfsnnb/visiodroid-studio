package com.rk.terminal

import android.app.Activity
import android.content.Context
import com.rk.VdsTerminalAdapter
import com.rk.exec.pendingCommand
import com.rk.file.FileWrapper
import com.rk.file.child
import com.rk.file.localBinDir
import com.rk.file.localDir
import com.rk.file.localLibDir
import com.rk.file.sandboxHomeDir
import com.rk.settings.Settings
import com.rk.utils.application
import com.rk.utils.getSourceDirOfPackage
import com.rk.utils.getTempDir
import com.rk.xededitor.BuildConfig
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import kotlinx.coroutines.runBlocking
import java.io.File

object MkSession {

    fun createSession(
        context: Context,
        sessionClient: TerminalSessionClient,
        sessionId: String,
        isExtraction: Boolean = false,
    ): Pair<TerminalSession, SessionPwd> {
        val envVariables =
            mapOf(
                "ANDROID_ART_ROOT" to System.getenv("ANDROID_ART_ROOT"),
                "ANDROID_DATA" to System.getenv("ANDROID_DATA"),
                "ANDROID_I18N_ROOT" to System.getenv("ANDROID_I18N_ROOT"),
                "ANDROID_ROOT" to System.getenv("ANDROID_ROOT"),
                "ANDROID_RUNTIME_ROOT" to System.getenv("ANDROID_RUNTIME_ROOT"),
                "ANDROID_TZDATA_ROOT" to System.getenv("ANDROID_TZDATA_ROOT"),
                "BOOTCLASSPATH" to System.getenv("BOOTCLASSPATH"),
                "DEX2OATBOOTCLASSPATH" to System.getenv("DEX2OATBOOTCLASSPATH"),
                "EXTERNAL_STORAGE" to System.getenv("EXTERNAL_STORAGE"),
                "PATH" to "${System.getenv("PATH")}:${localBinDir(context).absolutePath}",
            )

        val workingDir = runBlocking { getPwd(context) }

        val tmpDir = File(getTempDir(), "terminal/$sessionId")

        if (tmpDir.exists()) {
            tmpDir.deleteRecursively()
        }

        tmpDir.mkdirs()

        val env =
            mutableListOf(
                "PROOT=${application!!.applicationInfo.nativeLibraryDir}/libproot.so",
                "PROOT_LOADER=${application!!.applicationInfo.nativeLibraryDir}/libloader.so",
                "PROOT_TMP_DIR=${tmpDir.absolutePath}",
                "WKDIR=${workingDir}",
                "PUBLIC_HOME=${context.getExternalFilesDir(null)?.absolutePath}",
                "COLORTERM=truecolor",
                "TERM=xterm-256color",
                "LANG=C.UTF-8",
                "DEBUG=${BuildConfig.DEBUG}",
                "LOCAL=${localDir(context).absolutePath}",
                "PRIVATE_DIR=${context.filesDir.parentFile!!.absolutePath}",
                "LD_LIBRARY_PATH=${localLibDir(context).absolutePath}",
                "EXT_HOME=${sandboxHomeDir(context)}",
                "HOME=${if (Settings.sandbox){ "/home"} else{ sandboxHomeDir(context)}}",
                "PROMPT_DIRTRIM=2",
                "LINKER=${if(File("/system/bin/linker64").exists()){"/system/bin/linker64"}else{"/system/bin/linker"}}",
                "NATIVE_LIB_DIR=${context.applicationInfo.nativeLibraryDir}",
                "SANDBOX=${Settings.sandbox}",
                "TMP_DIR=${getTempDir()}",
                "TMPDIR=${getTempDir()}",
                "TZ=UTC",
                "DOTNET_GCHeapHardLimit=1C0000000",
                "SOURCE_DIR=${context.applicationInfo.sourceDir}",
                "TERMUX_X11_SOURCE_DIR=${getSourceDirOfPackage(application!!,"com.termux.x11")}",
                "DISPLAY=:0",
            )

        val loader32 = "${context.applicationInfo.nativeLibraryDir}/libloader32.so"
        if (File(loader32).exists()) {
            env.add("PROOT_LOADER_32=$loader32")
        }

        when (Settings.seccomp_mode) {
            "yes" -> env.add("SECCOMP=1")
            // 部分设备/内核在 proot 的 seccomp 路径下会让 execve 返回 ENOSYS，
            // 表现为 “Function not implemented”。默认关闭 seccomp 加速以优先保证兼容性；
            // 需要性能时可在设置里显式选择 “yes”。
            "no", "unspecified" -> env.add("PROOT_NO_SECCOMP=1")
        }

        env.addAll(envVariables.map { "${it.key}=${it.value}" })

        // 调用方传入的变量必须覆盖同名默认值。
        // 之前是简单 addAll，同名 key（尤其 LD_LIBRARY_PATH）会保留两份，
        // 动态链接器只认第一份，导致外部工具链找不到自己的依赖库，
        // 表现为 `exec ...: No such file or directory`（退出码 127）。
        pendingCommand?.env?.let { overrides ->
            val overrideKeys = overrides.mapTo(mutableSetOf()) { it.substringBefore('=') }
            env.removeAll { it.substringBefore('=') in overrideKeys }
            env.addAll(overrides)
        }

        setupTerminalFiles()

        val sandboxSH = localBinDir(context).child("sandbox")
        val setupSH = localBinDir(context).child("setup")

        val args: Array<String>

        val shell =
            if (pendingCommand == null) {
                args =
                    if (Settings.sandbox) {
                        arrayOf(sandboxSH.absolutePath)
                    } else {
                        arrayOf()
                    }
                "/system/bin/sh"
            } else if (pendingCommand!!.sandbox.not()) {
                args = pendingCommand!!.args
                pendingCommand!!.exe
            } else {
                args =
                    mutableListOf(sandboxSH.absolutePath, pendingCommand!!.exe, *pendingCommand!!.args)
                        .toTypedArray<String>()

                "/system/bin/sh"
            }

        val actualShell: String
        val actualArgs: Array<String>
        // 参数约定：libtermux.so 会把 executable 自己补成 argv[0]，
        // 所以这里的数组必须只包含「参数」，不能再用 "-c" 充当占位符。
        //
        // 历史坑：旧的 libtermux.so 漏补 argv[0]，导致数组整体左移一位，
        // `["-c", script]` 里的 "-c" 变成了 bash 的 argv[0]、script 变成了
        // bash 要读取的脚本文件。普通终端因此「看起来能用」，但安装路径
        // 传的是命令字符串，于是报 `-c: '<bash>' '<script>': No such file`。
        //
        // 两类参数要区分清楚：
        //   读脚本文件 → argv 直接给脚本路径（脚本没有 shebang/执行位，
        //                由解释器读取，语义与旧行为一致）
        //   执行命令串 → 必须显式 "-c" + 命令字符串
        val nonSandboxCommand = pendingCommand?.takeIf { !it.sandbox }
        if (isExtraction) {
            actualShell = "/system/bin/sh"
            actualArgs = mutableListOf(setupSH.absolutePath, *args).toTypedArray()
        } else if (nonSandboxCommand != null) {
            actualShell = shell
            actualArgs = arrayOf("-c", *args)
        } else {
            actualShell = shell
            actualArgs = args
        }

        pendingCommand = null

        return TerminalSession(
            actualShell,
            localDir(context).absolutePath,
            actualArgs,
            env.toTypedArray(),
            Settings.terminal_scrollback_buffer,
            sessionClient,
        ) to workingDir
    }
}

suspend fun getPwd(context: Context): String {
    val pendingWorkingDir = pendingCommand?.workingDir
    if (pendingWorkingDir != null) {
        return pendingWorkingDir
    }

    if (context is Activity && context.intent.hasExtra("cwd")) {
        return context.intent.getStringExtra("cwd").toString()
    }

    val currentProject = VdsTerminalAdapter.currentProject()
    if (Settings.project_as_pwd && currentProject != null) {
        return if (Settings.sandbox) currentProject.removePrefix(localDir(context).absolutePath) else currentProject
    }

    return if (Settings.sandbox) {
        "/home"
    } else {
        sandboxHomeDir(context).absolutePath
    }
}
