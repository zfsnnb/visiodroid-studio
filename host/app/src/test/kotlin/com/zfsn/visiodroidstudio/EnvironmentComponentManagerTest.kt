package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class EnvironmentComponentManagerTest {
    @Test
    fun fullCleanupIncludesAllPrivateRuntimeRoots() {
        val filesDir = File("/private/files")
        val externalFilesDir = File("/external/files")

        val targets = EnvironmentComponentManager.fullEnvironmentCleanupTargetsForTest(filesDir, externalFilesDir)

        assertEquals(
            listOf(
                File(filesDir, "usr"),
                File(filesDir, "build-env"),
                File(filesDir, "runtimes/node"),
                File(filesDir, "runtimes/node-deps"),
                File(externalFilesDir, "build-env")
            ),
            targets
        )
    }
}
