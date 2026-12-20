package com.zfsn.visiodroidstudio.terminal

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Typeface
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.zfsn.visiodroidstudio.MainActivity
import com.zfsn.visiodroidstudio.utils.Constants
import java.io.InputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout

class TerminalSessionService : Service() {
    private val serviceLock = Any()
    private val fontLock = Any()
    private val settingsApplyMutex = Mutex()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val policy = TerminalServiceRestartPolicy()
    private var coordinator: TerminalSessionCoordinator<TerminalSession>? = null
    private var active = false
    private var destroyed = false
    private var environmentQuiesced = false
    private val availabilityState = TerminalServiceAvailabilityState()
    private var startupError: Throwable? = null
    private var destructionError: Throwable? = null
    private var lifecycleGeneration = 0L
    private val binder = LocalBinder()
    private val attachmentAuthority = TerminalAttachmentAuthority.createForService()
    private val viewAttachments = mutableMapOf<String, ViewAttachment>()
    private val surfaceOwners = TerminalSurfaceOwnershipRegistry<TerminalSurfaceView>()
    private lateinit var paths: TerminalPaths
    private var settingsRepository: TerminalSettingsRepository? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        startForegroundServiceNotification()
        synchronized(serviceLock) {
            paths = TerminalPaths(filesDir)
            initializeSessionsLocked()
        }
        currentInstance = this
        instanceReady.complete(this)
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int =
        synchronized(serviceLock) {
            if (intent?.action == ACTION_RETRY_INITIALIZATION) binder.retryInitialization()
            if (intent?.action == ACTION_SHUTDOWN_FOR_ENVIRONMENT_OPERATION) {
                shutdownForEnvironmentOperation()
            }
            policy.startMode(START_STICKY, START_NOT_STICKY)
        }

    override fun onTaskRemoved(rootIntent: Intent?) {
        try {
            synchronized(serviceLock) {
                if (settingsRepository?.current?.terminateSessionsOnExit == true) {
                    lifecycleGeneration++
                    cleanupTerminalResourcesLocked("Unable to terminate sessions after task removal")
                }
            }
        } catch (failure: Throwable) {
            Log.e(TAG, "Terminal task removal cleanup failed", failure)
        } finally {
            synchronized(serviceLock) {
                if (settingsRepository?.current?.terminateSessionsOnExit == true) {
                    active = false
                    availabilityState.markInactive()
                    policy.markActive(false)
                    stopSelf()
                }
            }
            super.onTaskRemoved(rootIntent)
        }
    }

    override fun onDestroy() {
        synchronized(serviceLock) {
            lifecycleGeneration++
            destroyed = true
            availabilityState.destroy()
            active = false
            availabilityState.markInactive()
            policy.markActive(false)
            cleanupTerminalResourcesLocked("Unable to clean up terminal service")
        }
        serviceScope.cancel()
        if (currentInstance === this) currentInstance = null
        super.onDestroy()
    }

    private fun shutdownForEnvironmentOperation(): TerminalRuntimeQuiesceResult = synchronized(serviceLock) {
        check(!destroyed) { "Terminal session service has been destroyed" }
        lifecycleGeneration++
        environmentQuiesced = true
        availabilityState.quiesce()
        active = false
        policy.markActive(false)
        cleanupTerminalResourcesLocked("Unable to stop terminal sessions for environment operation")
        val residual = coordinator?.activeRuntimeIds.orEmpty()
        TerminalRuntimeQuiesceResult(residual.isEmpty() && destructionError == null, residual, destructionError?.message)
    }

    private fun resumeAfterEnvironmentOperation(): Boolean = synchronized(serviceLock) {
        check(!destroyed) { "Terminal session service has been destroyed" }
        if (!environmentQuiesced && active) return@synchronized true
        lifecycleGeneration++
        environmentQuiesced = false
        availabilityState.resume()
        destructionError = null
        initializeSessionsLocked()
        active
    }

