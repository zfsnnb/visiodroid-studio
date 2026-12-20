package com.zfsn.visiodroidstudio.utils

/**
 * 验证工具类
 */
object Validator {
    
    /**
     * 验证应用名称
     * @param appName 应用名称
     * @return 是否有效
     */
    fun isValidAppName(appName: String): Boolean {
        return appName.isNotBlank() && appName.length in 2..50
    }
    
    /**
     * 验证包名
     * @param packageName 包名
     * @return 是否有效
     */
    fun isValidPackageName(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        
        val packageNameRegex = Regex("^([a-z][a-z0-9_]*\\.)*[a-z][a-z0-9_]*$")
        return packageNameRegex.matches(packageName)
    }
    
    /**
     * 验证版本号
     * @param versionName 版本号
     * @return 是否有效
     */
    fun isValidVersionName(versionName: String): Boolean {
        if (versionName.isBlank()) return false
        
        val versionRegex = Regex("^(\\d+\\.){0,2}\\d+$")
        return versionRegex.matches(versionName)
    }
    
    /**
     * 验证构建号
     * @param versionCode 构建号
     * @return 是否有效
     */
    fun isValidVersionCode(versionCode: String): Boolean {
        return versionCode.isNotBlank() && versionCode.all { it.isDigit() } && versionCode.toIntOrNull()?.let { it > 0 } ?: false
    }
    
    /**
     * 验证网址（严格模式）
     * 要求：
     *  1. 必须以 http:// 或 https:// 开头
     *  2. 域名部分必须包含至少一个点（如 example.com）
     *  3. 顶级域名至少 2 个字母
     *  4. 不接受纯 IP 简写、纯数字或随机乱码
     * @param url 网址
     * @return 是否有效
     */
    fun isValidUrl(url: String): Boolean {
        if (url.isBlank()) return false
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false

        // 严格校验：协议 + 合法域名（有点分隔）+ 可选端口和路径
        val strictUrlRegex = Regex(
            "^(https?://)([a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.)" +
            "+[a-zA-Z]{2,}(:\\d{1,5})?(/[^\\s]*)?\$"
        )
        return strictUrlRegex.matches(url)
    }
    
    /**
     * 验证Keystore别名
     * @param alias 别名
     * @return 是否有效
     */
    fun isValidKeystoreAlias(alias: String): Boolean {
        return alias.isNotBlank() && alias.length in 1..100
    }
    
    /**
     * 验证密码
     * @param password 密码
     * @return 是否有效
     */
    fun isValidPassword(password: String): Boolean {
        return password.isNotBlank() && password.length >= 6
    }
    
    /**
     * 验证文件路径
     * @param path 文件路径
     * @return 是否有效
     */
    fun isValidFilePath(path: String): Boolean {
        return path.isNotBlank() && !path.contains("..")
    }
    
    /**
     * 验证文件扩展名
     * @param fileName 文件名
     * @param allowedExtensions 允许的扩展名列表
     * @return 是否有效
     */
    fun isValidFileExtension(fileName: String, allowedExtensions: List<String>): Boolean {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        return extension in allowedExtensions.map { it.lowercase() }
    }
}
