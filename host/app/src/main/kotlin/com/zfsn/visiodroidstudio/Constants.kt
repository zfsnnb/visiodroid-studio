package com.zfsn.visiodroidstudio.utils

/**
 * 常量定义
 */
object Constants {
    
    // 项目相关
    const val DEFAULT_PROJECT_NAME = "MyProject"
    const val DEFAULT_VERSION_NAME = "1.0"
    const val DEFAULT_VERSION_CODE = 1
    const val DEFAULT_PACKAGE_NAME = "com.example.myapp"
    
    // 目录相关
    const val DEFAULT_PROJECTS_DIR = "/storage/emulated/0/VisioDroidStudio/Projects"
    const val WEB_DIR_NAME = "web"
    const val APP_DIR_NAME = "app"
    const val ASSETS_DIR_NAME = "assets"
    const val RES_DIR_NAME = "res"
    
    // 文件相关
    const val PROJECT_CONFIG_FILE = "project.json"
    const val ENCRYPTION_CONFIG_FILE = "encryption.json"
    const val ENCRYPTION_CONFIG_TXT = "encryption_config.txt"
    const val INDEX_HTML_FILE = "index.html"
    const val MAIN_ACTIVITY_FILE = "MainActivity.kt"
    const val ANDROID_MANIFEST_FILE = "AndroidManifest.xml"
    const val BUILD_GRADLE_FILE = "build.gradle.kts"
    
    // 加密相关
    const val AES_KEY_SIZE_256 = 256
    const val AES_KEY_SIZE_128 = 128
    const val IV_SIZE = 16
    const val DEFAULT_ENCRYPTION_ALGORITHM = "AES/CBC/PKCS5Padding"
    
    // 图标相关
    const val ICON_SIZE_RECOMMENDED = 512
    const val ICON_FORMAT_PNG = "png"
    const val ICON_FORMAT_WEBP = "webp"
    
    // WebView相关
    const val DEFAULT_USER_AGENT = "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36"
    
    // 签名相关
    const val DEFAULT_KEYSTORE_ALIAS = "release_key"
    const val DEFAULT_SIGNATURE_ALGORITHM = "SHA256withRSA"
    
    // 文件扩展名
    const val EXT_HTML = "html"
    const val EXT_CSS = "css"
    const val EXT_JS = "js"
    const val EXT_JSON = "json"
    const val EXT_XML = "xml"
    const val EXT_KT = "kt"
    const val EXT_JAVA = "java"
    const val EXT_PNG = "png"
    const val EXT_JPG = "jpg"
    const val EXT_WEBP = "webp"
    
    // MIME类型
    const val MIME_TYPE_IMAGE = "image/*"
    const val MIME_TYPE_ALL = "*/*"
    
    // 动画相关
    const val ANIMATION_DURATION_MS = 300
    const val ANIMATION_DURATION_SHORT_MS = 150
    const val ANIMATION_DURATION_LONG_MS = 500
    
    // UI相关
    const val SPACING_SMALL = 4
    const val SPACING_MEDIUM = 8
    const val SPACING_LARGE = 16
    const val SPACING_EXTRA_LARGE = 24
    
    // 默认值
    const val DEFAULT_TEXT_EMPTY = ""
    const val DEFAULT_INT_ZERO = 0
    const val DEFAULT_BOOLEAN_FALSE = false
    const val DEFAULT_BOOLEAN_TRUE = true
}
