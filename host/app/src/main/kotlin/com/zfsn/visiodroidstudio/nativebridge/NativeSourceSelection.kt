package com.zfsn.visiodroidstudio.nativebridge

import java.io.File

data class NativeSourceSelection(
    val nativeDir: File,
    val entrySource: File,
    val auxiliarySources: List<File>,
    val headers: List<File>
) {
    val compilableSources: List<File> = listOf(entrySource) + auxiliarySources
    val filesToCopy: List<File> = compilableSources + headers
    val headerDirectories: List<String> = headers
        .map { relativePath(it).substringBeforeLast('/', missingDelimiterValue = "") }
        .distinct()
        .sorted()

    fun relativePath(file: File): String {
        val root = nativeDir.canonicalFile
        val candidate = file.canonicalFile
        require(candidate.toPath().startsWith(root.toPath())) {
            "Native 原生模块文件路径越界：${file.absolutePath}"
        }
        return validateRelativePath(candidate.relativeTo(root).invariantSeparatorsPath)
    }

    companion object {
        private val sourceExtensions = setOf("c", "cc", "cpp")
        private val headerExtensions = setOf("h", "hpp")

        fun select(nativeDir: File, language: NativeModuleLanguage): NativeSourceSelection {
            require(nativeDir.isDirectory) { "Native 原生模块目录不存在：${nativeDir.absolutePath}" }
            val entryName = if (language == NativeModuleLanguage.CPP) "vds_user.cpp" else "vds_user.c"
            val languageName = if (language == NativeModuleLanguage.CPP) "C++" else "C"
            val entry = File(nativeDir, entryName)
            require(entry.isFile) { "Native 原生模块缺少选中的 $languageName 主入口 $entryName" }

            require(File(nativeDir, "vds_native_api.h").isFile) {
                "Native 原生模块缺少稳定 C ABI 头文件 vds_native_api.h"
            }
            val root = nativeDir.canonicalFile
            val files = nativeDir.walkTopDown()
                .filter(File::isFile)
                .onEach { file ->
                    require(file.canonicalFile.toPath().startsWith(root.toPath())) {
                        "Native 原生模块文件路径越界：${file.absolutePath}"
                    }
                }
                .toList()
            fun relativePath(file: File) = validateRelativePath(file.canonicalFile.relativeTo(root).invariantSeparatorsPath)
            files.forEach { file ->
                val relative = relativePath(file)
                require('/' !in relative || file.name !in setOf("vds_user.c", "vds_user.cpp")) {
                    "Native 主入口文件名仅允许位于 native 根目录：$relative"
                }
            }
            val auxiliarySources = files.filter { file ->
                file.extension.lowercase() in sourceExtensions &&
                    relativePath(file) != entryName &&
                    relativePath(file) != if (language == NativeModuleLanguage.CPP) "vds_user.c" else "vds_user.cpp"
            }.sortedBy(::relativePath)
            val headers = files.filter { it.extension.lowercase() in headerExtensions }.sortedBy(::relativePath)
            return NativeSourceSelection(root, entry.canonicalFile, auxiliarySources, headers)
        }

        private fun validateRelativePath(path: String): String {
            require(path.none(Character::isISOControl)) {
                "Native 源文件相对路径包含控制字符：${path.map { if (Character.isISOControl(it)) '?' else it }.joinToString("")}"
            }
            require(path.none { it == ' ' || it == '#' || it == '$' }) {
                "Native 源文件相对路径包含 Make 敏感字符（空格、# 或 $）：$path"
            }
            return path
        }
    }
}