    inner class LocalBinder : Binder() {
        fun create(
            name: String,
            workingDirectory: String? = null,
            pendingCommand: String? = null,
            guestWorkingDirectory: String? = null,
            projectPath: String? = null,
        ): TerminalSessionRecord = withAvailableCoordinator {
            it.create(name, workingDirectory, pendingCommand, guestWorkingDirectory, projectPath)
        }

        fun select(id: String): Boolean = withAvailableCoordinator { it.select(id) }

        fun rename(id: String, name: String): Boolean = withAvailableCoordinator { it.rename(id, name) }

        fun close(id: String): Boolean = withAvailableCoordinator {
            val surface = viewAttachments[id]?.surface
            try {
                detachSurfaceLocked(id)
                it.close(id)
            } catch (failure: Exception) {
                if (surface != null) {
                    try {
                        attachSurfaceLocked(it, id, surface, requireSettingsRepository().current)
                    } catch (reattachFailure: Exception) {
                        failure.addSuppressed(reattachFailure)
                    }
                }
                throw failure
            }
        }

        fun list(): List<TerminalSessionRecord> = withAvailableCoordinator { it.list() }

        fun current(): TerminalSessionRecord? = withAvailableCoordinator { it.current() }

        fun settings(): TerminalSettings = synchronized(serviceLock) { requireSettingsRepository().current }

        suspend fun applySettings(settings: TerminalSettings): TerminalSettings = settingsApplyMutex.withLock {
            val (capturedCoordinator, repository, capturedGeneration) = synchronized(serviceLock) {
                checkAvailable()
                Triple(requireNotNull(coordinator), requireSettingsRepository(), lifecycleGeneration)
            }
            try {
                TerminalSettingsApplyCoordinator(
                    currentSettings = { repository.current },
                    validate = {
                        withContext(Dispatchers.IO) { synchronized(fontLock) { validateSettings(it) } }
                    },
                    ensureTransactionValid = {
                        ensureLifecycleCurrent(capturedGeneration, capturedCoordinator)
                    },
                    save = { nextSettings ->
                        withContext(Dispatchers.IO) {
                            synchronized(serviceLock) {
                                ensureLifecycleCurrent(capturedGeneration, capturedCoordinator)
                                repository.save(nextSettings)
                            }
                        }
                    },
                    snapshotAttachments = {
                        withContext(Dispatchers.Main.immediate) {
                            synchronized(serviceLock) { viewAttachments.mapValues { it.value.surface } }
                        }
                    },
                    detach = { sessionId, surface ->
                        withContext(Dispatchers.Main.immediate) {
                            synchronized(serviceLock) {
                                if (viewAttachments[sessionId]?.surface === surface) {
                                    detachSurfaceLocked(sessionId)
                                }
                            }
                        }
                    },
                    attach = { sessionId, surface, applied ->
                        withContext(Dispatchers.Main.immediate) {
                            synchronized(serviceLock) {
                                ensureLifecycleCurrent(capturedGeneration, capturedCoordinator)
                                attachSurfaceLocked(capturedCoordinator, sessionId, surface, applied)
                            }
                        }
                    },
                    restoreAttach = { sessionId, surface, applied ->
                        withContext(Dispatchers.Main.immediate) {
                            synchronized(serviceLock) {
                                attachSurfaceLocked(capturedCoordinator, sessionId, surface, applied)
                            }
                        }
                    },
                ).apply(settings)
            } catch (failure: TerminalSettingsApplyException) {
                if (!failure.rollbackHealthy && failure.cause !is TerminalLifecycleChangedException) {
                    markSettingsUnavailable(failure, capturedGeneration, capturedCoordinator)
                }
                throw failure
            }
        }

        suspend fun listFonts(): List<TerminalFont.Imported> = withContext(Dispatchers.IO) {
            synchronized(fontLock) { listImportedFontsLocked() }
        }

        suspend fun importFont(displayName: String, input: InputStream): TerminalFont.Imported =
            withContext(Dispatchers.IO) {
                synchronized(fontLock) {
                    TerminalFontImporter(paths, validateStagedFont = { staged -> Typeface.createFromFile(staged.toFile()) })
                        .import(displayName, input)
                }
            }

        suspend fun deleteFont(font: TerminalFont.Imported) = settingsApplyMutex.withLock {
            withContext(Dispatchers.IO) {
                synchronized(fontLock) {
                    val activeFont = synchronized(serviceLock) { requireSettingsRepository().current.font }
                    check(activeFont !is TerminalFont.Imported || !activeFont.samePath(font)) {
                        "Select monospace before deleting the active font"
                    }
                    deleteImportedFontLocked(font)
                }
            }
        }

        fun runtimeHandle(id: String): TerminalRuntimeHandle? = withAvailableCoordinator { current ->
            current.runtimeHandle(id)?.let { ServiceRuntimeHandle(id) }
        }

        fun attachSurface(sessionId: String, surface: TerminalSurfaceView): Boolean =
            withAvailableCoordinator { current ->
                surfaceOwners.sessionFor(surface)?.let { previousSessionId ->
                    if (previousSessionId != sessionId) detachSurfaceLocked(previousSessionId)
                }
                detachSurfaceLocked(sessionId)
                attachSurfaceLocked(current, sessionId, surface, requireSettingsRepository().current)
            }

        fun detachSurface(sessionId: String, surface: TerminalSurfaceView) = synchronized(serviceLock) {
            val attachment = viewAttachments[sessionId] ?: return@synchronized
            if (attachment.surface !== surface) return@synchronized
            detachSurfaceLocked(sessionId)
        }

        fun startupError(): Throwable? = synchronized(serviceLock) {
            check(!destroyed) { "Terminal session service has been destroyed" }
            this@TerminalSessionService.startupError
        }

        fun retryInitialization(): Boolean = synchronized(serviceLock) {
            check(!destroyed) { "Terminal session service has been destroyed" }
            if (environmentQuiesced) return@synchronized resumeAfterEnvironmentOperation()
            if (active) return@synchronized true
            lifecycleGeneration++
            policy.retryInitialization(
                initialize = {
                    initializeSessionsLocked()
                    active
                },
                refreshRestartPolicy = ::refreshRestartPolicy,
                reportRefreshFailure = { failure ->
                    Log.e(TAG, "Unable to refresh terminal restart policy", failure)
                },
            )
        }
    }

