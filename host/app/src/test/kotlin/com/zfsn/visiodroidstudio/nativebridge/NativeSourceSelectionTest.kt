package com.zfsn.visiodroidstudio.nativebridge

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeSourceSelectionTest {
    @Test
    fun selectsCppEntryHeadersAndAuxiliarySourcesWhileExcludingCEntry() {
        val nativeDir = Files.createTempDirectory("vds-native-selection").toFile()
        listOf(
            "vds_native_api.h",
            "support.hpp",
            "vds_user.c",
            "vds_user.cpp",
            "helper.c",
            "codec.cc",
            "engine.cpp",
            "README.md"
        ).forEach { File(nativeDir, it).writeText(it) }

        val selection = NativeSourceSelection.select(nativeDir, NativeModuleLanguage.CPP)

        assertEquals("vds_user.cpp", selection.entrySource.name)
        assertEquals(
            listOf("codec.cc", "engine.cpp", "helper.c", "vds_user.cpp"),
            selection.compilableSources.map(File::getName).sorted()
        )
        assertEquals(
            listOf("support.hpp", "vds_native_api.h"),
            selection.headers.map(File::getName).sorted()
        )
        assertFalse(selection.filesToCopy.any { it.name == "vds_user.c" })
    }

    @Test
    fun recursivelySelectsSourcesAndHeadersWithNativeRelativePaths() {
        val nativeDir = Files.createTempDirectory("vds-native-recursive").toFile()
        File(nativeDir, "vds_native_api.h").writeText("api")
        File(nativeDir, "vds_user.c").writeText("entry")
        File(nativeDir, "vds_user.cpp").writeText("other root entry")
        File(nativeDir, "codec/include/detail.hpp").apply { parentFile?.mkdirs(); writeText("header") }
        File(nativeDir, "codec/src/helper.cc").apply { parentFile?.mkdirs(); writeText("source") }
        File(nativeDir, "codec/src/worker.cpp").writeText("nested source")

        val selection = NativeSourceSelection.select(nativeDir, NativeModuleLanguage.C)

        assertEquals(
            listOf("codec/src/helper.cc", "codec/src/worker.cpp", "vds_user.c"),
            selection.compilableSources.map(selection::relativePath).sorted()
        )
        assertEquals(
            listOf("codec/include/detail.hpp", "vds_native_api.h"),
            selection.headers.map(selection::relativePath).sorted()
        )
        assertFalse(selection.filesToCopy.any { selection.relativePath(it) == "vds_user.cpp" })
    }

    @Test
    fun rejectsNestedReservedEntryBasenamesForEitherLanguage() {
        listOf("nested/vds_user.c", "nested/vds_user.cpp").forEach { nestedEntry ->
            val nativeDir = Files.createTempDirectory("vds-native-nested-entry").toFile()
            File(nativeDir, "vds_native_api.h").writeText("api")
            File(nativeDir, "vds_user.cpp").writeText("entry")
            File(nativeDir, nestedEntry).apply { parentFile?.mkdirs(); writeText("duplicate entry") }

            val error = runCatching {
                NativeSourceSelection.select(nativeDir, NativeModuleLanguage.CPP)
            }.exceptionOrNull()

            assertTrue(error is IllegalArgumentException)
            assertTrue(error?.message.orEmpty().contains("主入口文件名仅允许位于 native 根目录"))
        }
    }

    @Test
    fun derivesSortedDistinctIncludeDirectoriesFromHeaderParents() {
        val nativeDir = Files.createTempDirectory("vds-native-includes").toFile()
        File(nativeDir, "vds_native_api.h").writeText("api")
        File(nativeDir, "vds_user.cpp").writeText("entry")
        File(nativeDir, "feature_one/public/api.hpp").apply { parentFile?.mkdirs(); writeText("header") }
        File(nativeDir, "feature_one/public/detail/types.h").apply { parentFile?.mkdirs(); writeText("header") }
        File(nativeDir, "zeta/include/value.hpp").apply { parentFile?.mkdirs(); writeText("header") }

        val selection = NativeSourceSelection.select(nativeDir, NativeModuleLanguage.CPP)

        assertEquals(
            listOf("", "feature_one/public", "feature_one/public/detail", "zeta/include"),
            selection.headerDirectories
        )
    }

    @Test
    fun rejectsControlCharactersInSelectedSourceRelativePath() {
        val nativeDir = Files.createTempDirectory("vds-native-control-path").toFile()
        File(nativeDir, "vds_native_api.h").writeText("api")
        File(nativeDir, "vds_user.c").writeText("entry")
        File(nativeDir, "bad\tname.c").writeText("source")

        val error = runCatching {
            NativeSourceSelection.select(nativeDir, NativeModuleLanguage.C)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("控制字符"))
    }

    @Test
    fun rejectsMakeSensitiveCharactersInSelectedPaths() {
        listOf("bad name.c", "bad#name.c", "bad${'$'}name.c").forEach { fileName ->
            val nativeDir = Files.createTempDirectory("vds-native-make-path").toFile()
            File(nativeDir, "vds_native_api.h").writeText("api")
            File(nativeDir, "vds_user.c").writeText("entry")
            File(nativeDir, fileName).writeText("source")

            val error = runCatching {
                NativeSourceSelection.select(nativeDir, NativeModuleLanguage.C)
            }.exceptionOrNull()

            assertTrue("expected rejection for $fileName", error is IllegalArgumentException)
            assertTrue(error?.message.orEmpty().contains("Make 敏感字符"))
        }
    }

    @Test
    fun rejectsSelectedFilesThatEscapeNativeDirectory() {
        val projectDir = Files.createTempDirectory("vds-native-escape").toFile()
        val nativeDir = File(projectDir, "native").apply { mkdirs() }
        File(nativeDir, "vds_native_api.h").writeText("api")
        File(nativeDir, "vds_user.c").writeText("entry")
        val outside = File(projectDir, "outside.cpp").apply { writeText("outside") }
        Files.createSymbolicLink(File(nativeDir, "escaped.cpp").toPath(), outside.toPath())

        val error = runCatching {
            NativeSourceSelection.select(nativeDir, NativeModuleLanguage.C)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("路径越界"))
    }

    @Test
    fun missingSelectedEntryUsesClearChineseError() {
        val nativeDir = Files.createTempDirectory("vds-native-missing-entry").toFile()
        File(nativeDir, "vds_user.c").writeText("c")

        val error = runCatching {
            NativeSourceSelection.select(nativeDir, NativeModuleLanguage.CPP)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("缺少选中的 C++ 主入口 vds_user.cpp"))
    }

    @Test
    fun missingStableApiHeaderUsesClearChineseError() {
        val nativeDir = Files.createTempDirectory("vds-native-missing-header").toFile()
        File(nativeDir, "vds_user.c").writeText("c")

        val error = runCatching {
            NativeSourceSelection.select(nativeDir, NativeModuleLanguage.C)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("缺少稳定 C ABI 头文件 vds_native_api.h"))
    }

    @Test
    fun nodeAndNativeUseTheirAbiIntersection() {
        assertEquals(
            listOf("arm64-v8a"),
            NativeAbiSelection.resolve(
                nativeEnabled = true,
                nativeAbis = listOf("arm64-v8a", "x86"),
                nodeEnabled = true,
                nodeAbis = listOf("arm64-v8a", "x86_64")
            )
        )
    }

    @Test
    fun emptyNodeAndNativeIntersectionFailsInChinese() {
        val error = runCatching {
            NativeAbiSelection.resolve(
                nativeEnabled = true,
                nativeAbis = listOf("x86"),
                nodeEnabled = true,
                nodeAbis = listOf("arm64-v8a")
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("Node 与 Native 模块 ABI 没有交集"))
    }

    @Test
    fun enabledNodeWithNoValidAbiFailsBeforePackaging() {
        val error = runCatching {
            NativeAbiSelection.resolve(
                nativeEnabled = false,
                nativeAbis = emptyList(),
                nodeEnabled = true,
                nodeAbis = emptyList()
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("Node 启用时至少需要一个有效 ABI"))
    }

    @Test
    fun phpRuntimeConvergesNativeAndSelectedAbisToAvailablePhpAbi() {
        assertEquals(
            listOf("arm64-v8a"),
            NativeAbiSelection.resolve(
                nativeEnabled = true,
                nativeAbis = listOf("arm64-v8a", "x86_64"),
                nodeEnabled = false,
                nodeAbis = emptyList(),
                phpEnabled = true,
                phpAvailableAbis = listOf("arm64-v8a"),
            )
        )
    }

    @Test
    fun phpRuntimeRejectsSelectionWithoutAvailablePhpAbiInChinese() {
        val error = runCatching {
            NativeAbiSelection.resolve(
                nativeEnabled = true,
                nativeAbis = listOf("x86_64"),
                nodeEnabled = false,
                nodeAbis = emptyList(),
                phpEnabled = true,
                phpAvailableAbis = listOf("arm64-v8a"),
                phpRequestedAbis = listOf("x86_64"),
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("所选 ABI 不包含可用 PHP Runtime ABI"))
    }

    @Test
    fun phpRuntimeRejectsSelectedAbiWithoutPhpEvenWhenNativeIsDisabled() {
        val error = runCatching {
            NativeAbiSelection.resolve(
                nativeEnabled = false,
                nativeAbis = emptyList(),
                nodeEnabled = false,
                nodeAbis = emptyList(),
                phpEnabled = true,
                phpAvailableAbis = listOf("arm64-v8a"),
                phpRequestedAbis = listOf("x86_64"),
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("所选 ABI 不包含可用 PHP Runtime ABI"))
    }

    @Test
    fun nonPhpAndNodeResolutionKeepsExistingBehavior() {
        assertEquals(
            listOf("x86_64"),
            NativeAbiSelection.resolve(
                nativeEnabled = true,
                nativeAbis = listOf("x86_64"),
                nodeEnabled = false,
                nodeAbis = emptyList(),
                phpEnabled = false,
                phpAvailableAbis = emptyList(),
            )
        )
    }
}
