package com.zfsn.visiodroidstudio.terminal

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XedTerminalMigrationContractTest {
    private val projectRoot = requireNotNull(File(".").canonicalFile.parentFile)
    private val terminalRoot = File(projectRoot, "features/terminal")

    @Test
    fun completeXedTerminalSnapshotIsEnabled() {
        val manifest = File(terminalRoot, "src/main/AndroidManifest.xml")
        val sourceFiles = terminalRoot.walkTopDown()
            .filter { it.isFile && "${File.separator}build${File.separator}" !in it.path }
            .toList()

        assertTrue(manifest.isFile)
        assertTrue(sourceFiles.size >= 246)
        val appBuild = File(projectRoot, "app/build.gradle.kts").readText()
        assertTrue(appBuild.contains("java.srcDir(\"../features/terminal/src/main/java\")"))
        assertTrue(appBuild.contains("assets.srcDir(\"../features/terminal/src/main/assets\")"))
    }

    @Test
    fun upstreamRuntimeAssetsAndNativeModulesArePresent() {
        listOf("init.sh", "sandbox.sh", "setup.sh", "utils.sh", "universal_runner.sh").forEach {
            assertTrue(File(terminalRoot, "src/main/assets/terminal/$it").isFile)
        }
        listOf("proot", "link2symlink", "xed-cli").forEach {
            assertTrue(File(terminalRoot, "$it/build.gradle.kts").isFile)
        }
        val setup = File(terminalRoot, "src/main/assets/terminal/setup.sh").readText()
        assertTrue(setup.contains("sandbox.tar.gz"))
        assertTrue(setup.contains(".terminal_setup_ok_DO_NOT_REMOVE"))
    }

    @Test
    fun rootfsInstallUsesXedDownloadAndExtractionSession() {
        val terminal = File(
            terminalRoot,
            "src/main/java/com/rk/activities/terminal/Terminal.kt",
        ).readText()
        val session = File(
            terminalRoot,
            "src/main/java/com/rk/terminal/MkSession.kt",
        ).readText()
        val service = File(
            terminalRoot,
            "src/main/java/com/rk/terminal/SessionService.kt",
        ).readText()

        assertTrue(terminal.contains("getTempDir().child(\"sandbox.tar.gz\")"))
        assertTrue(terminal.contains("downloadFile("))
        assertTrue(terminal.contains("urls = file.urls"))
        assertTrue(service.contains("activity.installNextStage == NEXT_STAGE.EXTRACTION"))
        assertTrue(session.contains("setupSH.absolutePath"))
        assertTrue(session.contains("sandboxSH.absolutePath"))
        assertFalse(terminal.contains("TerminalRootfsInstaller"))
        assertFalse(terminal.contains("PublicOnlyDns"))
    }

    @Test
    fun applicationInitializesXedFeatureAndAdapters() {
        val adapter = File(
            projectRoot,
            "app/src/main/kotlin/com/rk/VdsTerminalAdapter.kt",
        ).readText()
        val app = File(
            projectRoot,
            "app/src/main/kotlin/com/zfsn/visiodroidstudio/VisioDroidStudioApp.kt",
        ).readText()

        assertTrue(app.contains("VdsTerminalAdapter.initialize(this)"))
        assertTrue(adapter.contains("TerminalFeature().also { it.init(application) }"))
        assertTrue(adapter.contains("fun currentProject()"))
        assertTrue(adapter.contains("fun openFile(file: File)"))
    }

    @Test
    fun termuxDependenciesStayOnUpstreamVersion() {
        val build = File(terminalRoot, "build.gradle.kts").readText()
        assertTrue(build.contains("terminal-view:v0.118.3"))
        assertTrue(build.contains("terminal-emulator:v0.118.3"))
        val appBuild = File(projectRoot, "app/build.gradle.kts").readText()
        assertTrue(appBuild.contains("terminal-view:v0.118.3"))
        assertTrue(appBuild.contains("terminal-emulator:v0.118.3"))
    }

    @Test
    fun terminalSettingsUseFixedVdsPreferencesAndLiveValues() {
        val settings = terminalSource("settings/terminal/SettingsTerminalScreen.kt")
        val sharedPreferences = File(
            projectRoot,
            "app/src/main/kotlin/com/zfsn/visiodroidstudio/ui/settings/XedPreferences.kt",
        ).readText()

        assertTrue(settings.contains("PreferenceLayout("))
        assertTrue(settings.contains("PreferenceGroup("))
        assertFalse(settings.contains("VdsTerminalPreferenceLayout("))
        assertFalse(settings.contains("components.compose.preferences.base.PreferenceLayout"))
        assertTrue(sharedPreferences.contains("TopAppBar("))
        assertTrue(sharedPreferences.contains("verticalScroll("))
        val terminalComponents = File(
            projectRoot,
            "app/src/main/kotlin/com/rk/components/VdsTerminalComponents.kt",
        ).readText()
        assertTrue(terminalComponents.contains("Text(valueLabel(value)"))
        assertTrue(terminalComponents.contains("steps = ((max - min) / stepSize - 1).coerceAtLeast(0)"))
        assertTrue(settings.contains("valueLabel = { \"${'$'}it\" }"))
        assertTrue(settings.contains("valueLabel = { \"${'$'}it\" }"))
        assertFalse(settings.contains("lines"))
        assertTrue(settings.contains("min = 5_000"))
        assertTrue(settings.contains("stepSize = 5_000"))
        assertTrue(settings.contains("Spacer(Modifier.height(24.dp))"))
    }

    @Test
    fun terminalDialogsSwitchesAndLoadingFollowVdsContract() {
        val settings = terminalSource("settings/terminal/SettingsTerminalScreen.kt")
        val components = File(
            projectRoot,
            "app/src/main/kotlin/com/rk/components/VdsTerminalComponents.kt",
        ).readText()

        assertTrue(components.contains("FlowRow("))
        assertTrue(components.indexOf("onConfirm()") < components.indexOf("onCancel()"))
        assertTrue(components.contains("VdsTerminalDialogButtons("))
        assertTrue(components.contains("Arrangement.spacedBy(8.dp)"))
        assertTrue(components.contains("val dialogMaxWidth = minOf(640, availableWidth).dp"))
        assertTrue(components.contains("widthIn(min = dialogMinWidth, max = dialogMaxWidth)"))
        assertTrue(components.contains("padding(horizontal = 12.dp, vertical = 12.dp)"))
        assertTrue(settings.contains("AlertDialog("))
        assertTrue(settings.contains("VdsTerminalLoadingOverlay(isLoading)"))
        assertFalse(settings.contains("LoadingPopup"))
        assertFalse(settings.contains("GlobalScope"))
        assertTrue(settings.contains("requireNotNull(context.contentResolver.openOutputStream(uri))"))
        assertTrue(settings.contains("requireNotNull(context.contentResolver.openInputStream(uri))"))
    }

    @Test
    fun terminalSubpagesFadeAndEmbeddedViewsReleaseLifecycleReferences() {
        val settings = terminalSource("settings/terminal/SettingsTerminalScreen.kt")
        val terminal = terminalSource("terminal/TerminalScreen.kt")
        val extraKeys = terminalSource("settings/terminal/ExtraKeys.kt")

        assertTrue(settings.contains("transitionSpec = { NavigationAnimationTransitions.contentTransform }"))
        listOf("TerminalCheckScreen()", "TerminalFontScreen()", "TerminalExtraKeys()").forEach {
            assertTrue(settings.contains(it))
        }
        assertTrue(terminal.contains("WindowInsets.statusBars"))
        assertTrue(terminal.contains("onRelease = { releasedView ->"))
        assertTrue(terminal.contains("virtualKeysView = WeakReference(null)"))
        assertTrue(terminal.contains("terminalView = WeakReference(null)"))
        assertTrue(extraKeys.contains("onRelease = { releasedEditor ->"))
    }

    @Test
    fun terminalPinchUsesSynchronizedPixelBaseline() {
        val backend = terminalSource("terminal/TerminalBackEnd.kt")
        val terminal = terminalSource("terminal/TerminalScreen.kt")
        val settings = terminalSource("settings/terminal/SettingsTerminalScreen.kt")

        assertTrue(backend.contains("private var baseTextSizePx"))
        assertTrue(backend.contains("fun syncTextSize(textSizePx: Int, density: Float"))
        assertTrue(backend.contains("val minTextSizePx = 10f * density"))
        assertTrue(backend.contains("val maxTextSizePx = 20f * density"))
        assertTrue(backend.contains("baseTextSizePx * scale"))
        assertTrue(backend.contains("return appliedTextSizePx / baseTextSizePx"))
        assertFalse(backend.contains("scale.coerceIn(11f, 45f)"))
        assertTrue(terminal.contains("client.resetTextSize(textSizePx, context.resources.displayMetrics.density)"))
        assertTrue(settings.contains("TerminalBackEnd.syncCurrentTextSize"))
        assertTrue(backend.contains("Settings.terminal_font_size = (appliedTextSizePx / density).roundToInt()"))
    }

    @Test
    fun terminalSettingsPolishUsesComposeContracts() {
        val settings = terminalSource("settings/terminal/SettingsTerminalScreen.kt")
        val components = File(
            projectRoot,
            "app/src/main/kotlin/com/rk/components/VdsTerminalComponents.kt",
        ).readText()

        assertTrue(settings.contains("var showUninstallDialog by remember"))
        assertTrue(settings.contains("color = MaterialTheme.colorScheme.error"))
        assertFalse(settings.contains("dialogRes("))
        assertTrue(settings.indexOf("DocumentProvider.setDocumentProviderEnabled(context, false)") < settings.indexOf("Spacer(Modifier.height(24.dp))"))
        assertTrue(components.contains("clip(MaterialTheme.shapes.medium)"))
    }

    @Test
    fun terminalFontAndExtraKeysPagesUseLocalizedFixedAppBars() {
        val fontAdapter = File(
            projectRoot,
            "app/src/main/kotlin/com/rk/settings/editor/VdsFontAdapter.kt",
        ).readText()
        val extraKeys = terminalSource("settings/terminal/ExtraKeys.kt")
        // LSP 迁移后 ResetButton 从 VdsTerminalComponents.kt 独立到 ResetButton.kt，
        // 文案改走 strings.reset_all 资源（中文「全部重置」），红色由 contentColor 承载。
        val resetButton = File(
            projectRoot,
            "app/src/main/kotlin/com/rk/components/ResetButton.kt",
        ).readText()

        assertTrue(fontAdapter.contains("TopAppBar("))
        assertTrue(fontAdapter.contains("Text(\"终端字体\")"))
        assertTrue(fontAdapter.contains("PreferenceGroup(heading = \"代码字体\")"))
        assertFalse(fontAdapter.contains("PreferenceLayout("))
        assertTrue(extraKeys.contains("checkNotNull(BuiltinFileType.JSON.textmateScope)"))
        assertTrue(extraKeys.contains("Text(\"格式说明\""))
        assertTrue(resetButton.contains("stringResource(id = strings.reset_all)"))
        assertTrue(resetButton.contains("contentColor = MaterialTheme.colorScheme.error"))
    }

    @Test
    fun terminalNavigationAndThemeBridgeFollowAppContract() {
        val settings = terminalSource("settings/terminal/SettingsTerminalScreen.kt")
        val terminal = terminalSource("terminal/TerminalScreen.kt")
        val activity = terminalSource("activities/terminal/Terminal.kt")
        val theme = File(projectRoot, "app/src/main/kotlin/com/rk/theme/VdsTerminalTheme.kt").readText()

        assertTrue(settings.contains("onBack: (() -> Unit)? = null"))
        assertTrue(settings.contains("onBack != null -> onBack.invoke()"))
        assertTrue(terminal.contains("SettingsTerminalScreen(navController, onBack = { navController.popBackStack() })"))
        assertTrue(terminal.contains("terminalActivity.onBackPressedDispatcher.onBackPressed()"))
        assertFalse(terminal.contains("IconButton(onClick = { terminalActivity.finish() })"))
        assertTrue(theme.contains("ComposeEmptyActivityTheme"))
        assertTrue(theme.contains("fun syncVdsTerminalTheme(context: Context)"))
        assertTrue(theme.contains("force_dark_mode"))
        assertTrue(theme.contains("color_scheme_enabled"))
        assertTrue(activity.indexOf("syncVdsTerminalTheme(this)") < activity.indexOf("setContent {"))
        assertFalse(theme.contains("MaterialTheme(content = content)"))
        assertTrue(terminal.contains("MaterialTheme.colorScheme.background.luminance() < 0.5f"))
    }

    @Test
    fun terminalFontAdapterSupportsBuiltinsImportsAndProtectedDeletion() {
        val adapter = File(projectRoot, "app/src/main/kotlin/com/rk/settings/editor/VdsFontAdapter.kt").readText()

        listOf("FiraCode-Regular.ttf", "JetBrainsMono-Regular.ttf", "SourceCodePro-Medium.ttf").forEach {
            assertTrue(adapter.contains(it))
        }
        assertTrue(adapter.contains("File(context.filesDir, \"user_fonts\")"))
        assertTrue(adapter.contains("ActivityResultContracts.OpenDocument()"))
        assertTrue(adapter.contains("pref_global_font"))
        assertTrue(adapter.contains("pref_editor_font"))
        assertTrue(adapter.contains("Settings.terminal_font_path"))
        assertTrue(adapter.contains("pendingFontDelete"))
        assertFalse(adapter.contains("Aa 代码 123"))
    }

    @Test
    fun rootfsDownloadsPreferDomesticMirrorsAndFallBackToOriginal() {
        val constants = File(
            terminalRoot,
            "src/main/java/com/rk/terminal/Constants.kt",
        ).readText()
        val terminal = terminalSource("activities/terminal/Terminal.kt")
        val sources = listOf(
            "https://mirrors.ustc.edu.cn/ubuntu-cdimage/ubuntu-base/releases/24.04.3/release",
            "https://mirrors.huaweicloud.com/ubuntu-cdimage/ubuntu-base/releases/24.04.3/release",
            "https://mirrors.aliyun.com/ubuntu-cdimage/ubuntu-base/releases/24.04.3/release",
            "https://github.com/Xed-Editor/Karbon-PackagesX/releases/download/ubuntu",
        )

        assertTrue(sources.all { constants.contains(it) })
        val positions = sources.map { constants.indexOf(it) }
        assertEquals(positions.sorted(), positions)
        assertTrue(terminal.contains("for (url in urls)"))
        assertTrue(terminal.contains("downloadFileFromUrl(url, outputFile, onProgress)"))
        assertTrue(terminal.contains("lastFailure = e"))
        assertTrue(terminal.contains("outputFile.delete()"))
    }

    private fun terminalSource(relativePath: String): String = File(
        terminalRoot,
        "src/main/java/com/rk/$relativePath",
    ).readText()
}
