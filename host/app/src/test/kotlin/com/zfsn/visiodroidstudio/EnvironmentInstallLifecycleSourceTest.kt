package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnvironmentInstallLifecycleSourceTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val main = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/MainActivity.kt").readText()
    private val installer = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/AcsSelfHostedEnvironmentInstaller.kt").readText()
    private val terminalEnvironment = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt").readText()
    private val buildService = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/AcsGradleBuildService.kt").readText()
    private val installState = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/TerminalEnvironmentInstallState.kt").readText()

    @Test
    fun cancelledInstallRemainsBusyUntilItsJobFinishes() {
        val start = main.substringAfter("fun startTerminalEnvironmentInstall()")
            .substringBefore("fun cancelTerminalEnvironmentInstall()")
        val cancel = main.substringAfter("fun cancelTerminalEnvironmentInstall()")
            .substringBefore("LaunchedEffect(currentScreen")

        assertTrue(start.contains("environmentInstallCoordinator.job?.isActive == true"))
        assertTrue(start.contains("environmentInstallCoordinator.job = environmentInstallCoordinator.scope.launch"))
        assertFalse(cancel.contains("terminalInstallState.installing.value = false"))
        assertTrue(cancel.contains("正在停止"))
    }

    @Test
    fun staleInstallCallbacksCannotOverwriteANewerRun() {
        val start = main.substringAfter("fun startTerminalEnvironmentInstall()")
            .substringBefore("fun cancelTerminalEnvironmentInstall()")

        assertTrue(start.contains("installGeneration"))
        assertTrue(start.contains("environmentInstallCoordinator.isCurrent(installGeneration)"))
        assertTrue(start.contains("environmentInstallCoordinator.wasCancelled(installGeneration)"))
        assertTrue(start.contains("val finalResult = if (interrupted)"))
    }

    @Test
    fun activityRecreationReusesTheProcessLevelInstallCoordinator() {
        assertTrue(installState.contains("internal object TerminalEnvironmentInstallCoordinator"))
        assertTrue(installState.contains("val state = TerminalEnvironmentInstallState()"))
        assertTrue(installState.contains("val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)"))
        assertTrue(main.contains("val environmentInstallCoordinator = TerminalEnvironmentInstallCoordinator"))
        assertTrue(main.contains("val applicationContext = context.applicationContext"))
        assertTrue(main.contains("environmentInstallCoordinator.job?.isActive != true && !AcsEnvironmentManager.isInstallEnvironmentRunning()"))
        assertTrue(main.contains("message = terminalInstallState.notice.value"))
    }

    @Test
    fun installerRejectsConcurrentEntryUntilCurrentInstallExits() {
        assertTrue(installer.contains("installRunning.compareAndSet(false, true)"))
        assertTrue(installer.contains("installRunning.set(false)"))
    }

    @Test
    fun domesticSourcesPreferCurrentCommandlineToolsAndFastManifestMirror() {
        assertTrue(installer.contains("CMDLINE_TOOLS_VERSION = \"13114758\""))
        assertTrue(installer.indexOf("DOMESTIC_ACS_MANIFEST_PRIMARY_URL") < installer.indexOf("DOMESTIC_ACS_MANIFEST_SECONDARY_URL"))
        assertTrue(installer.contains("https://fastly.jsdelivr.net/gh/AndroidCSOfficial/acs-build-system@main/acs-manifest.json"))
    }

    @Test
    fun termuxDomesticSourcesPreferReachableUniversityMirrorsBeforeTencent() {
        val sources = installer.substringAfter("private val DOMESTIC_TERMUX_BASE_URLS = listOf(")
            .substringBefore(")")
        assertTrue(sources.indexOf("https://mirrors.ustc.edu.cn/termux/apt/termux-main") >= 0)
        assertTrue(sources.indexOf("https://mirrors.tuna.tsinghua.edu.cn/termux/apt/termux-main") >= 0)
        assertTrue(sources.indexOf("mirrors.ustc.edu.cn") < sources.indexOf("mirrors.cloud.tencent.com"))
        assertTrue(terminalEnvironment.contains("?: \"https://mirrors.ustc.edu.cn/termux/apt/termux-main\""))
    }

    @Test
    fun managedAapt2IsPreparedBeforeInstallStatusAndReusedByBuilds() {
        val installCompletion = installer.substringAfter("installAcsNativeBuildTools(context, downloadsDir, onOutput)")
            .substringBefore("success = status.hasRequiredBuildTools")
        val buildEntry = buildService.substringAfter("fun executeTasks(")
            .substringBefore("val envStatus = AcsEnvironmentManager.status(context)")
        val preparation = buildService.substringAfter("fun prepareManagedAapt2(context: Context)")
            .substringBefore("private fun summarizeFailureOutput")

        assertTrue(installCompletion.contains("AcsGradleBuildService.prepareManagedAapt2(context)"))
        assertTrue(installCompletion.indexOf("prepareManagedAapt2(context)") < installCompletion.indexOf("AcsEnvironmentManager.status(context)"))
        assertTrue(buildEntry.contains("prepareManagedAapt2(context)"))
        assertTrue(preparation.contains("源路径"))
        assertTrue(preparation.contains("目标路径"))
        assertTrue(preparation.contains("targetDirectory.isDirectory || targetDirectory.mkdirs()"))
        assertTrue(installCompletion.contains("val aapt2Preparation = AcsGradleBuildService.prepareManagedAapt2(context)"))
        assertTrue(installCompletion.contains("aapt2Preparation.exceptionOrNull()"))
    }

    @Test
    fun managedAapt2UpdateDecisionIsIdempotent() {
        val source = ManagedAapt2FileState(exists = true, length = 128, lastModified = 200, sha256 = "source-v2")

        assertEquals(
            ManagedAapt2UpdateDecision.COPY,
            managedAapt2UpdateDecision(source, ManagedAapt2FileState(false, 0, 0, ""), null)
        )
        assertEquals(
            ManagedAapt2UpdateDecision.COPY,
            managedAapt2UpdateDecision(source, ManagedAapt2FileState(true, 64, 200, "target-v2"), null)
        )
        assertEquals(
            ManagedAapt2UpdateDecision.COPY,
            managedAapt2UpdateDecision(
                source,
                ManagedAapt2FileState(true, 128, 200, "source-v1"),
                ManagedAapt2Marker(sourceSha256 = "source-v1", targetSha256 = "source-v1")
            )
        )
        assertEquals(
            ManagedAapt2UpdateDecision.COPY,
            managedAapt2UpdateDecision(
                source,
                ManagedAapt2FileState(true, 128, 200, "damaged"),
                ManagedAapt2Marker(sourceSha256 = "source-v2", targetSha256 = "source-v2")
            )
        )
        assertEquals(
            ManagedAapt2UpdateDecision.REUSE,
            managedAapt2UpdateDecision(
                source,
                ManagedAapt2FileState(true, 128, 200, "source-v2"),
                ManagedAapt2Marker(sourceSha256 = "source-v2", targetSha256 = "source-v2")
            )
        )
    }

    @Test
    fun managedAapt2PublicationIsLockedVerifiedAndAtomic() {
        val preparation = buildService.substringAfter("fun prepareManagedAapt2(context: Context)")
            .substringBefore("private fun buildAapt2MissingMessage")
        val atomicPublication = preparation.substringAfter("private fun moveManagedAapt2IntoPlace")

        assertTrue(buildService.contains("private val managedAapt2PreparationLock = Any()"))
        assertTrue(preparation.contains("synchronized(managedAapt2PreparationLock)"))
        assertTrue(preparation.contains("File.createTempFile("))
        assertTrue(preparation.contains("target.parentFile"))
        assertTrue(preparation.contains("temp.sha256()"))
        assertTrue(preparation.contains("sourceState.sha256"))
        assertTrue(preparation.contains("temp.setExecutable(true, false)"))
        assertTrue(preparation.contains("StandardCopyOption.ATOMIC_MOVE"))
        assertTrue(preparation.contains("StandardCopyOption.REPLACE_EXISTING"))
        assertTrue(preparation.contains("AtomicMoveNotSupportedException"))
        assertTrue(preparation.indexOf("moveManagedAapt2IntoPlace") < preparation.indexOf("marker.writeText"))
        assertEquals(1, atomicPublication.windowed("Files.move(".length).count { it == "Files.move(" })
        assertTrue(atomicPublication.contains("throw IllegalStateException(\"原子发布不受支持\""))
        assertFalse(atomicPublication.contains("Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)"))
        assertTrue(preparation.contains("源路径：${'$'}{source?.displayPath ?: sourceFile.absolutePath}"))
        assertTrue(preparation.contains("目标路径：${'$'}{target.absolutePath}"))
    }

    @Test
    fun managedAapt2PreparationCleansOnlyItsOwnTemporaryFileOnFailure() {
        val preparation = buildService.substringAfter("fun prepareManagedAapt2(context: Context)")
            .substringBefore("private fun buildAapt2MissingMessage")
        val copyBranch = preparation.substringAfter("if (managedAapt2UpdateDecision")
            .substringBefore("check(target.setExecutable")

        assertTrue(copyBranch.contains("val temp = File.createTempFile("))
        assertTrue(copyBranch.contains("try {"))
        assertTrue(copyBranch.contains("finally {"))
        assertTrue(copyBranch.contains("Files.deleteIfExists(temp.toPath())"))
        assertFalse(copyBranch.contains("target.delete"))
        assertFalse(copyBranch.contains("sourceFile.delete"))
    }
}
