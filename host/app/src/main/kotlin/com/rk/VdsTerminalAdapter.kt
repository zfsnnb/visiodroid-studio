package com.rk

import android.app.Application
import android.app.Activity
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.GlobalScope

object VdsTerminalAdapter {
    private var currentProjectProvider: () -> String? = { null }
    private var openFileHandler: (File) -> Unit = {}
    private var currentActivityProvider: () -> Activity? = { null }
    private var feature: TerminalFeature? = null

    fun initialize(application: Application) {
        // BuiltinFileType is loaded while VdsUtilsAdapter initializes. Set the
        // resource context first so enum titles can resolve localized strings.
        com.rk.resources.Res.application = application
        com.rk.utils.application = application
        feature = TerminalFeature().also { it.init(application) }
    }

    fun bind(
        currentProject: () -> String?,
        openFile: (File) -> Unit,
        currentActivity: () -> Activity? = { null },
    ) {
        currentProjectProvider = currentProject
        openFileHandler = openFile
        currentActivityProvider = currentActivity
    }

    fun clear() {
        currentProjectProvider = { null }
        openFileHandler = {}
        currentActivityProvider = { null }
    }

    fun currentProject(): String? = currentProjectProvider()?.takeIf(String::isNotBlank)

    fun openFile(file: File) = openFileHandler(file)

    fun currentActivity(): Activity? = currentActivityProvider()
}

@Suppress("OPT_IN_USAGE")
val DefaultScope: CoroutineScope get() = GlobalScope

object TerminalLauncher {
    var handler: ((Activity, Boolean, String, Array<String>, String, Boolean, String?, Array<String>) -> Unit)? = null

    fun launch(
        activity: Activity,
        sandbox: Boolean = true,
        exe: String,
        args: Array<String> = emptyArray(),
        id: String,
        terminatePreviousSession: Boolean = true,
        workingDir: String? = null,
        env: Array<String> = emptyArray(),
    ): Boolean {
        val callback = handler ?: return false
        callback(activity, sandbox, exe, args, id, terminatePreviousSession, workingDir, env)
        return true
    }
}

object SandboxedProcessRegistry {
    var provider: (suspend (List<String>, String?, List<String>) -> Process)? = null
}

object DocumentProvider {
    fun setDocumentProviderEnabled(context: android.content.Context, enabled: Boolean) = Unit
}
