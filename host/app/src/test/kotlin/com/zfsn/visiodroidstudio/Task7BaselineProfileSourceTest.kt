package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Task7BaselineProfileSourceTest {
    private val root = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "settings.gradle.kts").exists()) dir else dir.parentFile
    }

    private fun projectFile(path: String) = File(root, path).readText()

    private fun profileState(profile: String): String {
        val pendingProfile = """
            # Baseline Profile 待通过 baselineprofile 模块在 Android 设备上生成。
            # 请勿手写 HSPL 规则；运行 generateBaselineProfile 后提交采集结果。
        """.trimIndent()
        val contentLines = profile.lineSequence()
            .map(String::trim)
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        val className = """(?:[A-Za-z_${'$'}][A-Za-z0-9_${'$'}]*/)*[A-Za-z_${'$'}][A-Za-z0-9_${'$'}]*"""
        val type = """(?:\[*(?:[ZBCSIJFD]|L$className;))"""
        val baselineRule = Regex(
            """^H?S?P?L$className;(?:->(?:<init>|<clinit>|[A-Za-z_${'$'}][A-Za-z0-9_${'$'}]*)\((?:$type)*\)(?:V|$type))?${'$'}"""
        )
        val hasGeneratedRules = contentLines.isNotEmpty() && contentLines.all(baselineRule::matches)
        val isPendingCollection = profile.trim() == pendingProfile
        val hasPendingMarker = profile.lineSequence().any { it.contains("待通过 baselineprofile 模块") }
        return when {
            hasGeneratedRules && !isPendingCollection && !hasPendingMarker -> "generated"
            isPendingCollection && contentLines.isEmpty() -> "pending"
            else -> "invalid"
        }
    }

    private fun constantValue(source: String, name: String): String =
        requireNotNull(Regex("const val $name = \\\"([^\\\"]+)\\\"").find(source)) { "missing $name" }
            .groupValues[1]

    @Test
    fun baselineProfilePluginAndProducerAreConfigured() {
        val catalog = projectFile("gradle/libs.versions.toml")
        val settings = projectFile("settings.gradle.kts")
        val rootGradle = projectFile("build.gradle.kts")
        val appGradle = projectFile("app/build.gradle.kts")
        val producerGradle = projectFile("baselineprofile/build.gradle.kts")

        assertTrue(catalog.contains("androidx-baselineprofile"))
        assertTrue(catalog.contains("android-test"))
        assertTrue(catalog.contains("benchmark-macro-junit4"))
        assertTrue(catalog.contains("androidx-test-runner"))
        assertTrue(catalog.contains("androidx-test-uiautomator"))
        assertTrue(settings.contains("include(\":baselineprofile\")"))
        assertTrue(rootGradle.contains("alias(libs.plugins.androidx.baselineprofile) apply false"))
        assertTrue(rootGradle.contains("alias(libs.plugins.android.test) apply false"))
        assertTrue(appGradle.contains("id(\"androidx.baselineprofile\")"))
        assertTrue(appGradle.contains("baselineProfile(project(\":baselineprofile\"))"))
        assertTrue(appGradle.contains("automaticGenerationDuringBuild = false"))
        assertTrue(producerGradle.contains("targetProjectPath = \":app\""))
        assertTrue(producerGradle.contains("useConnectedDevices = true"))
        assertTrue(!producerGradle.contains("ManagedVirtualDevice"))
        assertTrue(!producerGradle.contains("managedDevices +="))
        assertTrue(producerGradle.contains("androidx.benchmark.suppressErrors"))
    }

    @Test
    fun generatorCoversRealJourneysAndProfileContainsNoHandwrittenRules() {
        val generator = projectFile(
            "baselineprofile/src/main/kotlin/com/zfsn/visiodroidstudio/baselineprofile/BaselineProfileGenerator.kt"
        )
        val benchmark = projectFile(
            "baselineprofile/src/main/kotlin/com/zfsn/visiodroidstudio/baselineprofile/AppJourneyBenchmark.kt"
        )
        val constants = projectFile("app/src/main/kotlin/com/zfsn/visiodroidstudio/Constants.kt")
        val profile = projectFile("app/src/main/baseline-prof.txt")

        assertTrue(generator.contains("BaselineProfileRule"))
        assertTrue(generator.contains("requireArm64Target()"))
        assertTrue(generator.contains("collect(packageName = PACKAGE_NAME)"))
        assertTrue(generator.contains("startActivityAndWait()"))
        assertFalse(generator.contains("By.text(\"运行时设置\")"))
        assertTrue(generator.contains("By.text(\"四宫格\")"))
        assertTrue(generator.contains("completeConsentIfShown(device)"))
        assertTrue(generator.contains("By.text(\"同意并继续\")"))
        assertTrue(generator.contains("By.desc(\"搜索\")"))
        assertTrue(generator.contains("setText(PROJECT_NAME)"))
        assertTrue(generator.contains("By.desc(\"退出搜索\")"))
        assertTrue(generator.contains("By.desc(\"菜单\")"))
        assertTrue(generator.contains("By.desc(\"一键展开\")"))
        assertTrue(generator.contains("By.desc(\"预览\")"))
        assertTrue(generator.contains("Until.gone(By.desc(\"预览\"))"))
        assertTrue(generator.contains("By.text(\"同意并继续\").enabled(true)"))
        assertTrue(!generator.contains("?.click()"))
        assertTrue(generator.contains("createBenchmarkProject"))
        assertTrue(generator.contains("By.text(PROJECT_NAME)"))
        assertTrue(generator.contains("const val PROJECT_DIR = \"${'$'}PROJECTS_ROOT/${'$'}PROJECT_NAME\""))
        assertTrue(constantValue(generator, "PROJECTS_ROOT") == constantValue(constants, "DEFAULT_PROJECTS_DIR"))
        assertTrue(generator.contains("\\\"name\\\":\\\"${'$'}PROJECT_NAME\\\""))
        assertTrue(generator.contains("\\\"projectType\\\":\\\"WEB\\\""))
        assertTrue(generator.contains("\\\"packageName\\\":\\\"com.example.baselineprofile\\\""))
        assertTrue(profileState(profile) != "invalid")
        assertTrue(benchmark.contains("MacrobenchmarkRule"))
        assertTrue(benchmark.contains("requireArm64Target()"))
        assertTrue(benchmark.contains("StartupTimingMetric()"))
        assertTrue(benchmark.contains("FrameTimingMetric()"))
        assertTrue(benchmark.contains("CompilationMode.None()"))
        assertTrue(benchmark.contains("CompilationMode.Partial(BaselineProfileMode.Require)"))
        assertTrue(benchmark.contains("completeConsentIfShown()"))
        assertTrue(benchmark.contains("By.desc(\"搜索\")"))
        assertTrue(benchmark.contains("setText(PROJECT_NAME)"))
        assertTrue(benchmark.contains("By.desc(\"预览\")"))
        assertTrue(benchmark.contains("Until.gone(By.desc(\"预览\"))"))
        assertTrue(benchmark.contains("By.text(\"同意并继续\").enabled(true)"))
        assertTrue(benchmark.contains("Until.findObject(By.desc(\"打开侧边栏\"))"))
        assertTrue(!benchmark.contains("?.click()"))
        assertTrue(benchmark.contains("pm clear ${'$'}PACKAGE_NAME"))
        assertTrue(benchmark.contains("By.text(\"四宫格\")"))
        val deviceRequirements = projectFile(
            "baselineprofile/src/main/kotlin/com/zfsn/visiodroidstudio/baselineprofile/DeviceRequirements.kt"
        )
        assertTrue(deviceRequirements.contains("Build.SUPPORTED_ABIS.firstOrNull() == REQUIRED_ABI"))
        assertTrue(deviceRequirements.contains("const val REQUIRED_ABI = \"arm64-v8a\""))
    }

    @Test
    fun profileStateAcceptsPendingFile() {
        assertTrue(
            profileState(
                "# Baseline Profile 待通过 baselineprofile 模块在 Android 设备上生成。\n" +
                    "# 请勿手写 HSPL 规则；运行 generateBaselineProfile 后提交采集结果。"
            ) == "pending"
        )
    }

    @Test
    fun profileStateAcceptsGeneratedFile() {
        assertTrue(
            profileState(
                "Lcom/example/App;\n" +
                    "HSPLcom/example/App;-><init>()V\n" +
                    "PLcom/example/App;->setName(Ljava/lang/String;[I)V"
            ) == "generated"
        )
    }

    @Test
    fun profileStateRejectsMixedOrMalformedFile() {
        assertTrue(profileState("# 待通过 baselineprofile 模块\nHSPLcom/example/App;->onCreate()V") == "invalid")
        assertTrue(profileState("# 待通过 baselineprofile 模块\nHello world") == "invalid")
        assertTrue(profileState("Hello world") == "invalid")
        assertTrue(profileState("Lthis is ordinary text;") == "invalid")
        assertTrue(profileState("HHHLcom/example/App;") == "invalid")
        assertTrue(profileState("HLcom/example/App;->garbage") == "invalid")
        assertTrue(profileState("HSPLcom/example/App;->onCreate()V\ninvalid") == "invalid")
    }
}
