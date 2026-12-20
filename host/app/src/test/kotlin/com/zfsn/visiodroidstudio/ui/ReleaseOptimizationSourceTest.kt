package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseOptimizationSourceTest {
    private val projectRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "app/build.gradle.kts").exists()) dir else dir.parentFile
    }

    @Test
    fun releaseConfigurationStatesTheRealR8Status() {
        val gradle = File(projectRoot, "app/build.gradle.kts").readText()
        val release = gradle.substringAfter("release {").substringBefore("debug {")
        assertTrue(release.contains("isMinifyEnabled   = true"))
        assertTrue(release.contains("isShrinkResources = true"))
        assertTrue(release.contains("isDebuggable = false"))
        assertTrue(release.contains("proguard-android-optimize.txt"))
    }
}
