package com.zfsn.visiodroidstudio.mcp

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.security.MessageDigest
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class McpProjectWorkspaceTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun rejectsPathsOutsideAuthorizedProject() {
        val project = temp.newFolder("project")
        val workspace = McpProjectWorkspace(project)

        assertThrows(McpWorkspaceException::class.java) {
            workspace.readFile("../secret.txt")
        }
        workspace.writeFile(File(project, "absolute.txt").absolutePath, "inside", null)
        assertEquals("inside", File(project, "absolute.txt").readText())
        val windowsAbsolute = assertThrows(McpWorkspaceException::class.java) {
            workspace.readFile("C:\\outside.txt")
        }
        assertEquals("path_outside_project", windowsAbsolute.code)
        assertFalse(windowsAbsolute.message.orEmpty().contains(project.absolutePath))
        val unc = assertThrows(McpWorkspaceException::class.java) {
            workspace.readFile("\\\\server\\share\\secret.txt")
        }
        assertEquals("path_outside_project", unc.code)
    }

    @Test
    fun deletesAuthorizedFilesAndExplicitlyRecursiveDirectories() {
        val project = temp.newFolder("delete-project")
        File(project, "src/nested").mkdirs()
        File(project, "src/nested/file.txt").writeText("delete")
        val workspace = McpProjectWorkspace(project)

        val version = workspace.readFile("src/nested/file.txt").version
        assertEquals("file", workspace.deletePath("${File(project, "src/nested/file.txt").absolutePath}", false, version).type)
        assertThrows(McpWorkspaceException::class.java) { workspace.deletePath("src", false, null) }
        assertEquals(2, workspace.deletePath(File(project, "src").absolutePath, true, null).deletedEntries)
        assertFalse(File(project, "src").exists())
    }

    @Test
    fun refusesDeletingProjectRootAndPathsOutsideProject() {
        val project = temp.newFolder("delete-root-project")
        val outside = File(temp.root, "outside.txt").apply { writeText("keep") }
        val workspace = McpProjectWorkspace(project)

        assertEquals("project_root", assertThrows(McpWorkspaceException::class.java) {
            workspace.deletePath(project.absolutePath, true, null)
        }.code)
        assertEquals("path_outside_project", assertThrows(McpWorkspaceException::class.java) {
            workspace.deletePath(outside.absolutePath, false, null)
        }.code)
        assertTrue(outside.exists())
    }

    @Test
    fun deleteRejectsParentChangedToSymbolicLinkBeforeRemoval() {
        val project = temp.newFolder("delete-race-project")
        val outside = temp.newFolder("delete-race-outside")
        val sourceDirectory = File(project, "src").apply { mkdir() }
        File(sourceDirectory, "target.txt").writeText("inside")
        File(outside, "target.txt").writeText("outside")
        lateinit var workspace: McpProjectWorkspace
        workspace = McpProjectWorkspace(project, operationHook = McpWorkspaceOperationHook { stage, path ->
            if (stage == McpWorkspaceOperationStage.BEFORE_DELETE && path == "src/target.txt") {
                Files.move(sourceDirectory.toPath(), File(project, "src-original").toPath())
                Files.createSymbolicLink(sourceDirectory.toPath(), outside.toPath())
            }
        })
        val version = workspace.readFile("src/target.txt").version

        assertEquals("symbolic_link", assertThrows(McpWorkspaceException::class.java) {
            workspace.deletePath("src/target.txt", false, version)
        }.code)
        assertEquals("inside", File(project, "src-original/target.txt").readText())
        assertEquals("outside", File(outside, "target.txt").readText())
    }

    @Test
    fun deleteRequiresCurrentVersionAndRejectsExcludedDirectory() {
        val project = temp.newFolder("delete-policy-project")
        File(project, "target.txt").writeText("keep")
        File(project, "build/output").apply { parentFile.mkdirs(); writeText("keep") }
        val workspace = McpProjectWorkspace(project)

        assertEquals("version_conflict", assertThrows(McpWorkspaceException::class.java) {
            workspace.deletePath("target.txt", false, "stale")
        }.code)
        assertEquals("invalid_request", assertThrows(McpWorkspaceException::class.java) {
            workspace.deletePath("build", true, null)
        }.code)
        assertTrue(File(project, "target.txt").exists())
        assertTrue(File(project, "build/output").exists())
    }

    @Test
    fun rejectsActualIntermediateDirectorySymbolicLink() {
        val project = temp.newFolder("symlink-project")
        val outside = temp.newFolder("outside")
        File(outside, "secret.txt").writeText("outside")
        Files.createSymbolicLink(File(project, "linked").toPath(), outside.toPath())

        val error = assertThrows(McpWorkspaceException::class.java) {
            McpProjectWorkspace(project).readFile("linked/secret.txt")
        }

        assertEquals("symbolic_link", error.code)
    }

    @Test
    fun writeRejectsParentChangedToSymbolicLinkImmediatelyBeforeMove() {
        val project = temp.newFolder("write-race-project")
        val outside = temp.newFolder("write-race-outside")
        val sourceDirectory = File(project, "src").apply { mkdir() }
        val target = File(sourceDirectory, "target.txt").apply { writeText("inside") }
        File(outside, "target.txt").writeText("outside")
        lateinit var workspace: McpProjectWorkspace
        workspace = McpProjectWorkspace(project, operationHook = McpWorkspaceOperationHook { stage, path ->
            if (stage == McpWorkspaceOperationStage.BEFORE_WRITE_MOVE && path == "src/target.txt") {
                Files.move(sourceDirectory.toPath(), File(project, "src-original").toPath())
                Files.createSymbolicLink(sourceDirectory.toPath(), outside.toPath())
            }
        })
        val version = workspace.readFile("src/target.txt").version

        val error = assertThrows(McpWorkspaceException::class.java) {
            workspace.writeFile("src/target.txt", "changed", version)
        }

        assertEquals("symbolic_link", error.code)
        assertEquals("outside", File(outside, "target.txt").readText())
        assertEquals("inside", File(project, "src-original/target.txt").readText())
    }

    @Test
    fun writeRejectsParentDirectoryIdentityReplacement() {
        val project = temp.newFolder("identity-project")
        val sourceDirectory = File(project, "src").apply { mkdir() }
        File(sourceDirectory, "target.txt").writeText("inside")
        lateinit var workspace: McpProjectWorkspace
        workspace = McpProjectWorkspace(project, operationHook = McpWorkspaceOperationHook { stage, path ->
            if (stage == McpWorkspaceOperationStage.BEFORE_WRITE_MOVE && path == "src/target.txt") {
                Files.move(sourceDirectory.toPath(), File(project, "src-original").toPath())
                File(project, "src").mkdir()
                File(project, "src/target.txt").writeText("replacement")
            }
        })
        val version = workspace.readFile("src/target.txt").version

        val error = assertThrows(McpWorkspaceException::class.java) {
            workspace.writeFile("src/target.txt", "changed", version)
        }

        assertEquals("path_changed", error.code)
        assertEquals("replacement", File(project, "src/target.txt").readText())
        assertEquals("inside", File(project, "src-original/target.txt").readText())
    }

    @Test
    fun writeCleansTemporaryFileWhenFileKeysAreUnavailable() {
        val project = temp.newFolder("no-file-key-project")
        val workspace = McpProjectWorkspace(
            project,
            operationHook = McpWorkspaceOperationHook { stage, _ ->
                if (stage == McpWorkspaceOperationStage.BEFORE_WRITE_MOVE) throw java.io.IOException("stop before move")
            },
            identityKeyProvider = McpFileIdentityKeyProvider { _, _ -> null }
        )

        assertThrows(java.io.IOException::class.java) {
            workspace.writeFile("target.txt", "content", null)
        }

        assertTrue(project.listFiles().orEmpty().none { it.name.startsWith(".vds-mcp-") })
    }

    @Test
    fun readRejectsParentChangedToSymbolicLinkAfterBytesAreRead() {
        val project = temp.newFolder("read-race-project")
        val outside = temp.newFolder("read-race-outside")
        val sourceDirectory = File(project, "src").apply { mkdir() }
        File(sourceDirectory, "secret.txt").writeText("inside")
        File(outside, "secret.txt").writeText("outside-secret")
        val workspace = McpProjectWorkspace(project, operationHook = McpWorkspaceOperationHook { stage, path ->
            if (stage == McpWorkspaceOperationStage.AFTER_READ && path == "src/secret.txt") {
                Files.move(sourceDirectory.toPath(), File(project, "src-original").toPath())
                Files.createSymbolicLink(sourceDirectory.toPath(), outside.toPath())
            }
        })

        val error = assertThrows(McpWorkspaceException::class.java) { workspace.readFile("src/secret.txt") }

        assertEquals("symbolic_link", error.code)
        assertFalse(error.message.orEmpty().contains("outside-secret"))
    }

    @Test
    fun aggregateReadsPropagatePathIntegrityFailures() {
        listOf("search", "multi", "ranges").forEach { operation ->
            val project = temp.newFolder("aggregate-read-$operation")
            val outside = temp.newFolder("aggregate-outside-$operation")
            val sourceDirectory = File(project, "src").apply { mkdir() }
            File(sourceDirectory, "target.txt").writeText("inside needle")
            File(outside, "target.txt").writeText("outside needle")
            var swapped = false
            val workspace = McpProjectWorkspace(project, operationHook = McpWorkspaceOperationHook { stage, path ->
                if (!swapped && stage == McpWorkspaceOperationStage.AFTER_READ && path == "src/target.txt") {
                    swapped = true
                    Files.move(sourceDirectory.toPath(), File(project, "src-original").toPath())
                    Files.createSymbolicLink(sourceDirectory.toPath(), outside.toPath())
                }
            })

            val error = assertThrows(McpWorkspaceException::class.java) {
                when (operation) {
                    "search" -> workspace.searchText("needle", "src")
                    "multi" -> workspace.readFiles(listOf("src/target.txt"))
                    else -> workspace.batchReadRanges(listOf(McpFileRangeRequest("src/target.txt", 1, 1)))
                }
            }

            assertEquals("symbolic_link", error.code)
        }
    }

    @Test
    fun fileKeyFallbackSupportsWritesCopiesAndBatchWhileDetectingDirectoryReplacement() {
        val project = temp.newFolder("fallback-project")
        File(project, "src").mkdir()
        File(project, "src/source.txt").writeText("before")
        val noKeys = McpFileIdentityKeyProvider { _, _ -> null }
        val workspace = McpProjectWorkspace(project, identityKeyProvider = noKeys)

        val sourceVersion = workspace.readFile("src/source.txt").version
        workspace.writeFile("src/source.txt", "after", sourceVersion)
        workspace.copyFile("src/source.txt", "src/copy.txt")
        workspace.batchPatch(listOf(
            McpBatchPatchItem("src/copy.txt", "after", "patched", workspace.readFile("src/copy.txt").version)
        ))

        assertEquals("after", File(project, "src/source.txt").readText())
        assertEquals("patched", File(project, "src/copy.txt").readText())

        val sourceDirectory = File(project, "src")
        val attacked = McpProjectWorkspace(
            project,
            identityKeyProvider = noKeys,
            operationHook = McpWorkspaceOperationHook { stage, path ->
                if (stage == McpWorkspaceOperationStage.BEFORE_WRITE_MOVE && path == "src/source.txt") {
                    Files.move(sourceDirectory.toPath(), File(project, "src-original").toPath())
                    File(project, "src").mkdir()
                    File(project, "src/source.txt").writeText("replacement")
                }
            }
        )
        val error = assertThrows(McpWorkspaceException::class.java) {
            attacked.writeFile("src/source.txt", "blocked", attacked.readFile("src/source.txt").version)
        }
        assertEquals("path_changed", error.code)
    }

    @Test
    fun moveRejectsTargetReplacedAfterAtomicMove() {
        val project = temp.newFolder("after-move-project")
        File(project, "source.txt").writeText("trusted")
        val workspace = McpProjectWorkspace(project, operationHook = McpWorkspaceOperationHook { stage, path ->
            if (stage == McpWorkspaceOperationStage.AFTER_MOVE && path == "target.txt") {
                Files.move(File(project, "target.txt").toPath(), File(project, "moved-original.txt").toPath())
                File(project, "target.txt").writeText("replacement")
            }
        })

        val error = assertThrows(McpWorkspaceException::class.java) {
            workspace.movePath("source.txt", "target.txt")
        }

        assertEquals("path_changed", error.code)
        assertEquals("replacement", File(project, "target.txt").readText())
    }

    @Test
    fun directoryCreationRejectsParentChangedToOutsideSymlinkBeforeMkdir() {
        val project = temp.newFolder("mkdir-race-project")
        val outside = temp.newFolder("mkdir-race-outside")
        val sourceDirectory = File(project, "src").apply { mkdir() }
        val workspace = McpProjectWorkspace(project, operationHook = McpWorkspaceOperationHook { stage, path ->
            if (stage == McpWorkspaceOperationStage.BEFORE_DIRECTORY_CREATE && path == "src/nested") {
                Files.move(sourceDirectory.toPath(), File(project, "src-original").toPath())
                Files.createSymbolicLink(sourceDirectory.toPath(), outside.toPath())
            }
        })

        val error = assertThrows(McpWorkspaceException::class.java) {
            workspace.createDirectory("src/nested/child")
        }

        assertEquals("symbolic_link", error.code)
        assertFalse(File(outside, "nested").exists())
    }

    @Test
    fun rejectsSymbolicLinkAsAuthorizedWorkspaceRoot() {
        val actualProject = temp.newFolder("actual-project")
        val linkedProject = File(temp.root, "linked-project")
        Files.createSymbolicLink(linkedProject.toPath(), actualProject.toPath())

        val error = assertThrows(McpWorkspaceException::class.java) {
            McpProjectWorkspace(linkedProject)
        }

        assertEquals("symbolic_link", error.code)
        assertFalse(error.message.orEmpty().contains(actualProject.absolutePath))
    }

    @Test
    fun readsTextWithVersionAndRejectsBinaryContent() {
        val project = temp.newFolder("project")
        File(project, "src/main.kt").apply {
            parentFile.mkdirs()
            writeText("fun main() = Unit")
        }
        File(project, "asset.bin").writeBytes(byteArrayOf(1, 0, 2))
        val workspace = McpProjectWorkspace(project)

        val result = workspace.readFile("src/main.kt")

        assertEquals("fun main() = Unit", result.content)
        assertEquals(64, result.version.length)
        assertThrows(McpWorkspaceException::class.java) {
            workspace.readFile("asset.bin")
        }
    }

    @Test
    fun reportsStableCodesForFileAndScanByteBudgets() {
        val project = temp.newFolder("budget-project")
        File(project, "large.txt").writeText("12345")
        File(project, "copy.bin").writeBytes(ByteArray(5))
        val workspace = McpProjectWorkspace(project, maxFileBytes = 4, maxScanBytes = 4)

        val fileError = assertThrows(McpWorkspaceException::class.java) {
            workspace.readFile("large.txt")
        }
        val scanError = assertThrows(McpWorkspaceException::class.java) {
            workspace.copyFile("copy.bin", "copy-result.bin")
        }

        assertEquals("file_too_large", fileError.code)
        assertEquals("scan_budget_exceeded", scanError.code)
    }

    @Test
    fun listsAndSearchesBoundedProjectTextFiles() {
        val project = temp.newFolder("project")
        File(project, "src/Main.kt").apply {
            parentFile.mkdirs()
            writeText("class MainController")
        }
        File(project, ".git/config").apply {
            parentFile.mkdirs()
            writeText("MainController secret")
        }
        val workspace = McpProjectWorkspace(project)

        val files = workspace.listFiles()
        val matches = workspace.searchText("MainController")

        assertTrue(files.entries.any { it.path == "src/Main.kt" })
        assertFalse(files.entries.any { it.path.startsWith(".git") })
        assertEquals(listOf("src/Main.kt"), matches.matches.map { it.path })
    }

    @Test
    fun listFilesHonorsDepthAndResultLimit() {
        val project = temp.newFolder("project")
        File(project, "root.txt").writeText("root")
        File(project, "src/one.txt").apply { parentFile.mkdirs(); writeText("one") }
        File(project, "src/deep/two.txt").apply { parentFile.mkdirs(); writeText("two") }
        val workspace = McpProjectWorkspace(project)

        val result = workspace.listFiles(maxDepth = 1, maxResults = 1)

        assertEquals(listOf("root.txt"), result.entries.map { it.path })
        assertTrue(result.truncated)
    }

    @Test
    fun readFileReturnsRequestedLineRangeAndMetadata() {
        val project = temp.newFolder("project")
        File(project, "lines.txt").writeText("one\ntwo\nthree\nfour")
        val workspace = McpProjectWorkspace(project)

        val result = workspace.readFile("lines.txt", startLine = 2, endLine = 3)

        assertEquals("two\nthree", result.content)
        assertEquals(18, result.size)
        assertTrue(result.truncated)
    }

    @Test
    fun searchHonorsGlobResultLimitAndByteBudget() {
        val project = temp.newFolder("project")
        File(project, "a.kt").writeText("needle\nneedle")
        File(project, "b.txt").writeText("needle")
        val workspace = McpProjectWorkspace(project, maxScanBytes = 13)

        val result = workspace.searchText("needle", glob = "*.kt", maxResults = 1)

        assertEquals(listOf("a.kt"), result.matches.map { it.path }.distinct())
        assertEquals(1, result.matches.size)
        assertTrue(result.truncated)
    }

    @Test
    fun writeRequiresCurrentVersionAndReportsNewVersion() {
        val project = temp.newFolder("project")
        File(project, "README.md").writeText("before")
        val workspace = McpProjectWorkspace(project)
        val current = workspace.readFile("README.md")

        assertThrows(McpConflictException::class.java) {
            workspace.writeFile("README.md", "stale", "wrong-version")
        }

        val write = workspace.writeFile("README.md", "after", current.version)

        assertEquals("after", File(project, "README.md").readText())
        assertEquals(workspace.readFile("README.md").version, write.version)
    }

    @Test
    fun concurrentWritesWithSameVersionAllowOnlyOneUpdate() {
        val project = temp.newFolder("project")
        File(project, "README.md").writeText("before")
        val workspace = McpProjectWorkspace(project)
        val version = workspace.readFile("README.md").version
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)

        val results = listOf("first", "second").map { content ->
            executor.submit<Boolean> {
                ready.countDown()
                start.await()
                runCatching { workspace.writeFile("README.md", content, version) }.isSuccess
            }
        }
        ready.await()
        start.countDown()

        assertEquals(1, results.count { it.get() })
        executor.shutdownNow()
    }

    @Test
    fun searchStopsAtFileBudgetWhenQueryHasNoMatches() {
        val project = temp.newFolder("project")
        repeat(10) { File(project, "file-$it.txt").writeText("content") }
        val workspace = McpProjectWorkspace(project, maxScanEntries = 3)

        val result = workspace.searchText("missing")

        assertTrue(result.truncated)
    }

    @Test
    fun emptyDirectoriesConsumeScanBudget() {
        val project = temp.newFolder("project")
        var directory = project
        repeat(6) { index ->
            directory = File(directory, "empty-$index").apply { mkdir() }
        }
        File(directory, "after-budget.txt").writeText("needle")
        val workspace = McpProjectWorkspace(project, maxScanEntries = 3)

        val files = workspace.listFiles()
        val matches = workspace.searchText("needle")

        assertTrue(files.truncated)
        assertTrue(files.entries.isEmpty())
        assertTrue(matches.truncated)
        assertTrue(matches.matches.isEmpty())
    }

    @Test
    fun createsDirectoryAndRenamesFileWithinProject() {
        val project = temp.newFolder("project")
        File(project, "old.txt").writeText("content")
        val workspace = McpProjectWorkspace(project)

        workspace.createDirectory("src/generated")
        workspace.rename("old.txt", "src/generated/new.txt")

        assertTrue(File(project, "src/generated").isDirectory)
        assertEquals("content", File(project, "src/generated/new.txt").readText())
        assertFalse(File(project, "old.txt").exists())
    }

    @Test
    fun replaceTextRequiresCurrentVersionAndReportsCount() {
        val project = temp.newFolder("project")
        File(project, "main.kt").writeText("hello hello")
        val workspace = McpProjectWorkspace(project)
        val version = workspace.readFile("main.kt").version

        val result = workspace.replaceText("main.kt", "hello", "world", version)

        assertEquals(2, result.replacements)
        assertEquals("world world", File(project, "main.kt").readText())
    }

    @Test
    fun reportsFileInfoAndAppliesVersionedPatch() {
        val project = temp.newFolder("project")
        File(project, "main.kt").writeText("before\nkeep")
        val workspace = McpProjectWorkspace(project)
        val current = workspace.readFile("main.kt")

        val info = workspace.fileInfo("main.kt")
        val patched = workspace.applyPatch("main.kt", "before", "after", current.version)

        assertEquals("main.kt", info.path)
        assertEquals("file", info.type)
        assertEquals("after\nkeep", File(project, "main.kt").readText())
        assertEquals(workspace.readFile("main.kt").version, patched.version)
    }

    @Test
    fun diagnosticsReportMissingProjectConfiguration() {
        val project = temp.newFolder("project")
        val diagnostics = McpProjectWorkspace(project).projectDiagnostics()

        assertTrue(diagnostics.any { it.code == "missing_project_config" })
    }

    @Test
    fun moveRejectsExistingDestinationAndSymbolicLinkPaths() {
        val project = temp.newFolder("project")
        File(project, "source.txt").writeText("source")
        File(project, "destination.txt").writeText("destination")
        val workspace = McpProjectWorkspace(project)

        assertThrows(McpWorkspaceException::class.java) {
            workspace.movePath("source.txt", "destination.txt")
        }

        val linked = File(project, "linked.txt").toPath()
        java.nio.file.Files.createSymbolicLink(linked, File(project, "source.txt").toPath())
        assertThrows(McpWorkspaceException::class.java) {
            workspace.readFile("linked.txt")
        }
        assertFalse(workspace.listFiles().entries.any { it.path == "linked.txt" })
    }

    @Test
    fun patchRejectsStaleVersionAndMissingContext() {
        val project = temp.newFolder("project")
        File(project, "main.kt").writeText("current")
        val workspace = McpProjectWorkspace(project)
        val version = workspace.readFile("main.kt").version

        assertThrows(McpConflictException::class.java) {
            workspace.applyPatch("main.kt", "current", "updated", "stale")
        }
        assertThrows(McpWorkspaceException::class.java) {
            workspace.applyPatch("main.kt", "missing", "updated", version)
        }
        assertEquals("current", File(project, "main.kt").readText())
    }

    @Test
    fun readOnlyToolsHonorBoundsAndReturnDeterministicResults() {
        val project = temp.newFolder("project")
        File(project, "src/a.txt").apply { parentFile.mkdirs(); writeText("one two\nthree") }
        File(project, "src/b.kt").writeText("class Example")
        File(project, "build/hidden.txt").apply { parentFile.mkdirs(); writeText("hidden") }
        File(project, "settings.gradle.kts").writeText("rootProject.name = \"sample\"")
        val workspace = McpProjectWorkspace(project)

        assertEquals(listOf("src/a.txt", "src/b.kt"), workspace.listDirectory("src").entries.map { it.path })
        assertEquals(listOf("src/a.txt", "src/b.kt"), workspace.searchPaths("src/*").matches)
        assertEquals(listOf("src/a.txt", "src/b.kt"), workspace.readFiles(listOf("src/a.txt", "src/b.kt")).files.map { it.path })
        assertEquals("SHA-256", workspace.fileHash("src/a.txt").algorithm)
        assertEquals(3, workspace.textStats("src/a.txt").words)
        assertTrue(workspace.directoryTree(maxDepth = 2).tree.contains("src/"))
        assertEquals("sample", workspace.projectConfigSummary().projectName)

        assertThrows(McpWorkspaceException::class.java) {
            workspace.readFiles((1..21).map { "src/$it.txt" })
        }
        assertThrows(McpWorkspaceException::class.java) {
            workspace.directoryTree(maxResults = 0)
        }
    }

    @Test
    fun exactResultLimitsAreNotTruncatedUntilAnotherQualifiedItemExists() {
        val project = temp.newFolder("project")
        File(project, "only.txt").writeText("needle")
        File(project, "ignored.bin").writeText("other")
        val workspace = McpProjectWorkspace(project)

        assertFalse(workspace.listFiles(maxResults = 2).truncated)
        assertFalse(workspace.searchPaths("*.txt", maxResults = 1).truncated)
        assertFalse(workspace.searchText("needle", maxResults = 1).truncated)
        assertFalse(workspace.directoryTree(maxResults = 2).truncated)

        File(project, "second.txt").writeText("needle")

        assertTrue(workspace.listFiles(maxResults = 2).truncated)
        assertTrue(workspace.searchPaths("*.txt", maxResults = 1).truncated)
        assertTrue(workspace.searchText("needle", maxResults = 1).truncated)
        assertTrue(workspace.directoryTree(maxResults = 2).truncated)
    }

    @Test
    fun directoryTreeUsesDepthFirstParentChildOrder() {
        val project = temp.newFolder("project")
        File(project, "a/child.txt").apply { parentFile.mkdirs(); writeText("child") }
        File(project, "b.txt").writeText("sibling")

        val lines = McpProjectWorkspace(project).directoryTree().tree.lines()

        assertEquals(listOf("a/", "  child.txt", "b.txt"), lines)
    }

    @Test
    fun readFilesContinuesAfterItemErrorsAndReportsBudgetState() {
        val project = temp.newFolder("project")
        File(project, "one.txt").writeText("one")
        File(project, "two.txt").writeText("two")

        val result = McpProjectWorkspace(project).readFiles(listOf("one.txt", "missing.txt", "two.txt"))

        assertEquals(listOf(true, false, true), result.files.map { it.success })
        assertTrue(result.files[1].error?.contains("不存在") == true)
        assertEquals(6L, result.totalBytes)
        assertFalse(result.truncated)
        assertEquals(2L * 1024L * 1024L, result.budgetBytes)
        assertEquals(result.budgetBytes - result.totalBytes, result.remainingBytes)
    }

    @Test
    fun readFilesStopsAtActualByteBudgetAndMarksRemainingItems() {
        val project = temp.newFolder("project")
        File(project, "large.txt").writeBytes(ByteArray(1024 * 1024) { 'a'.code.toByte() })
        File(project, "small.txt").writeText("small")
        val workspace = McpProjectWorkspace(project, maxFileBytes = 2L * 1024L * 1024L)

        val result = workspace.readFiles(listOf("large.txt", "large.txt", "small.txt"))

        assertEquals(2L * 1024L * 1024L, result.totalBytes)
        assertTrue(result.truncated)
        assertEquals(listOf(true, true, false), result.files.map { it.success })
        assertTrue(result.files.last().error?.contains("预算") == true)
        assertEquals(0L, result.remainingBytes)
    }

    @Test
    fun readFilesContinuesWhenOneFileExceedsPerFileLimit() {
        val project = temp.newFolder("project")
        File(project, "large.txt").writeBytes(ByteArray(1024 * 1024 + 1) { 'a'.code.toByte() })
        File(project, "small.txt").writeText("small")

        val result = McpProjectWorkspace(project).readFiles(listOf("large.txt", "small.txt"))

        assertEquals(listOf(false, true), result.files.map { it.success })
        assertTrue(result.files.first().error?.contains("1 MiB") == true)
        assertEquals(5L, result.totalBytes)
        assertFalse(result.truncated)
    }

    @Test
    fun fileHashStreamsSha256AndRejectsFilesOverSixteenMiB() {
        val project = temp.newFolder("project")
        val content = "streamed hash"
        File(project, "data.txt").writeText(content)
        File(project, "large.bin").outputStream().use { output ->
            val block = ByteArray(1024 * 1024)
            repeat(17) { output.write(block) }
        }
        val workspace = McpProjectWorkspace(project)
        val expected = MessageDigest.getInstance("SHA-256").digest(content.toByteArray())
            .joinToString("") { "%02x".format(it) }

        val hash = workspace.fileHash("data.txt")
        assertEquals(expected, hash.hash)
        assertEquals(content.toByteArray().size.toLong(), hash.size)
        assertThrows(McpWorkspaceException::class.java) { workspace.fileHash("large.bin") }
    }

    @Test
    fun projectSummarySafelyClassifiesProjectAndSkipsSymlinkCandidates() {
        val project = temp.newFolder("project")
        File(project, "settings.gradle.kts").writeText("rootProject.name = \"sample\"")
        File(project, "app/src/main/AndroidManifest.xml").apply { parentFile.mkdirs(); writeText("<manifest />") }
        val outside = temp.newFile("outside-package.json").apply { writeText("{}") }
        java.nio.file.Files.createSymbolicLink(File(project, "package.json").toPath(), outside.toPath())

        val workspace = McpProjectWorkspace(project)
        val summary = workspace.projectConfigSummary()

        assertEquals("gradle-android", summary.projectType)
        assertEquals(listOf("settings.gradle.kts"), summary.configFiles)
        assertEquals(listOf("app/src/main/AndroidManifest.xml"), summary.entryPoints)
        assertTrue(workspace.projectDiagnostics().none { it.code == "missing_project_config" })
    }

    @Test
    fun developmentToolsCreateCopyAndRenderWithoutOverwriting() {
        val project = temp.newFolder("project")
        File(project, "source.txt").writeText("source")
        val workspace = McpProjectWorkspace(project)

        assertEquals(listOf("a/b", "c"), workspace.createDirectories(listOf("a/b", "c")))
        assertEquals("copies/source.txt", workspace.copyFile("source.txt", "copies/source.txt"))
        val rendered = workspace.writeTemplate(
            "generated.txt",
            "Hello {{name}} from {{place}}",
            mapOf("name" to "VDS", "place" to "MCP")
        )

        assertEquals("source", File(project, "copies/source.txt").readText())
        assertEquals("Hello VDS from MCP", File(project, rendered.path).readText())
        assertThrows(McpWorkspaceException::class.java) { workspace.copyFile("source.txt", "copies/source.txt") }
        assertThrows(McpWorkspaceException::class.java) {
            workspace.writeTemplate("missing.txt", "{{unknown}}", emptyMap())
        }
        assertThrows(McpWorkspaceException::class.java) {
            workspace.writeTemplate("invalid.txt", "{{bad-name}}", emptyMap())
        }
        assertThrows(McpWorkspaceException::class.java) {
            workspace.writeTemplate("unclosed.txt", "Hello {{name", mapOf("name" to "VDS"))
        }
    }

    @Test
    fun templateRegexesEscapeBothClosingBracesForAndroidIcu() {
        val source = File("src/main/kotlin/com/zfsn/visiodroidstudio/mcp/McpProjectWorkspace.kt").readText()

        assertTrue(source.contains("val TEMPLATE_PLACEHOLDER = Regex(\"\"\"\\{\\{([^{}]*)\\}\\}\"\"\")"))
        assertTrue(source.contains("val TEMPLATE_VARIABLE = Regex(\"\"\"\\{\\{([A-Za-z_][A-Za-z0-9_]{0,63})\\}\\}\"\"\")"))
    }

    @Test
    fun copyStreamsAtSixteenMiBLimitAndLeavesNoDestinationWhenOversized() {
        val project = temp.newFolder("project")
        File(project, "allowed.bin").writeBytes(ByteArray(16 * 1024 * 1024))
        File(project, "oversized.bin").writeBytes(ByteArray(16 * 1024 * 1024 + 1))
        val workspace = McpProjectWorkspace(project)

        assertEquals("allowed-copy.bin", workspace.copyFile("allowed.bin", "allowed-copy.bin"))
        assertEquals(16L * 1024L * 1024L, File(project, "allowed-copy.bin").length())
        assertThrows(McpWorkspaceException::class.java) {
            workspace.copyFile("oversized.bin", "oversized-copy.bin")
        }
        assertFalse(File(project, "oversized-copy.bin").exists())
    }

    @Test
    fun listDirectoryUsesBoundedScanAndTopResults() {
        val source = File("src/main/kotlin/com/zfsn/visiodroidstudio/mcp/McpProjectWorkspace.kt").readText()
            .substringAfter("fun listDirectory(")
            .substringBefore("fun searchPaths(")

        assertTrue(source.contains("maxScanEntries + 1"))
        assertTrue(source.contains("PriorityQueue"))
        assertFalse(source.contains(".toList()"))
    }

    @Test
    fun batchPatchPrevalidatesAllItemsBeforeAnyWrite() {
        val project = temp.newFolder("project")
        File(project, "one.txt").writeText("before one")
        File(project, "two.txt").writeText("before two")
        val workspace = McpProjectWorkspace(project)
        val oneVersion = workspace.readFile("one.txt").version

        assertThrows(McpConflictException::class.java) {
            workspace.batchPatch(
                listOf(
                    McpBatchPatchItem("one.txt", "before", "after", oneVersion),
                    McpBatchPatchItem("two.txt", "before", "after", "stale")
                )
            )
        }

        assertEquals("before one", File(project, "one.txt").readText())
        assertEquals("before two", File(project, "two.txt").readText())

        assertThrows(McpWorkspaceException::class.java) {
            workspace.batchPatch(
                listOf(
                    McpBatchPatchItem("one.txt", "before", "first", oneVersion),
                    McpBatchPatchItem("one.txt", "before", "second", oneVersion)
                )
            )
        }
        assertEquals("before one", File(project, "one.txt").readText())
    }

    @Test
    fun batchPatchRestoresEveryFileWhenSecondCommitFails() {
        val project = temp.newFolder("rollback-project")
        val one = File(project, "one.txt").apply { writeText("before one") }
        val two = File(project, "two.txt").apply { writeText("before two") }
        var failedSecondCommit = false
        val workspace = McpProjectWorkspace(
            project,
            moveStrategy = McpFileMoveStrategy { source, target, replaceExisting ->
                if (target.fileName.toString() == "two.txt" && source.fileName.toString().startsWith(".vds-mcp-batch-") && !failedSecondCommit) {
                    failedSecondCommit = true
                    throw java.io.IOException("injected commit failure")
                }
                val options = if (replaceExisting) {
                    arrayOf(StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                } else {
                    arrayOf(StandardCopyOption.ATOMIC_MOVE)
                }
                Files.move(source, target, *options)
            }
        )

        val error = assertThrows(McpWorkspaceException::class.java) {
            workspace.batchPatch(
                listOf(
                    McpBatchPatchItem("one.txt", "before", "after", workspace.readFile("one.txt").version),
                    McpBatchPatchItem("two.txt", "before", "after", workspace.readFile("two.txt").version)
                )
            )
        }

        assertEquals("batch_patch_failed", error.code)
        assertEquals("before one", one.readText())
        assertEquals("before two", two.readText())
        assertTrue(project.listFiles().orEmpty().none { it.name.startsWith(".vds-mcp-batch-") || it.name.startsWith(".vds-mcp-backup-") })
    }

    @Test
    fun batchPatchReportsRollbackFailureWithoutAbsolutePaths() {
        val project = temp.newFolder("rollback-failure-project")
        val one = File(project, "one.txt").apply { writeText("before one") }
        val two = File(project, "two.txt").apply { writeText("before two") }
        val workspace = McpProjectWorkspace(project, moveStrategy = McpFileMoveStrategy { source, target, replaceExisting ->
            when {
                target.fileName.toString() == "two.txt" && source.fileName.toString().startsWith(".vds-mcp-batch-") ->
                    throw java.io.IOException("commit failed at ${target.toAbsolutePath()}")
                target.fileName.toString() == "one.txt" && source.fileName.toString().startsWith(".vds-mcp-backup-") ->
                    throw java.io.IOException("restore failed at ${target.toAbsolutePath()}")
                else -> Files.move(source, target, *moveOptions(replaceExisting))
            }
        })

        val error = assertThrows(McpWorkspaceException::class.java) {
            workspace.batchPatch(listOf(
                McpBatchPatchItem("one.txt", "before", "after", workspace.readFile("one.txt").version),
                McpBatchPatchItem("two.txt", "before", "after", workspace.readFile("two.txt").version)
            ))
        }

        assertEquals("batch_patch_rollback_failed", error.code)
        assertTrue(error.message.orEmpty().contains("one.txt"))
        assertFalse(error.message.orEmpty().contains(project.absolutePath))
        assertEquals("after one", one.readText())
        assertEquals("before two", two.readText())
        assertTrue(project.listFiles().orEmpty().none { it.name.startsWith(".vds-mcp-batch-") || it.name.startsWith(".vds-mcp-backup-") })
    }

    @Test
    fun batchPatchReportsRollbackFailureWhenBackupDisappearsAfterFailedRestore() {
        val project = temp.newFolder("missing-backup-project")
        val one = File(project, "one.txt").apply { writeText("before one") }
        File(project, "two.txt").writeText("before two")
        var restoreAttempted = false
        val workspace = McpProjectWorkspace(project, moveStrategy = McpFileMoveStrategy { source, target, replaceExisting ->
            when {
                target.fileName.toString() == "two.txt" && source.fileName.toString().startsWith(".vds-mcp-batch-") ->
                    throw java.io.IOException("commit failed")
                target.fileName.toString() == "one.txt" && source.fileName.toString().startsWith(".vds-mcp-backup-") && !restoreAttempted -> {
                    restoreAttempted = true
                    Files.move(source, source.resolveSibling("unavailable-backup.tmp"))
                    throw java.io.IOException("restore failed")
                }
                else -> Files.move(source, target, *moveOptions(replaceExisting))
            }
        })

        val error = assertThrows(McpWorkspaceException::class.java) {
            workspace.batchPatch(listOf(
                McpBatchPatchItem("one.txt", "before", "after", workspace.readFile("one.txt").version),
                McpBatchPatchItem("two.txt", "before", "after", workspace.readFile("two.txt").version)
            ))
        }

        assertEquals("batch_patch_rollback_failed", error.code)
        assertTrue(error.message.orEmpty().contains("one.txt"))
        assertEquals("after one", one.readText())
    }

    @Test
    fun batchPatchCleansFirstPreparedFilesWhenSecondPreparationFails() {
        val project = temp.newFolder("prepare-failure-project")
        File(project, "one.txt").writeText("before one")
        File(project, "two.txt").writeText("before two")
        val workspace = McpProjectWorkspace(project, operationHook = McpWorkspaceOperationHook { stage, path ->
            if (stage == McpWorkspaceOperationStage.BEFORE_BATCH_PREPARE && path == "two.txt") {
                throw java.io.IOException("prepare failed")
            }
        })

        val error = assertThrows(McpWorkspaceException::class.java) {
            workspace.batchPatch(listOf(
                McpBatchPatchItem("one.txt", "before", "after", workspace.readFile("one.txt").version),
                McpBatchPatchItem("two.txt", "before", "after", workspace.readFile("two.txt").version)
            ))
        }

        assertEquals("batch_patch_failed", error.code)
        assertTrue(project.listFiles().orEmpty().none { it.name.startsWith(".vds-mcp-batch-") || it.name.startsWith(".vds-mcp-backup-") })
    }

    @Test
    fun batchPatchRejectsParentChangedToSymbolicLinkBeforeCommit() {
        val project = temp.newFolder("batch-race-project")
        val outside = temp.newFolder("batch-race-outside")
        val sourceDirectory = File(project, "src").apply { mkdir() }
        File(sourceDirectory, "one.txt").writeText("before")
        File(outside, "one.txt").writeText("outside")
        lateinit var workspace: McpProjectWorkspace
        workspace = McpProjectWorkspace(project, operationHook = McpWorkspaceOperationHook { stage, path ->
            if (stage == McpWorkspaceOperationStage.BEFORE_BATCH_COMMIT && path == "src/one.txt") {
                Files.move(sourceDirectory.toPath(), File(project, "src-original").toPath())
                Files.createSymbolicLink(sourceDirectory.toPath(), outside.toPath())
            }
        })

        val error = assertThrows(McpWorkspaceException::class.java) {
            workspace.batchPatch(listOf(
                McpBatchPatchItem("src/one.txt", "before", "after", workspace.readFile("src/one.txt").version)
            ))
        }

        assertEquals("batch_patch_failed", error.code)
        assertEquals("outside", File(outside, "one.txt").readText())
        assertEquals("before", File(project, "src-original/one.txt").readText())
    }

    @Test
    fun batchPatchRefusesRollbackThroughParentChangedToOutsideSymlink() {
        val project = temp.newFolder("rollback-symlink-project")
        val outside = temp.newFolder("rollback-symlink-outside")
        val sourceDirectory = File(project, "src").apply { mkdir() }
        File(sourceDirectory, "one.txt").writeText("before one")
        File(project, "two.txt").writeText("before two")
        File(outside, "one.txt").writeText("outside bait")
        var swapped = false
        val workspace = McpProjectWorkspace(
            project,
            moveStrategy = McpFileMoveStrategy { source, target, replaceExisting ->
                if (target.fileName.toString() == "two.txt" && source.fileName.toString().startsWith(".vds-mcp-batch-")) {
                    throw java.io.IOException("second commit failed")
                }
                Files.move(source, target, *moveOptions(replaceExisting))
            },
            operationHook = McpWorkspaceOperationHook { stage, path ->
                if (!swapped && stage == McpWorkspaceOperationStage.BEFORE_BATCH_COMMIT && path == "two.txt") {
                    swapped = true
                    Files.move(sourceDirectory.toPath(), File(project, "src-original").toPath())
                    Files.createSymbolicLink(sourceDirectory.toPath(), outside.toPath())
                }
            }
        )

        val error = assertThrows(McpWorkspaceException::class.java) {
            workspace.batchPatch(listOf(
                McpBatchPatchItem("src/one.txt", "before", "after", workspace.readFile("src/one.txt").version),
                McpBatchPatchItem("two.txt", "before", "after", workspace.readFile("two.txt").version)
            ))
        }

        assertEquals("batch_patch_rollback_failed", error.code)
        assertTrue(error.message.orEmpty().contains("src/one.txt"))
        assertFalse(error.message.orEmpty().contains(project.absolutePath))
        assertFalse(error.message.orEmpty().contains(outside.absolutePath))
        assertEquals("outside bait", File(outside, "one.txt").readText())
    }

    @Test
    fun batchPatchPropagatesCancellationAndCleansPreparedFiles() {
        val project = temp.newFolder("cancel-batch-project")
        File(project, "one.txt").writeText("before")
        val workspace = McpProjectWorkspace(project, operationHook = McpWorkspaceOperationHook { stage, _ ->
            if (stage == McpWorkspaceOperationStage.BEFORE_BATCH_COMMIT) throw CancellationException("cancel")
        })

        assertThrows(CancellationException::class.java) {
            workspace.batchPatch(listOf(
                McpBatchPatchItem("one.txt", "before", "after", workspace.readFile("one.txt").version)
            ))
        }
        assertTrue(project.listFiles().orEmpty().none {
            it.name.startsWith(".vds-mcp-batch-") || it.name.startsWith(".vds-mcp-backup-")
        })
    }

    @Test
    fun batchPatchTreatsPostMoveTargetReplacementAsRollbackFailure() {
        val project = temp.newFolder("batch-after-move-project")
        File(project, "one.txt").writeText("before")
        var replaced = false
        val workspace = McpProjectWorkspace(project, operationHook = McpWorkspaceOperationHook { stage, path ->
            if (!replaced && stage == McpWorkspaceOperationStage.AFTER_MOVE && path == "one.txt") {
                replaced = true
                Files.move(File(project, "one.txt").toPath(), File(project, "committed-original.txt").toPath())
                File(project, "one.txt").writeText("replacement")
            }
        })

        val error = assertThrows(McpWorkspaceException::class.java) {
            workspace.batchPatch(listOf(
                McpBatchPatchItem("one.txt", "before", "after", workspace.readFile("one.txt").version)
            ))
        }

        assertEquals("batch_patch_rollback_failed", error.code)
        assertTrue(error.message.orEmpty().contains("one.txt"))
        assertEquals("replacement", File(project, "one.txt").readText())
    }

    private fun moveOptions(replaceExisting: Boolean): Array<StandardCopyOption> = if (replaceExisting) {
        arrayOf(StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    } else {
        arrayOf(StandardCopyOption.ATOMIC_MOVE)
    }

    @Test
    fun headTailAvoidsDuplicateLinesAndRejectsSymbolLinks() {
        val project = temp.newFolder("project")
        File(project, "lines.txt").writeText((1..5).joinToString("\n") { "line$it" })
        val workspace = McpProjectWorkspace(project)

        val result = workspace.readFileHeadTail("lines.txt", headLines = 3, tailLines = 3)

        assertEquals((1..5).map { "line$it" }, result.lines)
        assertEquals(workspace.readFile("lines.txt").version, result.version)
        assertFalse(result.truncated)
        assertThrows(McpWorkspaceException::class.java) {
            workspace.readFileHeadTail("lines.txt", headLines = 0, tailLines = 1)
        }
        val linked = File(project, "linked.txt").toPath()
        java.nio.file.Files.createSymbolicLink(linked, File(project, "lines.txt").toPath())
        assertThrows(McpWorkspaceException::class.java) { workspace.fileHash("linked.txt") }
    }

    @Test
    fun newReadToolsReuseRangesBudgetsExclusionsAndCanonicalPathRules() {
        val project = temp.newFolder("project")
        File(project, "src/Main.kt").apply {
            parentFile.mkdirs()
            writeText("class Main\nfun run() = Unit\nval value = 1")
            setLastModified(2_000)
        }
        File(project, "src/Other.kt").apply {
            writeText("class Other\nval value = 2")
            setLastModified(1_000)
        }
        File(project, "build/Hidden.kt").apply { parentFile.mkdirs(); writeText("class Hidden") }
        val workspace = McpProjectWorkspace(project)

        val range = workspace.readFileRange("src/Main.kt", 2, 3)
        assertEquals("fun run() = Unit\nval value = 1", range.content)
        assertEquals(workspace.readFile("src/Main.kt").version, range.version)
        assertTrue(workspace.compareFiles("src/Main.kt", "src/Other.kt").different)
        assertEquals(listOf("src/Main.kt"), workspace.listRecentFiles("src", sinceEpochMillis = 1_500).entries.map { it.path })
        assertEquals(listOf("src/Main.kt"), workspace.searchDefinitions("Main", "src").matches.map { it.path })

        val batch = workspace.batchReadRanges(
            listOf(
                McpFileRangeRequest("src/Main.kt", 1, 1),
                McpFileRangeRequest("../outside.kt", 1, 1)
            )
        )
        assertEquals(listOf(true, false), batch.ranges.map { it.success })
        assertThrows(McpWorkspaceException::class.java) { workspace.listRecentFiles("build", 0) }
        assertThrows(McpWorkspaceException::class.java) { workspace.readFileRange("src/Main.kt", 0, 1) }
    }

    @Test
    fun jsonToolsRequireJsonAndVersionedAtomicWrites() {
        val project = temp.newFolder("project")
        File(project, "config.json").writeText("{\"enabled\":true}")
        File(project, "invalid.json").writeText("not-json")
        val workspace = McpProjectWorkspace(project)

        val read = workspace.readJson("config.json")
        assertEquals(JsonPrimitive(true), (read.value as JsonObject)["enabled"])
        assertThrows(McpWorkspaceException::class.java) { workspace.readJson("invalid.json") }
        assertThrows(McpConflictException::class.java) {
            workspace.writeJson("config.json", JsonObject(mapOf("enabled" to JsonPrimitive(false))), "stale")
        }

        val written = workspace.writeJson(
            "config.json",
            JsonObject(mapOf("enabled" to JsonPrimitive(false))),
            read.version
        )
        assertEquals(written.version, workspace.readFile("config.json").version)
        assertEquals(JsonPrimitive(false), workspace.readJson("config.json").value.jsonObject["enabled"])
    }

    @Test
    fun dependencySummaryIsBoundedAndSkipsExcludedFiles() {
        val project = temp.newFolder("project")
        File(project, "build.gradle.kts").writeText("dependencies { implementation(\"io.ktor:ktor-server-cio:3.0.0\") }")
        File(project, "package.json").writeText("{\"dependencies\":{\"react\":\"19.0.0\"}}")
        File(project, "build/package.json").apply { parentFile.mkdirs(); writeText("{\"dependencies\":{\"hidden\":\"1\"}}") }

        val summary = McpProjectWorkspace(project).projectDependencySummary()

        assertEquals(listOf("build.gradle.kts", "package.json"), summary.files)
        assertTrue(summary.dependencies.any { it.contains("ktor-server-cio") })
        assertTrue(summary.dependencies.any { it.contains("react") })
        assertFalse(summary.dependencies.any { it.contains("hidden") })
    }
}
