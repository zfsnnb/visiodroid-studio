package com.zfsn.visiodroidstudio.ui.editor

import java.nio.file.Files
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PreviewWorkspaceSnapshotTest {
    @Test
    fun dirtyOverlaysAreWrittenOnlyToGenerationScopedCacheSnapshot() {
        val cache = Files.createTempDirectory("preview-cache").toFile().apply { deleteOnExit() }
        val project = Files.createTempDirectory("preview-project").toFile().apply { deleteOnExit() }
        val entry = project.resolve("app/server.js").apply {
            parentFile.mkdirs()
            writeText("disk")
        }
        val originalModified = entry.lastModified()

        val first = PreviewWorkspaceSnapshot.prepare(cache, project, mapOf(entry to "dirty-one"))
        val second = PreviewWorkspaceSnapshot.prepare(cache, project, mapOf(entry to "dirty-two"))

        assertEquals("disk", entry.readText())
        assertEquals(originalModified, entry.lastModified())
        assertEquals("dirty-one", first.runtimeFile(entry).readText())
        assertEquals("dirty-two", second.runtimeFile(entry).readText())
        assertNotEquals(first.generation, second.generation)
        assertNotEquals(first.root, second.root)
        assertTrue(first.root.canonicalPath.startsWith(cache.canonicalPath))
    }

    @Test
    fun snapshotRejectsOverlayOutsideProjectAndNamesAffectedFile() {
        val cache = Files.createTempDirectory("preview-cache").toFile().apply { deleteOnExit() }
        val project = Files.createTempDirectory("preview-project").toFile().apply { deleteOnExit() }
        val outside = Files.createTempFile("outside", ".php").toFile().apply { deleteOnExit() }

        try {
            PreviewWorkspaceSnapshot.prepare(cache, project, mapOf(outside to "dirty"))
            fail("Expected an out-of-project overlay failure")
        } catch (error: IllegalArgumentException) {
            assertTrue(error.message.orEmpty().contains(outside.absolutePath))
        }
    }

    @Test
    fun snapshotPreservesDatabaseConfigurationAndExcludesOnlyRuntimeData() {
        val cache = Files.createTempDirectory("preview-cache").toFile().apply { deleteOnExit() }
        val project = Files.createTempDirectory("preview-project").toFile().apply { deleteOnExit() }
        project.resolve("index.php").writeText("<?php echo 1;")
        project.resolve(".vds/database/database.config.php").apply { parentFile.mkdirs(); writeText("config") }
        project.resolve(".vds/database/php/example.php").apply { parentFile.mkdirs(); writeText("example") }
        project.resolve(".vds/database/data/ibdata1").apply { parentFile.mkdirs(); writeText("runtime") }
        project.resolve(".vds/database/run/mysql.sock").apply { parentFile.mkdirs(); writeText("runtime") }
        project.resolve(".vds/database/logs/mariadb.log").apply { parentFile.mkdirs(); writeText("runtime") }
        project.resolve(".vds/database/tmp/temp.dat").apply { parentFile.mkdirs(); writeText("runtime") }
        project.resolve(".vds/runtime/server.pid").apply { parentFile.mkdirs(); writeText("42") }
        project.resolve("release.zip").writeText("user archive")
        project.resolve("server.pid").writeText("42")
        project.resolve("runtime-backup.tgz").writeText("runtime archive")

        val snapshot = PreviewWorkspaceSnapshot.prepare(cache, project, emptyMap())

        assertTrue(snapshot.root.resolve("index.php").isFile)
        assertEquals("config", snapshot.root.resolve(".vds/database/database.config.php").readText())
        assertEquals("example", snapshot.root.resolve(".vds/database/php/example.php").readText())
        assertFalse(snapshot.root.resolve(".vds/database/data").exists())
        assertFalse(snapshot.root.resolve(".vds/database/run").exists())
        assertFalse(snapshot.root.resolve(".vds/database/logs").exists())
        assertFalse(snapshot.root.resolve(".vds/database/tmp").exists())
        assertFalse(snapshot.root.resolve(".vds/runtime").exists())
        assertFalse(snapshot.root.resolve("server.pid").exists())
        assertFalse(snapshot.root.resolve("runtime-backup.tgz").exists())
        assertEquals("user archive", snapshot.root.resolve("release.zip").readText())
    }

    @Test
    fun snapshotRejectsFileDirectoryAndLoopingSymbolicLinksWithConcretePath() {
        val cache = Files.createTempDirectory("preview-cache").toFile().apply { deleteOnExit() }
        val project = Files.createTempDirectory("preview-project").toFile().apply { deleteOnExit() }
        val outside = Files.createTempDirectory("preview-outside").toFile().apply { deleteOnExit() }
        val links = listOf(
            project.resolve("file-link.php") to outside.resolve("target.php").apply { writeText("target") },
            project.resolve("directory-link") to outside,
            project.resolve("loop-link") to project.resolve("loop-link"),
        )

        links.forEach { (link, target) ->
            Files.createSymbolicLink(link.toPath(), target.toPath())
            try {
                PreviewWorkspaceSnapshot.prepare(cache, project, emptyMap())
                fail("Expected symbolic link rejection for ${link.absolutePath}")
            } catch (error: IllegalArgumentException) {
                assertTrue(error.message.orEmpty().contains(link.absolutePath))
            } finally {
                Files.delete(link.toPath())
            }
        }
    }

    @Test
    fun generationRootIsDiscardedOnlyForMatchingCacheSnapshot() {
        val cache = Files.createTempDirectory("preview-cache").toFile().apply { deleteOnExit() }
        val project = Files.createTempDirectory("preview-project").toFile().apply { deleteOnExit() }
        project.resolve("index.php").writeText("<?php echo 1;")
        val snapshot = PreviewWorkspaceSnapshot.prepare(cache, project, emptyMap())

        PreviewWorkspaceSnapshot.abandon(snapshot.owner)

        assertFalse(snapshot.root.exists())
        assertTrue(project.resolve("index.php").isFile)
    }

    @Test
    fun cleanupDeletesRuntimeDirectoryLinkWithoutTraversingItsExternalTarget() {
        val cache = Files.createTempDirectory("preview-cache").toFile().apply { deleteOnExit() }
        val project = Files.createTempDirectory("preview-project").toFile().apply { deleteOnExit() }
        val outside = Files.createTempDirectory("preview-cleanup-outside").toFile().apply { deleteOnExit() }
        val outsideFile = outside.resolve("must-survive.txt").apply { writeText("external") }
        project.resolve("index.php").writeText("<?php echo 1;")
        val snapshot = PreviewWorkspaceSnapshot.prepare(cache, project, emptyMap())
        val runtimeLink = snapshot.root.resolve("runtime-link")
        Files.createSymbolicLink(runtimeLink.toPath(), outside.toPath())

        PreviewWorkspaceSnapshot.abandon(snapshot.owner)

        assertFalse(Files.exists(runtimeLink.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS))
        assertTrue(outsideFile.isFile)
        assertEquals("external", outsideFile.readText())
    }

    @Test
    fun generationUsesClockDiskAndPersistentHighWatermarksWithoutReusingDirectories() {
        val cache = Files.createTempDirectory("preview-generation-cache").toFile().apply { deleteOnExit() }
        val project = Files.createTempDirectory("preview-generation-project").toFile().apply { deleteOnExit() }
        project.resolve("index.js").writeText("ok")
        cache.resolve("preview-workspaces/900/project").mkdirs()
        cache.resolve("preview-workspaces").resolve(PreviewSnapshotGenerationStore.HIGH_WATERMARK_FILE).writeText("950\n")

        val first = PreviewWorkspaceSnapshot.prepareForTest(cache, project, emptyMap(), nowMillis = 100L)
        val second = PreviewWorkspaceSnapshot.prepareForTest(cache, project, emptyMap(), nowMillis = 99L)

        assertEquals(951L, first.generation)
        assertEquals(952L, second.generation)
        assertTrue(cache.resolve("preview-workspaces/900/project").isDirectory)
        assertEquals("952", cache.resolve("preview-workspaces/${PreviewSnapshotGenerationStore.HIGH_WATERMARK_FILE}").readText().trim())
    }

    @Test
    fun concurrentGenerationAllocationRetriesWithoutCollisions() {
        val cache = Files.createTempDirectory("preview-generation-race-cache").toFile().apply { deleteOnExit() }
        val project = Files.createTempDirectory("preview-generation-race-project").toFile().apply { deleteOnExit() }
        project.resolve("index.js").writeText("ok")
        val executor = Executors.newFixedThreadPool(4)
        try {
            val snapshots = executor.invokeAll(
                List(8) {
                    Callable { PreviewWorkspaceSnapshot.prepareForTest(cache, project, emptyMap(), nowMillis = 500L) }
                },
            ).map { it.get() }

            assertEquals(8, snapshots.map { it.generation }.toSet().size)
            assertTrue(snapshots.all { it.root.isDirectory })
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun snapshotRejectsOversizedFileBeforeWritingAndNamesPathAndLimit() {
        val cache = Files.createTempDirectory("preview-size-file-cache").toFile().apply { deleteOnExit() }
        val project = Files.createTempDirectory("preview-size-file-project").toFile().apply { deleteOnExit() }
        val large = project.resolve("large.bin").apply { writeBytes(ByteArray(5)) }

        try {
            PreviewWorkspaceSnapshot.prepareForTest(
                cache,
                project,
                emptyMap(),
                limits = PreviewSnapshotLimits(maxFileBytes = 4L, maxTotalBytes = 20L),
            )
            fail("Expected a single-file capacity failure")
        } catch (error: IllegalArgumentException) {
            assertTrue(error.message.orEmpty().contains(large.absolutePath))
            assertTrue(error.message.orEmpty().contains("4"))
        }
    }

    @Test
    fun dirtyOverlayReplacesOriginalSizeInTotalCapacityAndRejectsOverflow() {
        val cache = Files.createTempDirectory("preview-size-overlay-cache").toFile().apply { deleteOnExit() }
        val project = Files.createTempDirectory("preview-size-overlay-project").toFile().apply { deleteOnExit() }
        val overlaid = project.resolve("app.js").apply { writeText("1234") }
        project.resolve("other.js").writeText("5678")
        val limits = PreviewSnapshotLimits(maxFileBytes = 10L, maxTotalBytes = 10L)

        val boundary = PreviewWorkspaceSnapshot.prepareForTest(
            cache,
            project,
            mapOf(overlaid to "123456"),
            limits = limits,
        )
        assertEquals("123456", boundary.runtimeFile(overlaid).readText())

        try {
            PreviewWorkspaceSnapshot.prepareForTest(
                cache,
                project,
                mapOf(overlaid to "1234567"),
                limits = limits,
            )
            fail("Expected an overlay total-capacity failure")
        } catch (error: IllegalArgumentException) {
            assertTrue(error.message.orEmpty().contains(overlaid.absolutePath))
            assertTrue(error.message.orEmpty().contains("10"))
        }
    }

    @Test
    fun smallDirtyOverlayReplacesOversizedDiskFileBeforeCapacityValidation() {
        val cache = Files.createTempDirectory("preview-size-overlay-replace-cache").toFile().apply { deleteOnExit() }
        val project = Files.createTempDirectory("preview-size-overlay-replace-project").toFile().apply { deleteOnExit() }
        val overlaid = project.resolve("large.js").apply { writeBytes(ByteArray(12)) }
        project.resolve("other.js").writeText("12")

        val snapshot = PreviewWorkspaceSnapshot.prepareForTest(
            cache,
            project,
            mapOf(overlaid to "34"),
            limits = PreviewSnapshotLimits(maxFileBytes = 4L, maxTotalBytes = 4L),
        )

        assertEquals("34", snapshot.runtimeFile(overlaid).readText())
        assertEquals("12", snapshot.root.resolve("other.js").readText())
    }

    @Test
    fun excludedFilesAreSkippedBeforeCapacityAccountingAndExactLimitsPass() {
        val cache = Files.createTempDirectory("preview-size-excluded-cache").toFile().apply { deleteOnExit() }
        val project = Files.createTempDirectory("preview-size-excluded-project").toFile().apply { deleteOnExit() }
        project.resolve("index.js").writeText("12345")
        project.resolve(".vds/database/data/large.bin").apply {
            parentFile.mkdirs()
            writeBytes(ByteArray(100))
        }

        val snapshot = PreviewWorkspaceSnapshot.prepareForTest(
            cache,
            project,
            emptyMap(),
            limits = PreviewSnapshotLimits(maxFileBytes = 5L, maxTotalBytes = 5L),
        )

        assertEquals("12345", snapshot.root.resolve("index.js").readText())
        assertFalse(snapshot.root.resolve(".vds/database/data/large.bin").exists())
    }

    @Test
    fun copyPhaseRechecksSourceSizeBeforeWritingChangedFile() {
        val cache = Files.createTempDirectory("preview-size-race-cache").toFile().apply { deleteOnExit() }
        val project = Files.createTempDirectory("preview-size-race-project").toFile().apply { deleteOnExit() }
        val changing = project.resolve("changing.bin").apply { writeBytes(ByteArray(4)) }

        try {
            PreviewWorkspaceSnapshot.prepareForTest(
                cache,
                project,
                emptyMap(),
                limits = PreviewSnapshotLimits(maxFileBytes = 4L, maxTotalBytes = 4L),
                beforeCopy = { changing.writeBytes(ByteArray(5)) },
            )
            fail("Expected changed source capacity failure")
        } catch (error: IllegalArgumentException) {
            assertTrue(error.message.orEmpty().contains(changing.absolutePath))
            assertTrue(error.message.orEmpty().contains("4"))
        }
    }
}
