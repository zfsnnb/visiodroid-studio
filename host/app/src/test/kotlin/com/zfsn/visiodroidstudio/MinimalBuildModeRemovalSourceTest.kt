package com.zfsn.visiodroidstudio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MinimalBuildModeRemovalSourceTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val mainKotlinRoot = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio")
    private val mainKtFiles = mainKotlinRoot.walkTopDown()
        .filter { it.isFile && it.extension == "kt" }
        .toList()
    private val buildScreen = File(mainKotlinRoot, "ApkBuildScreen.kt").readText()
    private val projectConfig = File(mainKotlinRoot, "ProjectConfigData.kt").readText()
    private val apkBuildModeFile = File(mainKotlinRoot, "ApkBuildMode.kt")

    @Test
    fun mainSourceNoLongerReferencesApkBuildModeType() {
        mainKtFiles.forEach { file ->
            assertFalse(
                "${file.name} still references the removed ApkBuildMode type",
                file.readText().contains("ApkBuildMode")
            )
        }
    }

    @Test
    fun mainSourceNoLongerDeclaresOrReferencesMinimalEnumValue() {
        mainKtFiles.forEach { file ->
            val text = file.readText()
            assertFalse(
                "${file.name} still declares the MINIMAL enum constant",
                text.contains("MINIMAL(")
            )
            assertFalse(
                "${file.name} still references ApkBuildMode.MINIMAL",
                text.contains("ApkBuildMode.MINIMAL")
            )
        }
    }

    @Test
    fun mainSourceNoLongerCarriesBuildModeState() {
        mainKtFiles.forEach { file ->
            val text = file.readText()
            assertFalse(
                "${file.name} still holds a lowercase buildMode state field",
                text.contains("buildMode")
            )
            assertFalse(
                "${file.name} still holds a draftBuildMode state field",
                text.contains("draftBuildMode")
            )
            assertFalse(
                "${file.name} still holds a nextBuildMode parameter",
                text.contains("nextBuildMode")
            )
        }
    }

    @Test
    fun apkBuildScreenKeepsShellAndCompilePackagingOptions() {
        assertTrue(
            "ApkBuildScreen must keep the ordinary shell (SHELL) packaging option",
            buildScreen.contains("ApkPackagingMode.SHELL")
        )
        assertTrue(
            "ApkBuildScreen must keep the compile (COMPILE) packaging option",
            buildScreen.contains("ApkPackagingMode.COMPILE")
        )
    }

    @Test
    fun apkBuildScreenNoLongerRendersMinimalBuildModeBlock() {
        assertFalse(
            "ApkBuildScreen must drop the minimal build mode UI block",
            buildScreen.contains("极简模式")
        )
        assertFalse(
            "ApkBuildScreen must drop the standard/minimal build mode radio group",
            buildScreen.contains("包体模式")
        )
    }

    @Test
    fun projectConfigDataNoLongerHasBuildModeField() {
        assertFalse(
            "ProjectConfigData must not carry a buildMode field",
            projectConfig.contains("buildMode")
        )
    }

    @Test
    fun apkBuildModeFileIsClearedOrAbsent() {
        assertTrue(
            "ApkBuildMode.kt must be absent or cleared of the enum definition",
            !apkBuildModeFile.isFile || !apkBuildModeFile.readText().contains("enum class")
        )
    }
}
