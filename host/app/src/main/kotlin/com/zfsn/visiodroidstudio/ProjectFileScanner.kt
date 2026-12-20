package com.zfsn.visiodroidstudio.manager

import java.io.File
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap

class ProjectFileScanner(private val maxNodes: Int) {
    private val firstFileCache = ConcurrentHashMap<String, String>()

    fun findFirstFile(projectDir: File): File? {
        if (!projectDir.isDirectory || maxNodes <= 0) return null
        firstFileCache[projectDir.absolutePath]?.let { cachedPath ->
            File(cachedPath).takeIf { it.isFile }?.let { return it }
            firstFileCache.remove(projectDir.absolutePath)
        }

        val pending = ArrayDeque<File>()
        pending.add(projectDir)
        var visitedNodes = 0
        while (pending.isNotEmpty() && visitedNodes < maxNodes) {
            val node = pending.removeFirst()
            visitedNodes++
            if (node.isFile) {
                firstFileCache[projectDir.absolutePath] = node.absolutePath
                return node
            }
            if (node.isDirectory) {
                // 打开项目只需要一个稳定的可编辑文件；避免对大型目录递归时
                // 先完整排序每层目录，减少额外分配和主线程等待。
                node.listFiles()
                    ?.asSequence()
                    ?.filter { it.name != ".git" && it.name != "node_modules" && it.name != "build" }
                    ?.sortedBy { it.name }
                    ?.forEach(pending::addLast)
            }
        }
        return null
    }
}
