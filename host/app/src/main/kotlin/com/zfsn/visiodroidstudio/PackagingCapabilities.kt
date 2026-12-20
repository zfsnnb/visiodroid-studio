package com.zfsn.visiodroidstudio

data class PackagingCapabilities(
    val ordinaryPackaging: Boolean,
    val compilePackaging: Boolean,
    val assetsProtection: Boolean,
    val dexProtection: Boolean,
    val soProtection: Boolean
) {
    fun supportsPackaging(mode: ApkPackagingMode): Boolean = when (mode) {
        ApkPackagingMode.SHELL -> ordinaryPackaging
        ApkPackagingMode.COMPILE -> compilePackaging
    }

    fun supportsResourceMode(mode: WebResourceMode): Boolean = when (mode) {
        WebResourceMode.BUNDLED_ASSETS -> assetsProtection
        WebResourceMode.DEX_ENCRYPTED -> dexProtection
        WebResourceMode.SO_ENCRYPTED -> soProtection
    }

    fun normalizeResourceMode(packagingMode: ApkPackagingMode, resourceMode: WebResourceMode): WebResourceMode =
        if (packagingMode == ApkPackagingMode.COMPILE && supportsResourceMode(resourceMode)) {
            resourceMode
        } else {
            WebResourceMode.BUNDLED_ASSETS
        }

    companion object {
        fun forProjectType(projectType: ProjectType): PackagingCapabilities {
            val apk = projectType == ProjectType.APK
            return PackagingCapabilities(
                ordinaryPackaging = true,
                compilePackaging = true,
                assetsProtection = true,
                dexProtection = apk,
                soProtection = apk
            )
        }
    }
}
