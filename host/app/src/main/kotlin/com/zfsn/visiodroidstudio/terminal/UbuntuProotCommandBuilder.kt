package com.zfsn.visiodroidstudio.terminal

import com.rk.settings.Settings
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest

data class TerminalInstallationManifest(
    val manifestVersion: String,
    val archiveSha256: String,
    val rootfsVersion: String,
    val bashSha256: String,
)

data class TerminalInstallationSnapshot(
    val manifest: TerminalInstallationManifest,
    val rootfsPath: String,
    val homePath: String,
    val prootPath: String,
    val loaderPath: String,
    val rootfsFileKey: Any?,
    val bashFileKey: Any?,
    val prootFileKey: Any?,
    val loaderFileKey: Any?,
    val installedMarkerFileKey: Any?,
    val internalManifestFileKey: Any?,
    val rootfsLastModified: Long,
    val bashSize: Long,
    val bashLastModified: Long,
    val prootSize: Long,
    val prootLastModified: Long,
    val prootSha256: String,
    val loaderSize: Long,
    val loaderLastModified: Long,
    val loaderSha256: String,
    val installedMarkerSize: Long,
    val installedMarkerLastModified: Long,
    val installedMarkerSha256: String,
    val internalManifestSize: Long,
    val internalManifestLastModified: Long,
    val internalManifestSha256: String,
)

private data class ProjectSnapshot(
    val path: String,
    val fileKey: Any?,
    val lastModified: Long,
)

internal fun safeProjectGuestPath(projectName: String): String {
    val safeName = projectName
        .replace(Regex("[^A-Za-z0-9._-]+"), "_")
        .trim('_')
        .take(96)
    require(safeName.isNotEmpty() && safeName != "." && safeName != "..") {
        "project directory name has no safe guest representation"
    }
    return "/workspace/$safeName"
}

