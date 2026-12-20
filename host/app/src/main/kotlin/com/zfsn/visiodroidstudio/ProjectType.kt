package com.zfsn.visiodroidstudio

/**
 * 项目类型枚举
 */
enum class ProjectType(val displayName: String, val description: String) {
    WEB(
        displayName = "Web 项目",
        description = "标准的 Web 网页项目"
    ),
    APK(
        displayName = "APK 项目",
        description = "将 Web 项目打包成 Android APK 应用"
    ),
    PHP(
        displayName = "PHP 项目",
        description = "支持 PHP 运行环境的 Android APK 应用"
    ),
    NODEJS(
        displayName = "Node.js 项目",
        description = "支持 Node.js 本地服务预览与 APK 打包运行"
    )
}