    private fun attachSurfaceLocked(
        current: TerminalSessionCoordinator<TerminalSession>,
        sessionId: String,
        surface: TerminalSurfaceView,
        settings: TerminalSettings,
    ): Boolean {
        val attached = current.attachRuntime(sessionId) { runtime ->
            val sessionClient = TerminalViewSessionClient(
                TerminalClipboardBridge(AndroidTerminalClipboardBackend(this)),
                surface::refresh,
                surface::setTerminalCursorState,
                settings.cursorStyle.terminalValue,
            )
            val viewClient = TerminalViewInputClient(
                surface::setTerminalTextSize,
                surface::hasFocus,
                surface::requestTerminalFocus,
                onFontSizeChanged = { size ->
                    serviceScope.launch {
                        updateGestureFontSize(size)
                        surface.requestLayout()
                    }
                },
                clipboardKeybindings = settings.clipboardKeybindings,
                initialFontSize = settings.fontSizeSp,
            )
            try {
                surface.applySettings(settings, paths)
                surface.attach(attachmentAuthority, runtime, sessionClient, viewClient, terminalClient)
                viewAttachments[sessionId] = ViewAttachment(surface)
                surfaceOwners.attach(sessionId, surface)
            } catch (failure: Exception) {
                viewAttachments.remove(sessionId)
                surfaceOwners.detach(sessionId, surface)
                try {
                    surface.detach(attachmentAuthority)
                } catch (cleanupFailure: Exception) {
                    failure.addSuppressed(cleanupFailure)
                }
                throw failure
            }
        }
        if (!attached) {
            throw IllegalStateException("Terminal runtime is unavailable for surface attachment: $sessionId")
        }
        return true
    }