class TerminalHealthCheck(
    private val paths: TerminalPaths,
    private val nativeLibraryDir: File,
) {
    fun requireInstalled(): TerminalInstallationSnapshot {
        requireSafeDirectory(paths.terminalRoot, "terminal root")
        requireSafeDirectory(paths.rootfs, "Ubuntu rootfs")
        requireSafeDirectory(paths.home, "terminal home")
        val bash = File(paths.rootfs, "bin/bash")
        val proot = File(nativeLibraryDir, PROOT_LIBRARY)
        val loader = File(nativeLibraryDir, LOADER_LIBRARY)
        val internalManifest = File(paths.rootfs, INTERNAL_MANIFEST)
        requireSafeRootfsFile(bash, "Ubuntu /bin/bash", executable = true)
        requireSafeFile(proot, "PRoot native library", executable = true)
        requireSafeFile(loader, "PRoot loader", executable = true)
        requireSafeFile(paths.installedMarker, "terminal installed marker")
        requireSafeFile(internalManifest, "rootfs terminal manifest")

        val markerBytes = try {
            readBounded(paths.installedMarker)
        } catch (failure: Exception) {
            throw TerminalEnvironmentUnavailableException("Terminal installation marker cannot be read")
        }
        val internalBytes = try {
            readBounded(internalManifest)
        } catch (failure: Exception) {
            throw TerminalEnvironmentUnavailableException("Rootfs terminal manifest cannot be read")
        }
        if (!markerBytes.contentEquals(internalBytes)) unavailable("Terminal manifests do not match")
        val fields = markerBytes.toString(Charsets.UTF_8).lineSequence().filter(String::isNotEmpty).map { line ->
            val separator = line.indexOf('=')
            if (separator <= 0) unavailable("Terminal installation marker is invalid")
            line.substring(0, separator) to line.substring(separator + 1)
        }.toList()
        if (fields.map { it.first }.distinct().size != fields.size) unavailable("Terminal installation marker is invalid")
        val values = fields.toMap()
        if (values.keys != REQUIRED_MANIFEST_FIELDS) unavailable("Terminal installation marker is invalid")
        val manifest = TerminalInstallationManifest(
            manifestVersion = values["manifestVersion"].orEmpty(),
            archiveSha256 = values["archiveSha256"].orEmpty(),
            rootfsVersion = values["rootfsVersion"].orEmpty(),
            bashSha256 = values["bashSha256"].orEmpty(),
        )
        if (!MANIFEST_VERSION.matches(manifest.manifestVersion) ||
            !MANIFEST_VERSION.matches(manifest.rootfsVersion) ||
            !SHA_256.matches(manifest.archiveSha256) ||
            !SHA_256.matches(manifest.bashSha256)
        ) {
            unavailable("Terminal installation marker is invalid")
        }
        if (!sha256(bash).equals(manifest.bashSha256, ignoreCase = true)) unavailable("Ubuntu /bin/bash hash mismatch")
        val rootfsAttributes = attributes(paths.rootfs)
        val bashAttributes = attributes(bash)
        val prootAttributes = attributes(proot)
        val loaderAttributes = attributes(loader)
        val markerAttributes = attributes(paths.installedMarker)
        val internalAttributes = attributes(internalManifest)
        return TerminalInstallationSnapshot(
            manifest = manifest,
            rootfsPath = paths.rootfs.canonicalPath,
            homePath = paths.home.canonicalPath,
            prootPath = proot.canonicalPath,
            loaderPath = loader.canonicalPath,
            rootfsFileKey = rootfsAttributes.fileKey(),
            bashFileKey = bashAttributes.fileKey(),
            prootFileKey = prootAttributes.fileKey(),
            loaderFileKey = loaderAttributes.fileKey(),
            installedMarkerFileKey = markerAttributes.fileKey(),
            internalManifestFileKey = internalAttributes.fileKey(),
            rootfsLastModified = rootfsAttributes.lastModifiedTime().toMillis(),
            bashSize = bashAttributes.size(),
            bashLastModified = bashAttributes.lastModifiedTime().toMillis(),
            prootSize = prootAttributes.size(),
            prootLastModified = prootAttributes.lastModifiedTime().toMillis(),
            prootSha256 = sha256(proot),
            loaderSize = loaderAttributes.size(),
            loaderLastModified = loaderAttributes.lastModifiedTime().toMillis(),
            loaderSha256 = sha256(loader),
            installedMarkerSize = markerAttributes.size(),
            installedMarkerLastModified = markerAttributes.lastModifiedTime().toMillis(),
            installedMarkerSha256 = sha256(markerBytes),
            internalManifestSize = internalAttributes.size(),
            internalManifestLastModified = internalAttributes.lastModifiedTime().toMillis(),
            internalManifestSha256 = sha256(internalBytes),
        )
    }

    fun requireUnchanged(snapshot: TerminalInstallationSnapshot) {
        val current = requireInstalled()
        if (current != snapshot) unavailable("Terminal installation changed during launch preparation")
    }

    private fun requireSafeDirectory(file: File, label: String) {
        if (!file.isDirectory || Files.isSymbolicLink(file.toPath()) || file.canonicalFile != file.absoluteFile) {
            unavailable("$label is missing or unsafe")
        }
    }

    private fun requireSafeFile(file: File, label: String, executable: Boolean = false) {
        if (!file.isFile || Files.isSymbolicLink(file.toPath()) || file.canonicalFile != file.absoluteFile ||
            (executable && !file.canExecute())) {
            unavailable("$label is missing or unsafe")
        }
    }

    private fun requireSafeRootfsFile(file: File, label: String, executable: Boolean = false) {
        val canonical = runCatching { file.canonicalFile }.getOrElse { unavailable("$label is missing or unsafe") }
        if (!canonical.toPath().startsWith(paths.rootfs.canonicalFile.toPath()) || !canonical.isFile ||
            Files.isSymbolicLink(canonical.toPath()) || (executable && !canonical.canExecute())) {
            unavailable("$label is missing or unsafe")
        }
    }

    private fun attributes(file: File): BasicFileAttributes =
        Files.readAttributes(file.toPath(), BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun readBounded(file: File): ByteArray {
        if (file.length() !in 1..MAX_MANIFEST_BYTES) unavailable("Terminal installation marker is invalid")
        return file.inputStream().use { it.readNBytes(MAX_MANIFEST_BYTES.toInt() + 1) }.also {
            if (it.size > MAX_MANIFEST_BYTES) unavailable("Terminal installation marker is invalid")
        }
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }

    private fun unavailable(message: String): Nothing = throw TerminalEnvironmentUnavailableException(message)

    companion object {
        const val PROOT_LIBRARY = "libproot.so"
        const val LOADER_LIBRARY = "libloader.so"
        const val LOADER_32_LIBRARY = "libloader32.so"
        const val INTERNAL_MANIFEST = "etc/vds-terminal-manifest"
        private const val MAX_MANIFEST_BYTES = 4096L
        private val MANIFEST_VERSION = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,127}")
        private val SHA_256 = Regex("[0-9a-fA-F]{64}")
        private val REQUIRED_MANIFEST_FIELDS = setOf("manifestVersion", "archiveSha256", "rootfsVersion", "bashSha256")
    }
}

