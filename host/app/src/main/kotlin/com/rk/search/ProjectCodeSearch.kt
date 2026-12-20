package com.rk.search

import android.content.Context
import com.rk.activities.main.MainViewModel
import com.rk.file.FileObject
import com.rk.search.code.CodeSearchDirect
import com.rk.search.utils.GlobExcluder
import com.rk.settings.Settings
import kotlinx.coroutines.flow.Flow

/**
 * 全项目代码搜索入口。
 *
 * 上游 `search/SearchViewModel.kt`（516 行）同时管理两套策略：
 * `CodeSearchDirect`（文件系统遍历）与 `CodeSearchIndexed`（Room 索引库），
 * 并负责索引的建立、增量更新与失效。VDS 未引入索引体系，
 * 这里只保留 direct 策略，接口收窄为一个挂起查询。
 *
 * direct 策略的能力与上游完全一致：递归遍历、glob 排除、
 * 隐藏文件开关、二进制文件跳过（扩展名 + 内容双重探测）、
 * 10MB 单文件上限、1MB 分块处理超长行、大小写敏感开关、
 * 结果为可点击跳转的 [CodeItem]（含语法高亮片段）。
 */
object ProjectCodeSearch {

    /**
     * 在项目内搜索文本。
     *
     * @param context 用于生成高亮片段
     * @param projectRoot 搜索根目录
     * @param query 查询串
     * @param fileMask 扩展名过滤，返回 true 表示纳入搜索；默认全部纳入
     * @param openPaths 已在编辑器中打开的文件路径，这些文件跳过磁盘搜索
     * @param ignoreCase 是否忽略大小写，默认取 [Settings.search_ignore_case]
     * @return 结果流，逐条发射匹配项
     */
    fun search(
        context: Context,
        projectRoot: FileObject,
        query: String,
        fileMask: (String) -> Boolean = { true },
        openPaths: Set<String> = emptySet(),
        ignoreCase: Boolean = Settings.search_ignore_case,
    ): Flow<CodeItem> =
        CodeSearchDirect(
            context = context,
            projectRoot = projectRoot,
            mainViewModel = MainViewModel.instance,
            fileMaskFilter = fileMask,
            excluder = GlobExcluder(Settings.excluded_files),
            ignoreCase = ignoreCase,
            openPaths = openPaths,
        )
            .search(query)
}