    private fun detachSurfaceLocked(sessionId: String) {
        val attachment = viewAttachments.remove(sessionId) ?: return
        surfaceOwners.detach(sessionId, attachment.surface)
        var failure: Exception? = null
        try {
            attachment.surface.detach(attachmentAuthority)
        } catch (cleanupFailure: Exception) {
            failure = aggregateCleanupFailure(failure, cleanupFailure)
        }
        failure?.let { throw it }
    }

    private suspend fun updateGestureFontSize(size: Int) = settingsApplyMutex.withLock {
        synchronized(serviceLock) {
            checkAvailable()
            val repository = requireSettingsRepository()
            val latestSettings = repository.current
            if (size != latestSettings.fontSizeSp) repository.save(latestSettings.copy(fontSizeSp = size))
        }
    }

    private data class ViewAttachment(
        val surface: TerminalSurfaceView,
    )

    private fun aggregateCleanupFailure(primary: Exception?, additional: Exception): Exception =
        primary?.also { it.addSuppressed(additional) } ?: additional

    private fun cleanupTerminalResourcesLocked(message: String) {
        var cleanupError: Throwable? = null
        viewAttachments.keys.toList().forEach { sessionId ->
            try {
                detachSurfaceLocked(sessionId)
            } catch (failure: Throwable) {
                cleanupError = aggregateFailure(message, cleanupError, failure)
            }
        }
        coordinator?.let { current ->
            repeat(MAX_SHUTDOWN_ATTEMPTS) {
                if (current.activeRuntimeIds.isEmpty()) return@repeat
                try {
                    current.shutdown()
                } catch (failure: Throwable) {
                    cleanupError = aggregateFailure(message, cleanupError, failure)
                }
            }
            val residualRuntimeIds = current.activeRuntimeIds
            if (residualRuntimeIds.isNotEmpty()) {
                cleanupError = aggregateFailure(
                    message,
                    cleanupError,
                    IllegalStateException("Terminal runtimes remain active: $residualRuntimeIds"),
                )
            }
        }
        destructionError = cleanupError
        cleanupError?.let { Log.e(TAG, "$message; residualRuntimeIds=${coordinator?.activeRuntimeIds.orEmpty()}", it) }
    }

    private fun requireSettingsRepository(): TerminalSettingsRepository =
        settingsRepository ?: throw TerminalSessionServiceUnavailableException(startupError)

    private fun ensureLifecycleCurrent(
        capturedGeneration: Long,
        capturedCoordinator: TerminalSessionCoordinator<TerminalSession>,
    ) = synchronized(serviceLock) {
        if (!(active &&
                !destroyed &&
                lifecycleGeneration == capturedGeneration &&
                coordinator === capturedCoordinator
        )) throw TerminalLifecycleChangedException("Terminal service lifecycle changed while applying settings")
    }

    private fun markSettingsUnavailable(
        failure: TerminalSettingsApplyException,
        capturedGeneration: Long,
        capturedCoordinator: TerminalSessionCoordinator<TerminalSession>,
    ) {
        synchronized(serviceLock) {
            if (destroyed || lifecycleGeneration != capturedGeneration || coordinator !== capturedCoordinator) return
            startupError = TerminalSettingsRollbackException(failure)
            active = false
            availabilityState.markInactive()
            policy.markActive(false)
            updateNotification("Terminal settings rollback failed")
        }
    }

    private fun validateSettings(settings: TerminalSettings) {
        val font = settings.font
        if (font is TerminalFont.Imported) {
            val target = paths.fonts.toPath().resolve(font.relativePath).normalize()
            require(target.parent == paths.fonts.toPath() && Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
                "Selected terminal font is unavailable"
            }
            require(!Files.isSymbolicLink(target)) { "Selected terminal font must not be a symbolic link" }
            Typeface.createFromFile(target.toFile())
        }
    }

