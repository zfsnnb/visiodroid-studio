package com.zfsn.visiodroidstudio

import android.content.Context

object DefaultPackagingPreferences {
    private const val PREFS_NAME = "VisioDroid_Default_Packaging"
    private const val KEY_PACKAGING_MODE = "packaging_mode"
    private const val KEY_RESOURCE_MODE = "resource_mode"

    fun read(context: Context): DefaultPackagingSelection {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return DefaultPackagingSelection(
            packagingMode = ApkPackagingMode.fromName(prefs.getString(KEY_PACKAGING_MODE, ApkPackagingMode.COMPILE.name)),
            resourceMode = WebResourceMode.fromName(prefs.getString(KEY_RESOURCE_MODE, WebResourceMode.BUNDLED_ASSETS.name))
        ).normalized()
    }

    fun save(context: Context, selection: DefaultPackagingSelection) {
        val normalized = selection.normalized()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PACKAGING_MODE, normalized.packagingMode.name)
            .putString(KEY_RESOURCE_MODE, normalized.resourceMode.name)
            .apply()
    }
}

data class DefaultPackagingSelection(
    val packagingMode: ApkPackagingMode,
    val resourceMode: WebResourceMode
) {
    fun normalized(): DefaultPackagingSelection =
        if (packagingMode == ApkPackagingMode.COMPILE) this else copy(resourceMode = WebResourceMode.BUNDLED_ASSETS)
}
