package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkBuildNativeConfigRefreshSourceTest {
    private val source = File(
        System.getProperty("user.dir"),
        "src/main/kotlin/com/zfsn/visiodroidstudio/ApkBuildScreen.kt"
    ).readText()

    @Test
    fun latestProjectConfigRefreshesEveryNativeBuildField() {
        val refresh = source.substringAfter("private fun loadLatestProjectConfig(").substringBefore("\n}\n")

        assertTrue(refresh.contains("nativeModuleEnabled = NativeModuleConfig.readEnabled(json)"))
        assertTrue(refresh.contains("nativeModuleAbis = NativeModuleConfig.readAbis(json)"))
        assertTrue(refresh.contains("nativeModuleLanguage = NativeModuleConfig.readLanguage(json)"))
        assertTrue(refresh.contains("nativeSimpleProtectionEnabled = NativeModuleConfig.readSimpleProtectionEnabled(json)"))
    }
}
