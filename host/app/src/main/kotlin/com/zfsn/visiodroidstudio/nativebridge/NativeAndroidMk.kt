package com.zfsn.visiodroidstudio.nativebridge

object NativeAndroidMk {
    fun generateVdsUserBlock(
        selection: NativeSourceSelection,
        simpleProtectionEnabled: Boolean
    ): String {
        val selectedSources = selection.compilableSources.joinToString(" ") {
            escapePath("vdsuser/${selection.relativePath(it)}")
        }
        val includeDirectories = (listOf("") + selection.headerDirectories)
            .distinct()
            .sorted()
            .joinToString(" ") { relativeDirectory ->
                val path = if (relativeDirectory == "") "vdsuser" else "vdsuser/$relativeDirectory"
                "${'$'}(LOCAL_PATH)/${escapePath(path)}"
            }
        val compileHardening = if (simpleProtectionEnabled) " -ffunction-sections -fdata-sections" else ""
        val linkHardening = if (simpleProtectionEnabled) " -Wl,--exclude-libs,ALL" else ""
        val releaseHardening = if (simpleProtectionEnabled) """
ifeq (${ '$' }(NDK_DEBUG),0)
LOCAL_CFLAGS += -flto
LOCAL_CPPFLAGS += -flto
LOCAL_LDFLAGS += -flto -Wl,--strip-all
endif
""".trimIndent() else ""
        return """
include ${'$'}(CLEAR_VARS)
LOCAL_MODULE := vdsuser
LOCAL_SRC_FILES := vds_user_bridge.cpp $selectedSources
LOCAL_C_INCLUDES := $includeDirectories
LOCAL_CONLYFLAGS := -std=c11
LOCAL_CPP_FEATURES := exceptions
LOCAL_CPPFLAGS := -std=c++17 -fvisibility-inlines-hidden
LOCAL_CFLAGS := -fvisibility=hidden -fstack-protector-strong -D_FORTIFY_SOURCE=2$compileHardening
LOCAL_LDFLAGS := -Wl,--gc-sections -Wl,-z,relro,-z,now,-z,noexecstack -Wl,--version-script,${'$'}(LOCAL_PATH)/vdsuser.exports.map$linkHardening
$releaseHardening
include ${'$'}(BUILD_SHARED_LIBRARY)
""".trimIndent()
    }

    private fun escapePath(path: String): String {
        val normalized = path.replace('\\', '/')
        require(normalized.isNotBlank()) { "Native 源文件路径无效：$path" }
        require(normalized.none(Character::isISOControl)) {
            "Native 源文件路径包含控制字符：$path"
        }
        require(normalized.split('/').none { it.isBlank() || it == "." || it == ".." }) {
            "Native 源文件路径越界：$path"
        }
        return normalized
            .replace("$", "$$")
            .replace("#", "\\#")
            .replace(" ", "\\ ")
    }
}