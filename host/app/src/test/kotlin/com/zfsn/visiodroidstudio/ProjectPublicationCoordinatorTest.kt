package com.zfsn.visiodroidstudio

import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectPublicationCoordinatorTest {
    @Test
    fun projectNameMustBeOneSafePathSegment() {
        val parent = Files.createTempDirectory("vds-name-validation").toFile()
        listOf("", " ", ".", "..", "nested/project", "nested\\project", File.separator).forEach { name ->
            val result = runCatching { ProjectPublicationCoordinator.createWorkspace(parent, name) }
            assertTrue("应拒绝项目名: $name", result.isFailure)
        }

        val workspace = ProjectPublicationCoordinator.createWorkspace(parent, "Valid Project")
        assertTrue(workspace.finalDirectory.canonicalFile.parentFile == parent.canonicalFile)
    }

    @Test
    fun stagingProjectStaysHiddenUntilValidatedPublication() {
        val parent = Files.createTempDirectory("vds-publication").toFile()
        val workspace = ProjectPublicationCoordinator.createWorkspace(parent, "PublishedProject")
        val staging = workspace.stagingDirectory
        val finalDirectory = workspace.finalDirectory

        assertTrue(staging.isDirectory)
        assertTrue(staging.name.startsWith(".vds-staging-"))
        assertFalse(isVisible(staging))

        File(staging, "project.json").writeText("{}")
        File(staging, "project_config.json").writeText("{}")
        val result = ProjectPublicationCoordinator.publish(workspace)

        assertTrue(result.success)
        assertTrue(finalDirectory.isDirectory)
        assertTrue(isVisible(finalDirectory))
    }

    @Test
    fun failedAndIncompleteDirectoriesNeverBecomeVisible() {
        val parent = Files.createTempDirectory("vds-failed-publication").toFile()
        val workspace = ProjectPublicationCoordinator.createWorkspace(parent, "BrokenProject")
        val staging = workspace.stagingDirectory

        ProjectPublicationCoordinator.markFailed(workspace, "copy failed")
        assertFalse(isVisible(staging))

        val incomplete = File(parent, "IncompleteProject").also { it.mkdirs() }
        File(incomplete, "random.txt").writeText("partial")
        assertFalse(isVisible(incomplete))

        val legacy = File(parent, "LegacyProject").also { it.mkdirs() }
        File(legacy, "index.html").writeText("<html></html>")
        assertTrue(isVisible(legacy))

        val legacyNested = File(parent, "LegacyNestedProject").also { it.mkdirs() }
        File(legacyNested, "app").mkdirs()
        File(legacyNested, "app/index.html").writeText("<html></html>")
        assertTrue(isVisible(legacyNested))
    }

    @Test
    fun copyFailureIsReturnedAndStopsAtFirstFailedFile() {
        val source = Files.createTempDirectory("vds-copy-source").toFile()
        File(source, "first.txt").writeText("first")
        File(source, "second.txt").writeText("second")
        val destination = Files.createTempDirectory("vds-copy-target").toFile()
        var attempts = 0
        val copier: (File, File) -> Unit = { input, output ->
            attempts++
            if (input.name == "second.txt") error("forced copy failure")
            input.copyTo(output)
        }

        val result = ProjectPublicationCoordinator.copyDirectory(source, destination, copier)

        assertFalse(result.success)
        assertTrue(result.message.contains("second.txt"))
        assertTrue(attempts == 2)
    }

    @Test
    fun concurrentSameNamePublicationAllowsExactlyOneWinner() {
        val parent = Files.createTempDirectory("vds-concurrent-publication").toFile()
        val first = completedWorkspace(parent, "SameProject")
        val second = completedWorkspace(parent, "SameProject")
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        val futures = listOf(first, second).map { workspace ->
            executor.submit<ProjectFileOperationResult> {
                start.await()
                ProjectPublicationCoordinator.publish(workspace)
            }
        }

        start.countDown()
        val results = futures.map { it.get() }
        executor.shutdown()

        assertTrue(results.count { it.success } == 1)
        assertTrue(File(parent, "SameProject").isDirectory)
    }

    @Test
    fun existingEmptyAndNonEmptyTargetsArePreserved() {
        listOf(false, true).forEach { withContent ->
            val parent = Files.createTempDirectory("vds-existing-target").toFile()
            val workspace = completedWorkspace(parent, "ExistingProject")
            val target = File(parent, "ExistingProject").also { it.mkdirs() }
            val sentinel = File(target, "sentinel.txt")
            if (withContent) sentinel.writeText("keep")

            val result = ProjectPublicationCoordinator.publish(workspace)

            assertFalse(result.success)
            assertTrue(target.isDirectory)
            if (withContent) assertTrue(sentinel.readText() == "keep")
        }
    }

    @Test
    fun legacyVisibilityAndTypeDetectionUseTheSameLayouts() {
        val parent = Files.createTempDirectory("vds-project-types").toFile()
        mapOf(
            "php-root" to ("index.php" to ProjectType.PHP),
            "php-src" to ("src/index.php" to ProjectType.PHP),
            "web-app" to ("app/index.html" to ProjectType.WEB),
            "web-www" to ("www/index.html" to ProjectType.WEB),
            "web-public" to ("public/index.html" to ProjectType.WEB),
            "web-src" to ("src/index.html" to ProjectType.WEB),
            "web-web" to ("web/index.html" to ProjectType.WEB),
            "node-root" to ("package.json" to ProjectType.NODEJS),
            "node-app" to ("app/package.json" to ProjectType.NODEJS),
            "node-server" to ("server.js" to ProjectType.NODEJS),
            "node-app-js" to ("app.js" to ProjectType.NODEJS),
            "node-modules" to ("node_modules" to ProjectType.NODEJS),
            "apk-manifest" to ("AndroidManifest.xml" to ProjectType.APK),
            "apk-app-manifest" to ("app/src/main/AndroidManifest.xml" to ProjectType.APK),
            "apk-gradle-groovy" to ("build.gradle" to ProjectType.APK),
            "apk-gradle" to ("build.gradle.kts" to ProjectType.APK)
        ).forEach { (name, layout) ->
            val directory = File(parent, name).also { it.mkdirs() }
            File(directory, layout.first).also {
                if (layout.first == "node_modules") it.mkdirs()
                else it.also { file -> file.parentFile?.mkdirs() }.writeText("fixture")
            }
            assertTrue(ProjectPublicationCoordinator.isVisibleProjectDirectory(directory))
            assertTrue(ProjectPublicationCoordinator.determineProjectType(directory) == layout.second)
        }
    }

    @Test
    fun importedLayoutMatrixReturnsTypeSourceAndEntryFromRealFiles() {
        val parent = Files.createTempDirectory("vds-import-layouts").toFile()
        mapOf(
            "php" to Triple("src/index.php", ProjectType.PHP, "src" to "index.php"),
            "web" to Triple("public/index.html", ProjectType.WEB, "public" to "index.html"),
            "node" to Triple("server.js", ProjectType.NODEJS, "" to "server.js"),
            "apk" to Triple("app/src/main/AndroidManifest.xml", ProjectType.APK, "" to "")
        ).forEach { (name, fixture) ->
            val directory = File(parent, name).also { it.mkdirs() }
            File(directory, fixture.first).also { it.parentFile?.mkdirs() }.writeText("fixture")

            val layout = requireNotNull(ProjectPublicationCoordinator.detectProjectLayout(directory))

            assertEquals(fixture.second, layout.projectType)
            assertEquals(fixture.third.first, layout.sourcePath)
            assertEquals(fixture.third.second, layout.entryFileName)
        }
    }

    @Test
    fun mixedProjectsUseStrongestPhysicalLayoutType() {
        val parent = Files.createTempDirectory("vds-mixed-layouts").toFile()
        mapOf(
            "node-over-web" to (listOf("package.json", "public/index.html") to ProjectType.NODEJS),
            "apk-over-web" to (listOf("build.gradle", "web/index.html") to ProjectType.APK),
            "apk-over-node" to (listOf("app/src/main/AndroidManifest.xml", "server.js") to ProjectType.APK),
            "node-over-php" to (listOf("app.js", "src/index.php") to ProjectType.NODEJS),
            "php-over-web" to (listOf("index.php", "index.html") to ProjectType.PHP)
        ).forEach { (name, fixture) ->
            val directory = File(parent, name).also { it.mkdirs() }
            fixture.first.forEach { path ->
                File(directory, path).also { it.parentFile?.mkdirs() }.writeText("fixture")
            }

            assertEquals(fixture.second, requireNotNull(ProjectPublicationCoordinator.detectProjectLayout(directory)).projectType)
        }
    }

    @Test
    fun validExplicitLayoutOverridesPhysicalLayoutAndSupportsNestedSource() {
        val project = Files.createTempDirectory("vds-explicit-layout").toFile()
        File(project, "build.gradle").writeText("fixture")
        File(project, "web/public").mkdirs()
        File(project, "web/public/home.html").writeText("fixture")
        File(project, "project_config.json").writeText(
            """{"projectType":"WEB","webSourcePath":"web/public","entryFileName":"home.html"}"""
        )

        assertEquals(ProjectLayout(ProjectType.WEB, "web/public", "home.html"), ProjectPublicationCoordinator.detectProjectLayout(project))
    }

    @Test
    fun maliciousExplicitLayoutPathsAreRejected() {
        val invalidLayouts = listOf(
            "/absolute" to "home.html",
            "web\\public" to "home.html",
            "web/./public" to "home.html",
            "web/../public" to "home.html",
            "web/public" to "",
            "web/public" to ".",
            "web/public" to "..",
            "web/public" to "nested/home.html",
            "web/public" to "nested\\home.html",
            "web/public" to "/home.html"
        )
        invalidLayouts.forEachIndexed { index, (sourcePath, entryFileName) ->
            val project = Files.createTempDirectory("vds-invalid-layout-$index").toFile()
            File(project, "web/public").mkdirs()
            File(project, "web/public/home.html").writeText("fixture")
            File(project, "project_config.json").writeText(
                """{"projectType":"WEB","webSourcePath":"$sourcePath","entryFileName":"$entryFileName"}"""
            )

            assertEquals(null, ProjectPublicationCoordinator.detectProjectLayout(project))
        }
    }

    @Test
    fun providerChildNameMustResolveInsideStagingRoot() {
        val staging = Files.createTempDirectory("vds-provider-name").toFile()
        val nested = File(staging, "nested").also { it.mkdirs() }

        assertEquals(File(nested, "safe.txt").canonicalFile, ProjectPublicationCoordinator.resolveImportChild(nested, "safe.txt", staging))
        listOf("", " ", ".", "..", "../escape", "nested/file", "nested\\file", File.separator).forEach { name ->
            assertTrue("应拒绝 Provider 名称: $name", runCatching {
                ProjectPublicationCoordinator.resolveImportChild(nested, name, staging)
            }.isFailure)
        }
    }

    @Test
    fun providerCopyRejectsExistingTargetsAtEveryDepth() {
        val source = Files.createTempDirectory("vds-provider-source").toFile()
        val destination = Files.createTempDirectory("vds-provider-destination").toFile()
        File(source, "nested").mkdirs()
        File(source, "nested/file.txt").writeText("incoming")
        File(destination, "nested").mkdirs()

        val result = ProjectPublicationCoordinator.copyDirectory(source, destination)

        assertFalse(result.success)
        assertTrue(result.message.contains("目标已存在"))
        assertFalse(File(destination, "nested/file.txt").exists())
    }

    @Test
    fun failedMarkerWriteHasObservableResult() {
        val parent = Files.createTempDirectory("vds-marker-result").toFile()
        val workspace = ProjectPublicationCoordinator.createWorkspace(parent, "FailedProject")

        val result = ProjectPublicationCoordinator.markFailed(workspace, "diagnostic")

        assertTrue(result.success)
        assertTrue(result.message.contains("diagnostic"))
    }

    private fun completedWorkspace(parent: File, name: String): ProjectPublicationWorkspace =
        ProjectPublicationCoordinator.createWorkspace(parent, name).also { workspace ->
            File(workspace.stagingDirectory, "project.json").writeText("{}")
            File(workspace.stagingDirectory, "project_config.json").writeText("{}")
        }

    private fun isVisible(directory: File): Boolean =
        ProjectPublicationCoordinator.isVisibleProjectDirectory(directory)
}
