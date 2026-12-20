package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApplicationIdContractTest {
    private val appRoot = File(requireNotNull(System.getProperty("user.dir")))

    @Test
    fun releaseApplicationUsesAdConfiguredPackageName() {
        val gradle = appRoot.resolve("build.gradle.kts").readText()

        assertTrue(gradle.contains("val shellTemplatePackageName = \"com.zww.chinawhisky.vdd.sdo\""))
        assertTrue(gradle.contains("namespace = \"com.zfsn.visiodroidstudio\""))
        assertTrue(gradle.contains("applicationId = \"com.zww.chinawhisky.vdd.sdo\""))
    }

    @Test
    fun createProjectActivityLaunchUsesCompiledClassWhenApplicationIdDiffersFromNamespace() {
        val main = appRoot.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/MainActivity.kt").readText()

        assertTrue(main.contains("Intent(context, CreateProjectActivity::class.java)"))
        assertFalse(main.contains("${'$'}{context.packageName}.CreateProjectActivity"))
    }
}
