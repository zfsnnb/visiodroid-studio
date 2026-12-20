package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class ResourceMergeCacheSourceTest {
    private val appRoot = File(requireNotNull(System.getProperty("user.dir")))

    @Test
    fun releaseResourceMergeDoesNotTrustStaleIntermediateOutputs() {
        val gradle = appRoot.resolve("build.gradle.kts").readText()

        assertTrue(gradle.contains("mergeReleaseResources"))
        assertTrue(gradle.contains("outputs.upToDateWhen { false }"))
    }
}
