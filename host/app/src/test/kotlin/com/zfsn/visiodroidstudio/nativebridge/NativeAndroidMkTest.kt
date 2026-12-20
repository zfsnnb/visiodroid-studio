package com.zfsn.visiodroidstudio.nativebridge

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeAndroidMkTest {
    @Test
    fun cppBlockGeneratesSourcesAndRecursiveIncludeDirectories() {
        val selection = selection(
            NativeModuleLanguage.CPP,
            "vds_user.cpp",
            "feature_one/src/helper.cpp",
            "feature_one/public/api.hpp",
            "feature_one/public/detail/types.h"
        )

        val block = NativeAndroidMk.generateVdsUserBlock(selection, simpleProtectionEnabled = false)

        assertTrue(block.contains("LOCAL_SRC_FILES := vds_user_bridge.cpp vdsuser/vds_user.cpp vdsuser/feature_one/src/helper.cpp"))
        assertTrue(block.contains("LOCAL_C_INCLUDES := \$(LOCAL_PATH)/vdsuser \$(LOCAL_PATH)/vdsuser/feature_one/public \$(LOCAL_PATH)/vdsuser/feature_one/public/detail"))
        assertTrue(block.contains("LOCAL_CONLYFLAGS := -std=c11"))
        assertTrue(block.contains("LOCAL_CPPFLAGS := -std=c++17"))
        assertTrue(block.contains("LOCAL_CPP_FEATURES := exceptions"))
        assertTrue(block.contains("-Wl,--version-script,\$(LOCAL_PATH)/vdsuser.exports.map"))
        assertFalse(block.contains("-flto"))
        assertFalse(block.contains("--strip-all"))
    }

    @Test
    fun cppExceptionContractKeepsCatchHandlersAndBuildFlagTogether() {
        val selection = selection(NativeModuleLanguage.CPP, "vds_user.cpp")

        val block = NativeAndroidMk.generateVdsUserBlock(selection, simpleProtectionEnabled = false)
        val bridge = NativeJniBridgeSource.generate()

        assertTrue(block.contains("LOCAL_CPP_FEATURES := exceptions"))
        assertTrue(bridge.contains("catch (const std::exception&)"))
        assertTrue(bridge.contains("catch (...)"))
    }

    @Test
    fun cBlockKeepsVersionScriptAndAddsReleaseOnlyHardeningWhenEnabled() {
        val selection = selection(NativeModuleLanguage.C, "vds_user.c", "codec/helper.c", "codec/include/helper.h")

        val block = NativeAndroidMk.generateVdsUserBlock(selection, simpleProtectionEnabled = true)

        assertTrue(block.contains("vdsuser/vds_user.c vdsuser/codec/helper.c"))
        assertTrue(block.contains("\$(LOCAL_PATH)/vdsuser/codec/include"))
        assertTrue(block.contains("ifeq (\$(NDK_DEBUG),0)"))
        assertTrue(block.contains("LOCAL_CFLAGS += -flto"))
        assertTrue(block.contains("LOCAL_CPPFLAGS += -flto"))
        assertTrue(block.contains("LOCAL_LDFLAGS += -flto -Wl,--strip-all"))
        assertTrue(block.substringBefore("ifeq (\$(NDK_DEBUG),0)").contains("--version-script"))
    }

    private fun selection(language: NativeModuleLanguage, vararg paths: String): NativeSourceSelection {
        val nativeDir = Files.createTempDirectory("vds-android-mk").toFile()
        File(nativeDir, "vds_native_api.h").writeText("api")
        paths.forEach { path ->
            File(nativeDir, path).apply { parentFile?.mkdirs(); writeText(path) }
        }
        return NativeSourceSelection.select(nativeDir, language)
    }
}
