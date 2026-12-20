package com.zfsn.visiodroidstudio.ui.editor

import com.zfsn.visiodroidstudio.ui.editor.node.NodePreviewIdentity
import com.zfsn.visiodroidstudio.ui.editor.node.NodeProcess
import com.zfsn.visiodroidstudio.ui.editor.node.NodeProcessTarget
import com.zfsn.visiodroidstudio.ui.editor.node.NodeTargetStore
import java.nio.file.Files
import java.nio.file.LinkOption
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewSnapshotRecoveryStateTest {
    @Test
    fun markerPersistsOnlyGenerationRelativeRuntimeLocationAndState() {
        val generationRoot = Files.createTempDirectory("preview-marker").resolve("41").toFile().apply { mkdirs() }
        val metadata = PreviewSnapshotMetadata(41L, 123L, "project", "owned")

        PreviewSnapshotMetadataStore.write(generationRoot, metadata)

        assertEquals(metadata, PreviewSnapshotMetadataStore.read(generationRoot))
        val marker = generationRoot.resolve(PreviewSnapshotMetadataStore.MARKER_FILE).readText()
        assertFalse(marker.contains(generationRoot.absolutePath))
        assertFalse(marker.contains("/workspace"))
    }

    @Test
    fun recoveryRetainsActiveTargetAndCleansOnlyExpiredOrphan() {
        val cache = Files.createTempDirectory("preview-recovery").toFile().apply { deleteOnExit() }
        val now = 100_000L
        val active = PreviewSnapshotMetadata(21L, 1_000L, "project", "owned")
        val expired = PreviewSnapshotMetadata(22L, 1_000L, "project", "owned")
        val recent = PreviewSnapshotMetadata(23L, now - 1_000L, "project", "owned")
        listOf(active, expired, recent).forEach { metadata ->
            val root = cache.resolve("preview-workspaces/${metadata.generation}")
            root.resolve("project").mkdirs()
            PreviewSnapshotMetadataStore.write(root, metadata)
        }

        val result = PreviewSnapshotRecovery.recover(
            cacheDir = cache,
            activeGenerations = setOf(active.generation),
            nowMillis = now,
            orphanGraceMillis = 5_000L,
        )

        assertTrue(result.retainedGenerations.containsAll(setOf(21L, 23L)))
        assertTrue(result.cleanedGenerations.contains(22L))
        assertTrue(cache.resolve("preview-workspaces/21/project").isDirectory)
        assertFalse(cache.resolve("preview-workspaces/22").exists())
        assertTrue(cache.resolve("preview-workspaces/23/project").isDirectory)
    }

    @Test
    fun malformedMarkerIsTreatedAsOrphanOnlyAfterGraceThreshold() {
        val cache = Files.createTempDirectory("preview-recovery").toFile().apply { deleteOnExit() }
        val root = cache.resolve("preview-workspaces/31").apply { mkdirs() }
        root.resolve(PreviewSnapshotMetadataStore.MARKER_FILE).writeText("invalid")
        root.setLastModified(1_000L)

        PreviewSnapshotRecovery.recover(cache, emptySet(), 2_000L, 5_000L)
        assertTrue(root.exists())

        PreviewSnapshotRecovery.recover(cache, emptySet(), 10_000L, 5_000L)
        assertFalse(root.exists())
    }

    @Test
    fun recoveryDeletesGenerationRootLinkWithoutTraversingExternalTarget() {
        val cache = Files.createTempDirectory("preview-recovery").toFile().apply { deleteOnExit() }
        val snapshotsRoot = cache.resolve("preview-workspaces").apply { mkdirs() }
        val outside = Files.createTempDirectory("preview-recovery-outside").toFile().apply { deleteOnExit() }
        val outsideFile = outside.resolve("must-survive.txt").apply { writeText("external") }
        val generationLink = snapshotsRoot.resolve("41")
        Files.createSymbolicLink(generationLink.toPath(), outside.toPath())

        val result = PreviewSnapshotRecovery.recover(cache, emptySet(), 10_000L, 5_000L)

        assertTrue(result.cleanedGenerations.contains(41L))
        assertFalse(Files.exists(generationLink.toPath(), LinkOption.NOFOLLOW_LINKS))
        assertTrue(outsideFile.isFile)
        assertEquals("external", outsideFile.readText())
    }

    @Test
    fun ownershipStateReturnsDetachedActiveGenerationSnapshot() {
        val state = PreviewSnapshotOwnershipState()
        state.createRequest(51L)

        val generations = state.activeGenerations()
        state.createRequest(52L)

        assertEquals(setOf(51L), generations)
        assertEquals(setOf(51L, 52L), state.activeGenerations())
    }

    @Test
    fun activeGenerationsContainsOnlyGenerationsWithRequestLeaseOrProcessOwners() {
        val state = PreviewSnapshotOwnershipState()
        state.restoreGeneration(53L)
        assertFalse(53L in state.activeGenerations())

        val request = state.createRequest(54L)
        assertTrue(54L in state.activeGenerations())
        assertTrue(state.abandon(request))
        assertFalse(54L in state.activeGenerations())

        state.restoreGeneration(55L)
        val lease = requireNotNull(state.acquire(55L, "restored-node"))
        assertTrue(55L in state.activeGenerations())
        assertTrue(state.release(lease))
        assertFalse(55L in state.activeGenerations())

        state.restoreGeneration(56L)
        val process = requireNotNull(state.processStarted(56L))
        assertTrue(56L in state.activeGenerations())
        assertTrue(state.processEnded(process))
        assertFalse(56L in state.activeGenerations())
    }

    @Test
    fun recoveryDeletesExpiredSnapshotAfterPersistedNodeTargetIsCleared() {
        val cache = Files.createTempDirectory("preview-node-target-recovery").toFile().apply { deleteOnExit() }
        val targetDirectory = Files.createTempDirectory("preview-node-target-state").toFile().apply { deleteOnExit() }
        val snapshotGeneration = 57L
        val generationRoot = cache.resolve("preview-workspaces/$snapshotGeneration")
        val runtimeRoot = generationRoot.resolve("project").apply { mkdirs() }
        PreviewSnapshotMetadataStore.write(
            generationRoot,
            PreviewSnapshotMetadata(snapshotGeneration, 1_000L, "project", "owned"),
        )
        val target = NodeProcessTarget(
            generation = 1L,
            identity = NodePreviewIdentity(
                canonicalProjectPath = "/projects/persisted",
                port = 5520,
                runtimeProjectPath = runtimeRoot.canonicalPath,
                snapshotGeneration = snapshotGeneration,
            ),
            owner = "persisted-node",
            runMode = NodeProcess.MODE_SERVER,
            sessionId = "session-57",
            entryFile = "server.js",
        )
        val targetStore = NodeTargetStore(targetDirectory)
        targetStore.markRunning(target, nowMillis = 1_000L)

        val persistedSnapshot = requireNotNull(targetStore.read().recoverableTarget).identity.snapshotGeneration
        val firstRecovery = PreviewSnapshotCoordinator.recover(cache, setOf(persistedSnapshot))
        assertTrue(snapshotGeneration in firstRecovery.retainedGenerations)
        assertTrue(snapshotGeneration in PreviewSnapshotCoordinator.activeGenerations())

        targetStore.clearRecoverable(target.generation)
        assertNull(targetStore.read().recoverableTarget)
        val nextRecovery = PreviewSnapshotCoordinator.recover(cache)

        assertTrue(snapshotGeneration in nextRecovery.cleanedGenerations)
        assertFalse(generationRoot.exists())
        assertNull(PreviewSnapshotCoordinator.acquire(snapshotGeneration, "stale-node"))
    }

    @Test
    fun activeNodeSnapshotSurvivesAnotherPreviewPrepareUntilTargetIsCleared() {
        val cache = Files.createTempDirectory("preview-node-owner-recovery").toFile().apply { deleteOnExit() }
        val targetDirectory = Files.createTempDirectory("preview-node-owner-state").toFile().apply { deleteOnExit() }
        val project = Files.createTempDirectory("preview-node-owner-project").toFile().apply { deleteOnExit() }
        project.resolve("index.js").writeText("console.log('preview')")
        val snapshotGeneration = 58L
        val generationRoot = cache.resolve("preview-workspaces/$snapshotGeneration")
        val runtimeRoot = generationRoot.resolve("project").apply { mkdirs() }
        PreviewSnapshotMetadataStore.write(
            generationRoot,
            PreviewSnapshotMetadata(snapshotGeneration, 1_000L, "project", "owned"),
        )
        val target = NodeProcessTarget(
            generation = 2L,
            identity = NodePreviewIdentity(
                canonicalProjectPath = project.canonicalPath,
                port = 5521,
                runtimeProjectPath = runtimeRoot.canonicalPath,
                snapshotGeneration = snapshotGeneration,
            ),
            owner = "persisted-node-owner",
            runMode = NodeProcess.MODE_SERVER,
            sessionId = "session-58",
            entryFile = "index.js",
        )
        val targetStore = NodeTargetStore(targetDirectory)
        targetStore.markRunning(target, nowMillis = System.currentTimeMillis())

        val activeGenerations = setOf(requireNotNull(targetStore.read().activeTarget()).identity.snapshotGeneration)
        val prepared = PreviewWorkspaceSnapshot.prepare(cache, project, emptyMap(), activeGenerations)

        assertTrue(generationRoot.isDirectory)
        assertTrue(snapshotGeneration in PreviewSnapshotCoordinator.activeGenerations())

        targetStore.clearRecoverable(target.generation)
        PreviewWorkspaceSnapshot.abandon(prepared.owner)
        PreviewWorkspaceSnapshot.prepare(cache, project, emptyMap(), emptySet())

        assertFalse(generationRoot.exists())
        assertFalse(snapshotGeneration in PreviewSnapshotCoordinator.activeGenerations())
    }

    @Test
    fun mainProcessRecoveryRetainsPhpOwnedSnapshotFromCoordinatorMemory() {
        val cache = Files.createTempDirectory("preview-php-recovery").toFile().apply { deleteOnExit() }
        val generation = 61L
        val generationRoot = cache.resolve("preview-workspaces/$generation")
        val runtimeRoot = generationRoot.resolve("project").apply { mkdirs() }
        PreviewSnapshotMetadataStore.write(
            generationRoot,
            PreviewSnapshotMetadata(generation, 1_000L, "project", "owned"),
        )
        val request = PreviewSnapshotCoordinator.register(cache, generation, runtimeRoot)
        val phpLease = requireNotNull(PreviewSnapshotCoordinator.acquire(request, "php"))

        val result = PreviewSnapshotCoordinator.recover(
            cacheDir = cache,
            activeGenerations = PreviewSnapshotCoordinator.activeGenerations(),
        )

        assertTrue(result.retainedGenerations.contains(generation))
        assertTrue(runtimeRoot.isDirectory)
        PreviewSnapshotCoordinator.release(phpLease)
    }
}