    private fun listImportedFontsLocked(): List<TerminalFont.Imported> {
        val fonts = paths.fonts.toPath()
        if (!Files.exists(fonts, LinkOption.NOFOLLOW_LINKS)) return emptyList()
        require(!Files.isSymbolicLink(fonts)) { "Terminal fonts directory must not be a symbolic link" }
        return Files.list(fonts).use { entries ->
            entries.filter { path ->
                Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) &&
                    !Files.isSymbolicLink(path) &&
                    path.fileName.toString().matches(Regex("[A-Za-z0-9._-]+\\.(?i:ttf|otf)"))
            }.map { path ->
                TerminalFont.Imported(path.fileName.toString(), Files.size(path))
            }.sorted(compareBy(TerminalFont.Imported::relativePath)).toList()
        }
    }

    private fun deleteImportedFontLocked(font: TerminalFont.Imported) {
        val root = paths.terminalRoot.toPath()
        val fonts = paths.fonts.toPath()
        require(Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS) && !Files.isSymbolicLink(root)) {
            "Terminal root is unavailable"
        }
        require(Files.isDirectory(fonts, LinkOption.NOFOLLOW_LINKS) && !Files.isSymbolicLink(fonts)) {
            "Terminal fonts directory is unavailable"
        }
        val rootReal = root.toRealPath(LinkOption.NOFOLLOW_LINKS)
        val fontsReal = fonts.toRealPath(LinkOption.NOFOLLOW_LINKS)
        val fontsKey = Files.readAttributes(
            fonts,
            BasicFileAttributes::class.java,
            LinkOption.NOFOLLOW_LINKS,
        ).fileKey()
        require(fontsReal.parent == rootReal) { "Terminal fonts directory escaped TerminalPaths.terminalRoot" }
        val target = fonts.resolve(font.relativePath).normalize()
        require(target.parent == fonts && !Files.isSymbolicLink(target)) {
            "Font path must stay under TerminalPaths.fonts"
        }
        require(Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) { "Imported font is unavailable" }
        val quarantine = fonts.resolve(".quarantine-${java.util.UUID.randomUUID()}.tmp")
        Files.move(target, quarantine, StandardCopyOption.ATOMIC_MOVE)
        try {
            verifyFontsDirectoryIdentity(fonts, fontsReal, fontsKey)
            require(quarantine.toRealPath(LinkOption.NOFOLLOW_LINKS).parent == fontsReal) {
                "Quarantined font escaped TerminalPaths.fonts"
            }
            Files.delete(quarantine)
        } catch (failure: Throwable) {
            try {
                verifyFontsDirectoryIdentity(fonts, fontsReal, fontsKey)
                if (
                    Files.exists(quarantine, LinkOption.NOFOLLOW_LINKS) &&
                    !Files.exists(target, LinkOption.NOFOLLOW_LINKS)
                ) {
                    Files.move(quarantine, target, StandardCopyOption.ATOMIC_MOVE)
                }
            } catch (rollbackFailure: Throwable) {
                failure.addSuppressed(rollbackFailure)
            }
            throw failure
        }
    }

    private fun verifyFontsDirectoryIdentity(fonts: java.nio.file.Path, expectedReal: java.nio.file.Path, expectedKey: Any?) {
        require(!Files.isSymbolicLink(fonts) && Files.isSameFile(fonts, expectedReal)) {
            "Terminal fonts directory identity changed"
        }
        val currentKey = Files.readAttributes(
            fonts,
            BasicFileAttributes::class.java,
            LinkOption.NOFOLLOW_LINKS,
        ).fileKey()
        if (expectedKey != null && currentKey != null) {
            require(currentKey == expectedKey) { "Terminal fonts directory fileKey changed" }
        }
    }

    private inner class ServiceRuntimeHandle(
        override val id: String,
    ) : TerminalRuntimeHandle {
        override val running: Boolean
            get() = withAvailableCoordinator { current ->
                current.runtimeHandle(id)?.running == true
            }

        override fun write(bytes: ByteArray) = withAvailableCoordinator { current ->
            val handle = current.runtimeHandle(id) ?: throw TerminalSessionCoordinationException(
                "Terminal runtime does not exist: $id",
                IllegalStateException("Runtime does not exist"),
            )
            handle.write(bytes)
        }
    }

    private fun notification(contentText: String): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("Terminal sessions")
            .setContentText(contentText)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun startForegroundServiceNotification() {
        val foregroundNotification = notification("Starting terminal sessions")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                foregroundNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, foregroundNotification)
        }
    }

    private fun updateNotification(contentText: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notification(contentText))
    }

    private fun refreshRestartPolicy() {
        applicationContext.startService(
            Intent(this, TerminalSessionService::class.java)
                .setAction(ACTION_REFRESH_RESTART_POLICY),
        )
    }

    private fun initializeSessionsLocked() {
        check(!destroyed) { "Terminal session service has been destroyed" }
        lifecycleGeneration++
        val previous = coordinator
        if (previous != null && previous.activeRuntimeIds.isNotEmpty()) {
            try {
                previous.shutdown()
            } catch (failure: Exception) {
                startupError = aggregateFailure("Unable to retry terminal initialization", startupError, failure)
                active = false
                availabilityState.markInactive()
                policy.markActive(false)
                updateNotification("Terminal environment is not ready")
                return
            }
        }
        try {
            settingsRepository = TerminalSettingsRepository(SharedPreferencesTerminalSettingsStorage(this))
            val created = createCoordinator()
            coordinator = created
            created.restore()
            active = true
            availabilityState.markActive()
            policy.markActive(true)
            startupError = null
            updateNotification("${created.list().size} terminal sessions")
        } catch (failure: Exception) {
            settingsRepository = null
            startupError = cleanupAfterStartupFailure(failure)
            active = false
            availabilityState.markInactive()
            policy.markActive(false)
            updateNotification("Terminal environment is not ready")
        }
    }

    private fun createCoordinator(): TerminalSessionCoordinator<TerminalSession> {
        val commandProvider: TerminalLaunchCommandProvider = UbuntuTerminalLaunchCommandProvider(
            paths = paths,
            nativeLibraryDir = java.io.File(applicationInfo.nativeLibraryDir),
            authorizedProjectsRoot = File(Constants.DEFAULT_PROJECTS_DIR),
        )
        val runtimeFactory = TermuxTerminalRuntimeFactory(
            commandProvider = commandProvider,
            sessionFactory = TermuxTerminalSessionFactory(TerminalSessionDirectoryPreparer(paths)),
            client = terminalClient,
            settingsProvider = { requireSettingsRepository().current },
        )
        return TerminalSessionCoordinator(
            repository = TerminalSessionRepository(
                storage = SharedPreferencesTerminalSessionStorage(this),
                defaultWorkingDirectory = paths.home.path,
            ),
            runtimeFactory = runtimeFactory::create,
            runtimeFinisher = { runtime -> runtime.finishIfRunning() },
            runtimeRunning = TerminalSession::isRunning,
            runtimeWriter = { runtime, bytes -> runtime.write(bytes, 0, bytes.size) },
        )
    }

    private fun cleanupAfterStartupFailure(startupFailure: Throwable): Throwable {
        val current = coordinator ?: return startupFailure
        return try {
            current.shutdown()
            startupFailure
        } catch (cleanupFailure: Exception) {
            aggregateFailure("Terminal startup and cleanup failed", startupFailure, cleanupFailure)
        }
    }

    private fun <T> withAvailableCoordinator(
        operation: (TerminalSessionCoordinator<TerminalSession>) -> T,
    ): T = synchronized(serviceLock) {
        checkAvailable()
        operation(requireNotNull(coordinator))
    }

    private fun checkAvailable() {
        check(!destroyed) { "Terminal session service has been destroyed" }
        if (environmentQuiesced) throw TerminalSessionServiceUnavailableException(null)
        check(availabilityState.available == active) { "Terminal service availability state is inconsistent" }
        if (!active) {
            throw TerminalSessionServiceUnavailableException(startupError)
        }
    }

    private fun aggregateFailure(
        message: String,
        primary: Throwable?,
        additional: Throwable,
    ): Throwable = IllegalStateException(message, primary ?: additional).also { aggregate ->
        if (primary != null) aggregate.addSuppressed(additional)
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Terminal sessions", NotificationManager.IMPORTANCE_LOW),
        )
    }

    private val terminalClient = object : TerminalSessionClient {
        override fun onTextChanged(changedSession: TerminalSession) = Unit
        override fun onTitleChanged(changedSession: TerminalSession) = Unit
        override fun onSessionFinished(finishedSession: TerminalSession) = Unit
        override fun onCopyTextToClipboard(session: TerminalSession, text: String) = Unit
        override fun onPasteTextFromClipboard(session: TerminalSession) = Unit
        override fun onBell(session: TerminalSession) = Unit
        override fun onColorsChanged(session: TerminalSession) = Unit
        override fun onTerminalCursorStateChange(state: Boolean) = Unit
        override fun getTerminalCursorStyle(): Int? = null
        override fun logError(tag: String, message: String) = Unit
        override fun logWarn(tag: String, message: String) = Unit
        override fun logInfo(tag: String, message: String) = Unit
        override fun logDebug(tag: String, message: String) = Unit
        override fun logVerbose(tag: String, message: String) = Unit
        override fun logStackTraceWithMessage(tag: String, message: String, exception: Exception) = Unit
        override fun logStackTrace(tag: String, exception: Exception) = Unit
    }

    companion object {
        @Volatile private var currentInstance: TerminalSessionService? = null
        @Volatile private var instanceReady = CompletableDeferred<TerminalSessionService>()
        suspend fun quiesceForEnvironmentOperation(timeoutMillis: Long = 10_000): TerminalRuntimeQuiesceResult {
            val service = currentInstance ?: withTimeout(timeoutMillis) { instanceReady.await() }
            return withContext(Dispatchers.Main.immediate) { service.shutdownForEnvironmentOperation() }
        }
        suspend fun resumeAfterEnvironmentOperation(timeoutMillis: Long = 10_000): Boolean {
            val service = currentInstance ?: withTimeout(timeoutMillis) { instanceReady.await() }
            return withContext(Dispatchers.Main.immediate) { service.resumeAfterEnvironmentOperation() }
        }
        fun prepareInstanceAwait() { if (currentInstance == null && instanceReady.isCompleted) instanceReady = CompletableDeferred() }
        const val ACTION_RETRY_INITIALIZATION = "com.zfsn.visiodroidstudio.terminal.RETRY_INITIALIZATION"
        const val ACTION_SHUTDOWN_FOR_ENVIRONMENT_OPERATION = "com.zfsn.visiodroidstudio.terminal.SHUTDOWN_FOR_ENVIRONMENT_OPERATION"
        const val TAG = "TerminalSessionService"
        const val ACTION_REFRESH_RESTART_POLICY =
            "com.zfsn.visiodroidstudio.action.REFRESH_TERMINAL_RESTART_POLICY"
        const val CHANNEL_ID = "terminal_sessions"
        const val NOTIFICATION_ID = 7207
        const val MAX_SHUTDOWN_ATTEMPTS = 3
    }
}

data class TerminalRuntimeQuiesceResult(val success: Boolean, val residualIds: Set<String>, val error: String?)

class TerminalSessionServiceUnavailableException(
    cause: Throwable?,
) : IllegalStateException("Terminal session service is unavailable", cause)

class TerminalSettingsRollbackException(cause: Throwable) :
    IllegalStateException("Terminal settings rollback failed; service is unavailable", cause)