class UbuntuProotCommandBuilder(
    private val paths: TerminalPaths,
    private val nativeLibraryDir: File,
    private val authorizedProjectsRoot: File,
) {
    fun build(
        sessionId: String,
        guestWorkingDirectory: String,
        projectPath: File?,
        scrollbackRows: Int = TermuxTerminalSessionFactory.DEFAULT_SCROLLBACK_ROWS,
    ): TerminalSessionCommand = withValidatedCommand(
        sessionId,
        guestWorkingDirectory,
        projectPath,
        scrollbackRows,
    ) { command, finalValidator ->
        finalValidator()
        command
    }

    fun <T> withValidatedCommand(
        sessionId: String,
        guestWorkingDirectory: String,
        projectPath: File?,
        scrollbackRows: Int,
        factory: (TerminalSessionCommand, finalValidator: () -> Unit) -> T,
    ): T = synchronized(LAUNCH_LOCK) {
        val health = TerminalHealthCheck(paths, nativeLibraryDir)
        val snapshot = health.requireInstalled()
        val projectSnapshot = projectPath?.let { snapshotProject(it) }
        val command = buildValidated(sessionId, guestWorkingDirectory, projectPath, scrollbackRows, snapshot)
        factory(command) {
            health.requireUnchanged(snapshot)
            projectSnapshot?.let(::requireProjectUnchanged)
        }
    }

    private fun buildValidated(
        sessionId: String,
        guestWorkingDirectory: String,
        projectPath: File?,
        scrollbackRows: Int,
        snapshot: TerminalInstallationSnapshot,
    ): TerminalSessionCommand {
        require(isSafeTerminalSessionId(sessionId)) { "sessionId must be a safe path segment" }
        require(scrollbackRows > 0) { "scrollbackRows must be positive" }

        val sessionDirectory = File(paths.sessions, sessionId).canonicalFile
        require(sessionDirectory.parentFile == paths.sessions.canonicalFile) { "session path escaped terminal sessions" }
        val sessionTmp = File(sessionDirectory, "tmp")
        val project = projectPath?.let { validateProject(it, validateAuthorizedRoot()) }
        val projectGuestPath = project?.let { safeProjectGuestPath(it.name) }
        require(guestWorkingDirectory == "/home" || guestWorkingDirectory == projectGuestPath) {
            "guestWorkingDirectory must be /home or the validated project mount"
        }

        val arguments = mutableListOf(
            "--kill-on-exit", "-0", "--link2symlink", "--sysvipc", "-L",
            "-r", snapshot.rootfsPath,
            "-b", "${snapshot.homePath}:/home",
            "-b", "${sessionTmp.canonicalPath}:/tmp",
        )
        if (project != null) arguments += listOf("-b", "${project.path}:$projectGuestPath")
        arguments += listOf("-w", guestWorkingDirectory, "--", "/bin/bash", "--login")

        val environment = mutableListOf(
            "HOME=/home",
            "PATH=$GUEST_PATH",
            "TERM=xterm-256color",
            "PROOT_LOADER=${snapshot.loaderPath}",
        )
        // 默认走 ptrace 路径，规避部分设备 seccomp 下 execve 返回 ENOSYS；
        // 用户在设置里显式选择 “yes” 时保留 seccomp 加速。
        if (Settings.seccomp_mode != "yes") environment += "PROOT_NO_SECCOMP=1"
        File(nativeLibraryDir, TerminalHealthCheck.LOADER_32_LIBRARY)
            .takeIf { it.isFile && !Files.isSymbolicLink(it.toPath()) }
            ?.let { environment += "PROOT_LOADER_32=${it.canonicalPath}" }

        return TerminalSessionCommand(
            executable = snapshot.prootPath,
            arguments = arguments,
            environment = environment,
            hostWorkingDirectory = sessionDirectory.path,
            guestWorkingDirectory = guestWorkingDirectory,
            sessionDirectory = sessionDirectory.path,
            scrollbackRows = scrollbackRows,
        )
    }

    private fun validateProject(projectPath: File, authorizedRoot: File): File {
        require(projectPath.isAbsolute) { "projectPath must be absolute" }
        require(projectPath.path.none { it == ':' || it == '\u0000' || it == '\n' || it == '\r' }) {
            "projectPath contains a character unsupported by PRoot bind syntax"
        }
        require(projectPath.isDirectory && !Files.isSymbolicLink(projectPath.toPath())) {
            "projectPath must be an existing non-symlink directory"
        }
        val absolute = projectPath.absoluteFile.toPath().normalize().toFile()
        val canonical = projectPath.canonicalFile
        require(absolute == canonical) { "projectPath must not traverse symbolic links" }
        require(canonical != authorizedRoot && canonical.parentFile == authorizedRoot) {
            "projectPath must be a direct child of the authorized projects root"
        }
        val forbidden = listOf(File("/"), requireNotNull(paths.terminalRoot.parentFile), paths.terminalRoot, paths.rootfs, nativeLibraryDir)
            .map { it.canonicalFile }
        require(canonical !in forbidden) { "projectPath is a protected application path" }
        return canonical
    }

    private fun snapshotProject(projectPath: File): ProjectSnapshot {
        val project = validateProject(projectPath, validateAuthorizedRoot())
        val metadata = attributes(project)
        return ProjectSnapshot(project.path, metadata.fileKey(), metadata.lastModifiedTime().toMillis())
    }

    private fun requireProjectUnchanged(snapshot: ProjectSnapshot) {
        val project = File(snapshot.path)
        val current = snapshotProject(project)
        require(current == snapshot) { "projectPath changed during launch preparation" }
    }

    private fun attributes(file: File): BasicFileAttributes =
        Files.readAttributes(file.toPath(), BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)

    private fun validateAuthorizedRoot(): File {
        require(authorizedProjectsRoot.isAbsolute) { "authorizedProjectsRoot must be absolute" }
        require(authorizedProjectsRoot.isDirectory && !Files.isSymbolicLink(authorizedProjectsRoot.toPath())) {
            "authorizedProjectsRoot must be an existing non-symlink directory"
        }
        val absolute = authorizedProjectsRoot.absoluteFile.toPath().normalize().toFile()
        val canonical = authorizedProjectsRoot.canonicalFile
        require(absolute == canonical && canonical != File("/").canonicalFile) { "authorizedProjectsRoot is unsafe" }
        require(canonical.path.none { it == ':' || it == '\u0000' || it == '\n' || it == '\r' }) {
            "authorizedProjectsRoot contains an unsupported character"
        }
        val forbiddenRoots = listOf(requireNotNull(paths.terminalRoot.parentFile), paths.terminalRoot, paths.rootfs, nativeLibraryDir)
            .map { it.canonicalFile }
        require(canonical !in forbiddenRoots) { "authorizedProjectsRoot is a protected application path" }
        return canonical
    }

    companion object {
        const val GUEST_PATH = "/bin:/usr/bin:/sbin:/usr/sbin:/usr/local/bin:/usr/local/sbin"
        private val LAUNCH_LOCK = Any()
    }
}
