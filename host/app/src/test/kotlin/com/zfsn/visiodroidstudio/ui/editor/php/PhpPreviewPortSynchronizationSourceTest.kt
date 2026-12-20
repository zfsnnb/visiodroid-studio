package com.zfsn.visiodroidstudio.ui.editor.php

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class PhpPreviewPortSynchronizationSourceTest {
    private val helperSource = File(
        System.getProperty("user.dir"),
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/php/PHPServerHelper.kt",
    ).readText()

    private val previewSource = File(
        System.getProperty("user.dir"),
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt",
    ).readText()

    @Test
    fun helperExposesPortAdoption() {
        val adopt = helperSource.substringAfter("internal fun adoptPort(")
            .substringBefore("fun errorText(")

        assertTrue(adopt.isNotBlank())
        assertTrue(adopt.contains("port = "))
    }

    @Test
    fun previewAdoptsAcquiredLeasePortAfterSuccessfulAcquire() {
        assertTrue(previewSource.contains("phpServerHelper.adoptPort(lease.identity.port)"))
        assertTrue(
            previewSource.indexOf("phpPreviewLease = lease") <
                previewSource.indexOf("phpServerHelper.adoptPort(lease.identity.port)")
        )
    }

    @Test
    fun previewReusesAdoptedPortForBaseUrlAndRelativeUrl() {
        assertTrue(previewSource.contains("baseUrl = phpServerHelper.baseUrl"))
        assertTrue(
            previewSource.contains("PHPServerHelper.relativeUrl(projectDir, request.runtimeFile(request.sourceFile), phpServerHelper.port)")
        )
    }
}
