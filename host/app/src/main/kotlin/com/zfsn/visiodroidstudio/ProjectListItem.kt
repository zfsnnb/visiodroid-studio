package com.zfsn.visiodroidstudio.manager

import com.zfsn.visiodroidstudio.ProjectType

/**
 * 项目条目数据模型
 * * @param name 项目名称
 * @param path 项目在手机中的绝对路径
 * @param type 项目类型 (WEB, APK, PHP, NODEJS)
 * @param createdAt 创建时间戳 (用于适配 ProjectManager 旧逻辑)
 * @param iconPath 图标路径 (用于适配 ProjectManager 旧逻辑)
 * @param packageName 应用包名 (用于 UI 显示)
 * @param lastModified 最后修改时间戳 (用于 UI 显示和排序)
 */
data class ProjectListItem(
    val name: String,
    val path: String,
    val type: ProjectType,
    val createdAt: Long,
    val iconPath: String?,
    // 以下字段添加了默认值，以兼容尚未更新的调用处
    val packageName: String = "",
    val lastModified: Long = System.currentTimeMillis()
)
