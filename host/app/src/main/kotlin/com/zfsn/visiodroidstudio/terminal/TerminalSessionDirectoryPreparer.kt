package com.zfsn.visiodroidstudio.terminal

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

class TerminalSessionDirectoryPreparer(private val paths: TerminalPaths) {
    fun prepare(command: TerminalSessionCommand): File {
        val expected = expectedDirectories(command)
        rejectSymbolicLinks(expected)

        ensureDirectory(expected.terminalRoot, "terminal root")
        validateExistingDirectories(expected, expected.terminalRoot)
        ensureDirectory(expected.sessionsRoot, "terminal sessions root")
        validateExistingDirectories(expected, expected.terminalRoot, expected.sessionsRoot)
        ensureDirectory(expected.sessionDirectory, "terminal session directory")
        ensureDirectory(File(expected.sessionDirectory, "tmp"), "terminal session tmp directory")
        validatePrepared(command)
        return expected.sessionDirectory
    }

    fun validatePrepared(command: TerminalSessionCommand): File {
        val expected = expectedDirectories(command)
        rejectSymbolicLinks(expected)
        validateExistingDirectories(
            expected,
            expected.terminalRoot,
            expected.sessionsRoot,
            expected.sessionDirectory,
        )
        return expected.sessionDirectory
    }

    private fun ensureDirectory(directory: File, description: String) {
        val path = directory.toPath()
        check(!Files.exists(path, LinkOption.NOFOLLOW_LINKS) || Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            "$description is not a directory"
        }
        check(Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) || directory.mkdir()) {
            "Unable to create $description"
        }
        check(Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) { "Unable to prepare $description" }
    }

    private fun expectedDirectories(command: TerminalSessionCommand): ExpectedDirectories {
        require(command.hostWorkingDirectory == command.sessionDirectory) {
            "Host working directory must match the session directory"
        }
        val terminalRoot = lexical(paths.terminalRoot)
        val sessionsRoot = lexical(paths.sessions)
        val sessionDirectory = lexical(File(command.hostWorkingDirectory))
        require(sessionsRoot.parentFile == terminalRoot) {
            "TerminalPaths.sessions must be directly under TerminalPaths.terminalRoot"
        }
        require(sessionDirectory.parentFile == sessionsRoot) {
            "Host working directory must stay directly under lexical TerminalPaths.sessions"
        }
        return ExpectedDirectories(terminalRoot, sessionsRoot, sessionDirectory)
    }

    private fun rejectSymbolicLinks(expected: ExpectedDirectories) {
        expected.asList().forEach { directory ->
            check(!Files.isSymbolicLink(directory.toPath())) {
                "Terminal directory must not be a symbolic link: ${directory.path}"
            }
        }
    }

    private fun validateExistingDirectories(
        expected: ExpectedDirectories,
        vararg directories: File,
    ) {
        rejectSymbolicLinks(expected)
        directories.forEach { directory ->
            val path = directory.toPath()
            check(Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
                "Terminal path is not a real directory: ${directory.path}"
            }
            check(directory.canonicalFile == directory) {
                "Terminal directory canonical path differs from lexical path: ${directory.path}"
            }
        }
        check(expected.sessionsRoot.parentFile == expected.terminalRoot)
        check(expected.sessionDirectory.parentFile == expected.sessionsRoot)
    }

    private fun lexical(file: File): File = file.absoluteFile.toPath().normalize().toFile()

    private data class ExpectedDirectories(
        val terminalRoot: File,
        val sessionsRoot: File,
        val sessionDirectory: File,
    ) {
        fun asList(): List<File> = listOf(terminalRoot, sessionsRoot, sessionDirectory)
    }
}
