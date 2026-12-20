package com.rk.runner

import android.app.Activity
import android.content.Context
import com.rk.file.FileObject
import com.rk.icons.Icon

abstract class FileRunner {
    abstract val id: String
    abstract val label: String
    open val description: String? = null
    abstract fun matcher(fileObject: FileObject): Boolean
    abstract suspend fun run(activity: Activity, fileObject: FileObject)
    abstract fun getIcon(context: Context): Icon?
    abstract suspend fun isRunning(): Boolean
    abstract suspend fun stop()
}

object RunnerManager {
    private val runners = mutableListOf<FileRunner>()
    fun addBuiltInRunner(vararg values: FileRunner) { runners.addAll(values) }
    fun removeBuiltInRunner(vararg values: FileRunner) { runners.removeAll(values.toSet()) }
}
