package com.zfsn.visiodroidstudio.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.slideInVertically
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.zfsn.visiodroidstudio.AcsEnvironmentStatus
import com.zfsn.visiodroidstudio.AcsEnvironmentManager
import com.zfsn.visiodroidstudio.BuildResourceVerifier
import com.zfsn.visiodroidstudio.EnvironmentComponentManager
import com.zfsn.visiodroidstudio.PhpRuntimeBackgroundInstaller
import com.zfsn.visiodroidstudio.TerminalInstallLauncher
import com.zfsn.visiodroidstudio.TerminalEnvironmentInstallState
import com.zfsn.visiodroidstudio.node.NodeRuntimeBackgroundInstaller
import com.zfsn.visiodroidstudio.node.NodeRuntimeManager
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveButton
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveLoadingIndicator
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveWavyProgressIndicator
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import com.zfsn.visiodroidstudio.ui.screens.SettingsRepository

private const val PREFS_SETTINGS = "VisioDroid_Settings_Prefs"
private const val PREF_ENV_MIRROR_MODE = "acs_env_mirror_mode"
private const val PREF_ENV_CUSTOM_CMDLINE_URL = "acs_env_custom_cmdline_url"
private const val PREF_ENV_CUSTOM_SDK_REPO_URL = "acs_env_custom_sdk_repo_url"
private const val PREF_ENV_CUSTOM_GRADLE_URL = "acs_env_custom_gradle_url"
private const val PREF_ENV_CUSTOM_TERMUX_BASE_URL = "acs_env_custom_termux_base_url"
private const val PREF_ENV_CUSTOM_ACS_MANIFEST_URL = "acs_env_custom_acs_manifest_url"
private const val PREF_ENV_CUSTOM_GITHUB_ACCELERATOR = "acs_env_custom_github_accelerator"
private const val PREF_BACKGROUND_ENV_INSTALL = "background_environment_install_enabled"

private data class RuntimeSettingsSnapshot(
    val customCmdlineUrl: String,
    val customSdkRepoUrl: String,
    val customGradleUrl: String,
    val customTermuxBaseUrl: String,
    val customAcsManifestUrl: String,
    val customGithubAccelerator: String,
    val customNodeSourceUrl: String,
    val nodeAbiInstallMode: String,
    val selectedNodeInstallAbis: Set<String>
)

private data class RuntimeEnvironmentSnapshot(
    val status: AcsEnvironmentStatus,
    val nodeStatus: NodeRuntimeManager.MultiStatus,
    val components: List<EnvironmentComponentManager.Component>
)

private object RuntimeEnvironmentScanCache {
    private val mutex = Mutex()
    @Volatile
    private var snapshot: RuntimeEnvironmentSnapshot? = null
    @Volatile
    private var generation = 0L

    suspend fun get(context: Context, forceRefresh: Boolean = false): RuntimeEnvironmentSnapshot = mutex.withLock {
        if (!forceRefresh) snapshot?.let { return@withLock it }
        val scanGeneration = generation
        val status = AcsEnvironmentManager.status(context)
        val nodeStatus = NodeRuntimeManager.cachedMultiStatus(context, forceRefresh = forceRefresh)
        RuntimeEnvironmentSnapshot(
            status = status,
            nodeStatus = nodeStatus,
            components = EnvironmentComponentManager.components(context, status, nodeStatus)
        ).also { loaded ->
            if (canPublishRuntimeScan(scanGeneration, generation)) snapshot = loaded
        }
    }

    fun invalidate() {
        generation = nextRuntimeScanGeneration(generation)
        snapshot = null
    }
}

private suspend fun scanRuntimeEnvironment(context: Context, forceRefresh: Boolean): RuntimeEnvironmentSnapshot =
    RuntimeEnvironmentScanCache.get(context, forceRefresh)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalEnvironmentScreen(
    installState: TerminalEnvironmentInstallState,
    onBack: () -> Unit,
    onStartInstall: () -> Unit,
    onCancelInstall: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var runtimeSnapshot by remember { mutableStateOf<RuntimeEnvironmentSnapshot?>(null) }
    var runtimeScanState by remember { mutableStateOf<RuntimeScanState>(RuntimeScanState.Loading) }
    var runtimeRefreshing by remember { mutableStateOf(false) }
    var runtimeScanGeneration by remember { mutableStateOf(0L) }
    var pendingDeleteComponent by remember { mutableStateOf<EnvironmentComponentManager.Component?>(null) }
    var deletingComponent by remember { mutableStateOf(false) }
    var confirmFullEnvironmentCleanup by remember { mutableStateOf(false) }
    var clearingFullEnvironment by remember { mutableStateOf(false) }
    var componentManageMessage by remember { mutableStateOf("") }
    var verifyingResources by remember { mutableStateOf(false) }
    var verifyResult by remember { mutableStateOf<BuildResourceVerifier.Result?>(null) }
    var showVerifyDialog by remember { mutableStateOf(false) }
    // 终端 RootFS 是编译环境安装的前置条件：所有脚本都在终端 shell 中执行。
    var terminalInstalled by remember { mutableStateOf(runCatching { com.rk.exec.isTerminalInstalled() }.getOrDefault(false)) }
    var showTerminalRequiredDialog by remember { mutableStateOf(false) }
    var showCoreSheet by remember { mutableStateOf(false) }
    var showCleanupSheet by remember { mutableStateOf(false) }
    var showNodeSheet by remember { mutableStateOf(false) }
    var showPhpSheet by remember { mutableStateOf(false) }
    var showSourceSheet by remember { mutableStateOf(false) }
    // 终端安装前需要初始化 bash 与下载工具；用弹窗展示这一步的进度。
    // UI 展示用的状态：只控制进度对话框显隐。
    var preparingBootstrap by remember { mutableStateOf(false) }
    // 真正用于互斥的标记。Compose 的 remember 委托在闭包重捕获后不可靠，
    // 快速连点会让两次调用同时通过 `if (preparingBootstrap)` 检查，
    // 进而并发进入 prepareBootstrap 并撞上安装器内部的原子锁。
    val bootstrapInFlight = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    var bootstrapStage by remember { mutableIntStateOf(0) }
    var bootstrapError by remember { mutableStateOf<String?>(null) }

    // 引导完成后刷新扫描：此处不能复用下方定义在更后面的 refreshRuntimeSnapshot，
    // 因此独立实现一份等价逻辑。
    fun refreshRuntimeSnapshotAfterBootstrap(forceRefresh: Boolean) {
        val scanGeneration = runtimeScanGeneration
        if (forceRefresh) RuntimeEnvironmentScanCache.invalidate()
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    AcsEnvironmentManager.ensureManagedAapt2ForScan(context)
                    scanRuntimeEnvironment(context, forceRefresh)
                }
            }.onSuccess { loaded ->
                if (!canPublishRuntimeScan(scanGeneration, runtimeScanGeneration)) return@onSuccess
                runtimeSnapshot = loaded
                val readyCount = listOf(
                    loaded.status.javaReady,
                    loaded.status.bashReady,
                    loaded.status.androidSdkReady,
                    loaded.status.gradleReady,
                    loaded.status.aapt2?.canExecute() == true
                ).count { it }
                runtimeScanState = RuntimeScanState.Loaded(
                    readyCount,
                    loaded.components.map { RuntimeComponentStatus(it.id, it.installed) }
                )
            }
        }
    }

    // 统一入口：未装终端 → 引导安装终端；引导未就绪 → 先初始化；就绪 → 打开终端安装。
    fun launchTerminalInstall(target: TerminalInstallLauncher.Target) {
        if (!terminalInstalled) {
            showTerminalRequiredDialog = true
            return
        }
        if (TerminalInstallLauncher.isBootstrapReady(context)) {
            handleInstallOutcome(context, TerminalInstallLauncher.install(context, target)) {
                showTerminalRequiredDialog = true
            }.let { if (it != null) bootstrapError = it }
            return
        }
        // compareAndSet 保证同一时刻只有一个引导流程；重复点击直接忽略。
        if (!bootstrapInFlight.compareAndSet(false, true)) return
        preparingBootstrap = true
        bootstrapStage = 0
        scope.launch {
            try {
                // 引导过程的输出不展示原始日志，只推进阶段文案（纯 UI）。
                val result = TerminalInstallLauncher.prepareBootstrap(context) { line ->
                    val next = bootstrapStageOf(line)
                    if (next > bootstrapStage) bootstrapStage = next
                }
                result
                    .onSuccess {
                        // 引导成功后必须立刻拉起终端，否则用户会停在「引导完成」却什么都不发生。
                        when (val outcome = TerminalInstallLauncher.install(context, target)) {
                            is TerminalInstallLauncher.InstallOutcome.Launched -> Unit
                            is TerminalInstallLauncher.InstallOutcome.TerminalRequired ->
                                showTerminalRequiredDialog = true
                            is TerminalInstallLauncher.InstallOutcome.Failed ->
                                bootstrapError = "【结论】${outcome.title}\n\n【诊断】\n${outcome.detail}"
                        }
                    }
                    .onFailure { error ->
                        bootstrapError = formatBootstrapFailure(context, error)
                    }
            } finally {
                // 无论成功、失败、取消都必须复位，否则后续安装会被永久拦住。
                bootstrapInFlight.set(false)
                preparingBootstrap = false
            }
            runtimeScanGeneration = nextRuntimeScanGeneration(runtimeScanGeneration)
            RuntimeEnvironmentScanCache.invalidate()
            refreshRuntimeSnapshotAfterBootstrap(forceRefresh = true)
        }
    }
    val nodeInstallState by NodeRuntimeBackgroundInstaller.state.collectAsState()
    val phpInstallState by PhpRuntimeBackgroundInstaller.state.collectAsState()
    var nodeInstallWasRunning by remember { mutableStateOf(nodeInstallState.installing) }
    var lastNodeRuntimeLog by remember { mutableStateOf("") }
    var mirrorMode by remember { mutableStateOf(prefs.getString(PREF_ENV_MIRROR_MODE, "domestic") ?: "domestic") }
    var customCmdlineUrl by remember { mutableStateOf(prefs.getString(PREF_ENV_CUSTOM_CMDLINE_URL, null) ?: "https://mirrors.cloud.tencent.com/AndroidSDK/commandlinetools-linux-13114758_latest.zip") }
    var customSdkRepoUrl by remember { mutableStateOf(prefs.getString(PREF_ENV_CUSTOM_SDK_REPO_URL, null) ?: "https://mirrors.cloud.tencent.com/AndroidSDK") }
    var customGradleUrl by remember { mutableStateOf(prefs.getString(PREF_ENV_CUSTOM_GRADLE_URL, null) ?: "https://mirrors.huaweicloud.com/gradle/gradle-8.10.2-bin.zip") }
    var customTermuxBaseUrl by remember { mutableStateOf(prefs.getString(PREF_ENV_CUSTOM_TERMUX_BASE_URL, null) ?: "https://mirrors.ustc.edu.cn/termux/apt/termux-main") }
    var customAcsManifestUrl by remember { mutableStateOf(prefs.getString(PREF_ENV_CUSTOM_ACS_MANIFEST_URL, null) ?: "https://fastly.jsdelivr.net/gh/AndroidCSOfficial/acs-build-system@main/acs-manifest.json") }
    var customGithubAccelerator by remember { mutableStateOf(prefs.getString(PREF_ENV_CUSTOM_GITHUB_ACCELERATOR, null) ?: "https://gh-proxy.com/") }
    var customNodeSourceUrl by remember { mutableStateOf(prefs.getString(NodeRuntimeManager.PREF_MANIFEST_URL, NodeRuntimeManager.DEFAULT_MANIFEST_URL) ?: NodeRuntimeManager.DEFAULT_MANIFEST_URL) }
    var nodeAbiInstallMode by remember { mutableStateOf(prefs.getString("node_runtime_install_abi_mode", "auto") ?: "auto") }
    var selectedNodeInstallAbis by remember {
        mutableStateOf(
            (prefs.getString("node_runtime_install_abis", null)
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it in NodeRuntimeManager.SUPPORTED_ABIS }
                ?.toSet()
                ?: setOf(NodeRuntimeManager.abi()))
        )
    }
    val latestRuntimeSettings = androidx.compose.runtime.rememberUpdatedState(
        RuntimeSettingsSnapshot(
            customCmdlineUrl = customCmdlineUrl,
            customSdkRepoUrl = customSdkRepoUrl,
            customGradleUrl = customGradleUrl,
            customTermuxBaseUrl = customTermuxBaseUrl,
            customAcsManifestUrl = customAcsManifestUrl,
            customGithubAccelerator = customGithubAccelerator,
            customNodeSourceUrl = customNodeSourceUrl,
            nodeAbiInstallMode = nodeAbiInstallMode,
            selectedNodeInstallAbis = selectedNodeInstallAbis
        )
    )
    fun persistRuntimeSettings() {
        val settings = latestRuntimeSettings.value
        SettingsRepository.edit(context) {
            putString(PREF_ENV_CUSTOM_CMDLINE_URL, settings.customCmdlineUrl.trim())
            putString(PREF_ENV_CUSTOM_SDK_REPO_URL, settings.customSdkRepoUrl.trim())
            putString(PREF_ENV_CUSTOM_GRADLE_URL, settings.customGradleUrl.trim())
            putString(PREF_ENV_CUSTOM_TERMUX_BASE_URL, settings.customTermuxBaseUrl.trim())
            putString(PREF_ENV_CUSTOM_ACS_MANIFEST_URL, settings.customAcsManifestUrl.trim())
            putString(PREF_ENV_CUSTOM_GITHUB_ACCELERATOR, settings.customGithubAccelerator.trim())
            putString(NodeRuntimeManager.PREF_MANIFEST_URL, settings.customNodeSourceUrl.trim())
            putString("node_runtime_install_abi_mode", settings.nodeAbiInstallMode)
            putString("node_runtime_install_abis", settings.selectedNodeInstallAbis.joinToString(","))
        }
    }
    DisposableEffect(Unit) {
        onDispose { persistRuntimeSettings() }
    }
    val backgroundInstallEnabled = prefs.getBoolean(PREF_BACKGROUND_ENV_INSTALL, true)
    val installing by installState.installing
    fun invalidateRuntimeSnapshot() {
        runtimeScanGeneration = nextRuntimeScanGeneration(runtimeScanGeneration)
        RuntimeEnvironmentScanCache.invalidate()
    }
    fun refreshRuntimeSnapshot(forceRefresh: Boolean) {
        runtimeScanGeneration = nextRuntimeScanGeneration(runtimeScanGeneration)
        val scanGeneration = runtimeScanGeneration
        if (forceRefresh) RuntimeEnvironmentScanCache.invalidate()
        runtimeRefreshing = runtimeSnapshot != null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val aapt2Changed = AcsEnvironmentManager.ensureManagedAapt2ForScan(context)
                    if (aapt2Changed) RuntimeEnvironmentScanCache.invalidate()
                    scanRuntimeEnvironment(context, forceRefresh || aapt2Changed)
                }
            }
                .onSuccess { snapshot ->
                    if (!canPublishRuntimeScan(scanGeneration, runtimeScanGeneration)) return@onSuccess
                    runtimeSnapshot = snapshot
                    val readyCount = listOf(
                        snapshot.status.javaReady,
                        snapshot.status.bashReady,
                        snapshot.status.androidSdkReady,
                        snapshot.status.gradleReady,
                        snapshot.status.aapt2?.canExecute() == true
                    ).count { ready -> ready }
                    runtimeScanState = RuntimeScanState.Loaded(
                        readyCount,
                        snapshot.components.map { RuntimeComponentStatus(it.id, it.installed) }
                    )
                }
                .onFailure { error ->
                    if (canPublishRuntimeScan(scanGeneration, runtimeScanGeneration)) {
                        runtimeScanState = RuntimeScanState.Error(error.message ?: "运行环境扫描失败")
                    }
                }
            if (canPublishRuntimeScan(scanGeneration, runtimeScanGeneration)) runtimeRefreshing = false
        }
    }

    LaunchedEffect(Unit) {
        PhpRuntimeBackgroundInstaller.refresh(context)
        refreshRuntimeSnapshot(forceRefresh = false)
    }

    // 回到本页时重新判定终端是否已安装（用户可能刚从终端安装页返回）。
    LaunchedEffect(Unit) {
        while (true) {
            terminalInstalled = runCatching { com.rk.exec.isTerminalInstalled() }.getOrDefault(false)
            kotlinx.coroutines.delay(1_500L)
        }
    }

    // 用户从终端安装页返回时刷新环境状态：脚本在终端里执行完毕，
    // 本页需要重新扫描才能真正反映安装结果。
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                invalidateRuntimeSnapshot()
                refreshRuntimeSnapshot(forceRefresh = true)
                PhpRuntimeBackgroundInstaller.refresh(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(installing) {
        if (installing) invalidateRuntimeSnapshot()
        while (installing) {
            kotlinx.coroutines.delay(800L)
            refreshRuntimeSnapshot(forceRefresh = true)
        }
    }

    LaunchedEffect(Unit) {
        var previousInstalling = installing
        snapshotFlow { installing }.collect { currentInstalling ->
            if (didInstallComplete(previousInstalling, currentInstalling)) {
                refreshRuntimeSnapshot(forceRefresh = true)
            }
            previousInstalling = currentInstalling
        }
    }

    LaunchedEffect(nodeInstallState.installing) {
        if (nodeInstallState.installing) invalidateRuntimeSnapshot()
        if (nodeInstallWasRunning && !nodeInstallState.installing) {
            refreshRuntimeSnapshot(forceRefresh = true)
        }
        nodeInstallWasRunning = nodeInstallState.installing
    }

    LaunchedEffect(nodeInstallState.message, nodeInstallState.lastError) {
        val message = nodeInstallState.lastError.ifBlank { nodeInstallState.message }
        if (message.isNotBlank() && message != lastNodeRuntimeLog) {
            lastNodeRuntimeLog = message
        }
    }

    // 组件列表在弹窗中也要使用，因此提升到 Scaffold 之外。
    val runtimeComponents = runtimeSnapshot?.components.orEmpty()
    val coreComponents = remember(runtimeComponents) {
        runtimeComponents.filter { it.installAction == EnvironmentComponentManager.InstallAction.FULL_ENVIRONMENT }
    }
    val nodeComponents = remember(runtimeComponents) {
        runtimeComponents.filter { it.installAction == EnvironmentComponentManager.InstallAction.NODE_RUNTIME }
    }
    val nodeStatus = runtimeSnapshot?.nodeStatus

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "编译环境",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        persistRuntimeSettings()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    scrolledContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "environment-hero") { EnvironmentHeroCard(
                scanState = runtimeScanState,
                installing = installing,
                installProgress = installState.progress.value,
                currentStep = installState.currentStep.value,
                terminalInstalled = terminalInstalled,
                onInstall = {
                    if (!terminalInstalled) {
                        showTerminalRequiredDialog = true
                        return@EnvironmentHeroCard
                    }
                    persistRuntimeSettings()
                    // 默认打开组件菜单，由用户自己选择要装什么，而不是强制全装。
                    launchTerminalInstall(TerminalInstallLauncher.Target.MENU)
                },
                onCancel = onCancelInstall,
                onRetry = { refreshRuntimeSnapshot(forceRefresh = true) },
                onOpenTerminalInstall = {
                    runCatching {
                        context.startActivity(
                            com.zfsn.visiodroidstudio.terminal.TerminalIntents.create(context)
                        )
                    }.onFailure {
                        android.widget.Toast.makeText(
                            context,
                            "无法打开终端：${it.message}",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            ) }

            item(key = "download-source") {
                SourceGroupCard(
                    mode = mirrorMode,
                    onClick = { showSourceSheet = true }
                )
            }

            item(key = "node-runtime") {
                RuntimeGroupCard(
                    icon = Icons.Default.Memory,
                    title = "Node.js Runtime",
                    subtitle = "nodejs-mobile · 按 ABI 安装",
                    ready = nodeStatus?.let { status -> nodeComponents.any { it.installed } } == true,
                    accent = MaterialTheme.colorScheme.secondary,
                    onClick = { showNodeSheet = true }
                )
            }

            item(key = "php-runtime") {
                RuntimeGroupCard(
                    icon = Icons.Default.Code,
                    title = "PHP Runtime",
                    subtitle = "固定可信运行包 · SHA-256 校验",
                    ready = phpInstallState.ready,
                    accent = MaterialTheme.colorScheme.tertiary,
                    onClick = { showPhpSheet = true }
                )
            }

            item(key = "resource-verify") { BuildResourceVerifyCard(
                verifying = verifyingResources,
                result = verifyResult,
                onVerify = { showVerifyDialog = true }
            ) }

            item(key = "core-components") {
                EnvironmentGroupCard(
                    icon = Icons.Default.Build,
                    title = "核心构建环境",
                    subtitle = "JDK · Gradle · SDK · AAPT2 · NDK · CMake",
                    readyCount = coreComponents.count { it.installed },
                    totalCount = coreComponents.size,
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = { showCoreSheet = true }
                )
            }

            item(key = "environment-cleanup") {
                EnvironmentGroupCard(
                    icon = Icons.Default.DeleteSweep,
                    title = "环境残留清理",
                    subtitle = "逐个组件查看并单独清理",
                    readyCount = 0,
                    totalCount = EnvironmentComponentManager.fullEnvironmentCleanupTargets(context).size,
                    accent = MaterialTheme.colorScheme.tertiary,
                    showCountBadge = false,
                    onClick = { showCleanupSheet = true }
                )
            }

            item(key = "duplicate-hint") { DuplicateInstallHint() }

            item(key = "bottom-space") { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (preparingBootstrap) {
        BootstrapProgressDialog(stage = bootstrapStage)
    }

    bootstrapError?.let { detail ->
        ErrorDetailDialog(
            title = "引导环境准备失败",
            detail = detail,
            onDismiss = { bootstrapError = null }
        )
    }

    if (showCoreSheet) {
        CoreEnvironmentSheet(
            components = coreComponents,
            installing = installing || nodeInstallState.installing,
            message = componentManageMessage,
            onDismiss = { showCoreSheet = false },
            onInstallAll = {
                showCoreSheet = false
                launchTerminalInstall(TerminalInstallLauncher.Target.MENU)
            },
            onDeleteComponent = { pendingDeleteComponent = it }
        )
    }

    if (showCleanupSheet) {
        EnvironmentCleanupSheet(
            onDismiss = { showCleanupSheet = false },
            onDeleted = {
                invalidateRuntimeSnapshot()
                refreshRuntimeSnapshot(forceRefresh = true)
            },
            onMessage = { componentManageMessage = it }
        )
    }

    if (showNodeSheet) {
        NodeRuntimeSheet(
            config = NodeSheetConfig(
                sourceUrl = customNodeSourceUrl,
                installMode = nodeAbiInstallMode,
                selectedAbis = selectedNodeInstallAbis
            ),
            installing = nodeInstallState.installing,
            ready = nodeComponents.any { it.installed },
            message = nodeInstallState.lastError.ifBlank { nodeInstallState.message },
            onDismiss = { showNodeSheet = false },
            onConfigChange = { config ->
                customNodeSourceUrl = config.sourceUrl
                nodeAbiInstallMode = config.installMode
                selectedNodeInstallAbis = config.selectedAbis
                persistRuntimeSettings()
            },
            onInstall = {
                showNodeSheet = false
                launchTerminalInstall(TerminalInstallLauncher.Target.NODE)
            }
        )
    }

    if (showPhpSheet) {
        PhpRuntimeSheet(
            installing = phpInstallState.installing,
            ready = phpInstallState.ready,
            message = phpInstallState.lastError.ifBlank { phpInstallState.message },
            onDismiss = { showPhpSheet = false },
            onInstall = {
                showPhpSheet = false
                launchTerminalInstall(TerminalInstallLauncher.Target.PHP)
            }
        )
    }

    if (showSourceSheet) {
        DownloadSourceSheet(
            mode = mirrorMode,
            customCmdlineUrl = customCmdlineUrl,
            customSdkRepoUrl = customSdkRepoUrl,
            customGradleUrl = customGradleUrl,
            customTermuxBaseUrl = customTermuxBaseUrl,
            customAcsManifestUrl = customAcsManifestUrl,
            customGithubAccelerator = customGithubAccelerator,
            onDismiss = { showSourceSheet = false },
            onApply = { config ->
                mirrorMode = config.mode
                customCmdlineUrl = config.cmdlineUrl
                customSdkRepoUrl = config.sdkRepoUrl
                customGradleUrl = config.gradleUrl
                customTermuxBaseUrl = config.termuxBaseUrl
                customAcsManifestUrl = config.acsManifestUrl
                customGithubAccelerator = config.githubAccelerator
                persistRuntimeSettings()
                SettingsRepository.edit(context) { putString(PREF_ENV_MIRROR_MODE, config.mode) }
                showSourceSheet = false
            }
        )
    }

    if (showTerminalRequiredDialog) {
        TerminalRequiredDialog(
            scanning = false,
            onDismiss = { showTerminalRequiredDialog = false },
            onOpenTerminal = {
                showTerminalRequiredDialog = false
                runCatching {
                    context.startActivity(com.zfsn.visiodroidstudio.terminal.TerminalIntents.create(context))
                }
            }
        )
    }

    if (showVerifyDialog) {
        BuildResourceVerifyDialog(
            verifying = verifyingResources,
            result = verifyResult,
            onDismiss = { if (!verifyingResources) showVerifyDialog = false },
            onRunVerify = {
                if (verifyingResources) return@BuildResourceVerifyDialog
                verifyingResources = true
                scope.launch {
                    verifyResult = withContext(Dispatchers.IO) { BuildResourceVerifier.verify(context.applicationContext) }
                    verifyingResources = false
                }
            }
        )
    }

    pendingDeleteComponent?.let { component ->
        AlertDialog(
            onDismissRequest = { if (!deletingComponent) pendingDeleteComponent = null },
            title = { Text("删除 ${component.name}？") },
            text = { Text("将删除：${component.deleteTargets.joinToString("\n") { it.absolutePath }}") },
            confirmButton = {
                TextButton(onClick = {
                    if (deletingComponent) return@TextButton
                    deletingComponent = true
                    scope.launch {
                        try {
                            componentManageMessage = withContext(Dispatchers.IO) {
                                runCatching { EnvironmentComponentManager.delete(component) }
                                    .getOrElse { it.message ?: "删除失败" }
                            }
                            refreshRuntimeSnapshot(forceRefresh = true)
                            pendingDeleteComponent = null
                        } finally {
                            deletingComponent = false
                        }
                    }
                }, enabled = !deletingComponent) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteComponent = null }, enabled = !deletingComponent) { Text("取消") } }
        )
    }

    if (confirmFullEnvironmentCleanup) {
        val cleanupTargets = EnvironmentComponentManager.fullEnvironmentCleanupTargets(context)
        AlertDialog(
            onDismissRequest = { if (!clearingFullEnvironment) confirmFullEnvironmentCleanup = false },
            title = { Text("清理全部环境残留？") },
            text = {
                Text(
                    "将清理当前编辑器私有环境目录：\n" +
                        cleanupTargets.joinToString("\n") { it.absolutePath } +
                        "\n\n清理后需要重新安装编译环境。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (clearingFullEnvironment) return@TextButton
                    clearingFullEnvironment = true
                    scope.launch {
                        try {
                            componentManageMessage = withContext(Dispatchers.IO) {
                                runCatching { EnvironmentComponentManager.clearFullEnvironment(context.applicationContext) }
                                    .getOrElse { it.message ?: "清理失败" }
                            }
                            refreshRuntimeSnapshot(forceRefresh = true)
                            verifyResult = null
                            confirmFullEnvironmentCleanup = false
                        } finally {
                            clearingFullEnvironment = false
                        }
                    }
                }, enabled = !clearingFullEnvironment) { Text("清理") }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmFullEnvironmentCleanup = false },
                    enabled = !clearingFullEnvironment
                ) { Text("取消") }
            }
        )
    }

}

// ════════════════════════════════════════════════════════════════════════════
//  分组入口卡：统一的玻璃质感卡片，点击从底部弹出详情
// ════════════════════════════════════════════════════════════════════════════
@Composable
private fun EnvironmentGroupCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    readyCount: Int,
    totalCount: Int,
    accent: androidx.compose.ui.graphics.Color,
    showCountBadge: Boolean = true,
    onClick: () -> Unit
) {
    val fraction = if (totalCount <= 0) 0f else readyCount.toFloat() / totalCount
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "groupProgress"
    )
    val allReady = totalCount > 0 && readyCount == totalCount

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
        tonalElevation = 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(accent.copy(alpha = 0.14f), androidx.compose.ui.graphics.Color.Transparent)
                    )
                )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp))
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (showCountBadge && allReady) {
                            Spacer(Modifier.width(6.dp))
                            Surface(shape = RoundedCornerShape(6.dp), color = accent.copy(alpha = 0.2f)) {
                                Text(
                                    "就绪",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (showCountBadge && totalCount > 0) {
                        Spacer(Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(accent.copy(alpha = 0.14f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animated)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(accent)
                            )
                        }
                    }
                }
                if (showCountBadge && totalCount > 0) {
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "$readyCount/$totalCount",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (allReady) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.Default.KeyboardArrowRight,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun RuntimeGroupCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    ready: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    EnvironmentGroupCard(
        icon = icon,
        title = title,
        subtitle = subtitle,
        readyCount = if (ready) 1 else 0,
        totalCount = 1,
        accent = accent,
        showCountBadge = false,
        onClick = onClick
    )
}

@Composable
private fun SourceGroupCard(mode: String, onClick: () -> Unit) {
    val label = when (mode) {
        "official" -> "国外官方线路"
        "custom" -> "自定义线路"
        else -> "国内镜像加速"
    }
    EnvironmentGroupCard(
        icon = Icons.Default.Download,
        title = "下载线路",
        subtitle = label,
        readyCount = 1,
        totalCount = 1,
        accent = MaterialTheme.colorScheme.secondary,
        showCountBadge = false,
        onClick = onClick
    )
}

@Composable
private fun DuplicateInstallHint() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Info,
            null,
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            "所有安装都会在终端中执行，可直接查看完整命令行进度",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
        )
    }
}

// ════════════════════════════════════════════════════════════════════════════
//  底部弹窗通用外观
// ════════════════════════════════════════════════════════════════════════════
@Composable
private fun SheetScaffold(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    accent: androidx.compose.ui.graphics.Color,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = accent, modifier = Modifier.size(24.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        content()
    }
}

// ════════════════════════════════════════════════════════════════════════════
//  核心构建环境弹窗
// ════════════════════════════════════════════════════════════════════════════
/**
 * 把引导失败异常格式化为可读的完整诊断文本。
 * 保留异常类型、消息、路径快照与堆栈摘要，便于用户直接反馈问题。
 */
/**
 * 统一处理终端安装结果：成功不提示，终端缺失弹安装引导，
 * 其他失败返回可展开的完整诊断文本（由调用方展示）。
 */
private fun handleInstallOutcome(
    context: Context,
    outcome: TerminalInstallLauncher.InstallOutcome,
    onTerminalRequired: () -> Unit
): String? = when (outcome) {
    is TerminalInstallLauncher.InstallOutcome.Launched -> null
    is TerminalInstallLauncher.InstallOutcome.TerminalRequired -> {
        onTerminalRequired()
        null
    }
    is TerminalInstallLauncher.InstallOutcome.Failed ->
        "【结论】${outcome.title}\n\n【诊断】\n${outcome.detail}"
}

private fun formatBootstrapFailure(context: Context, error: Throwable): String = buildString {
    if (error is TerminalInstallLauncher.BootstrapException) {
        appendLine("【结论】${error.summary}")
        appendLine()
        appendLine("【诊断】")
        appendLine(error.detail.trimEnd())
    } else {
        appendLine("【结论】${error.javaClass.simpleName}: ${error.message}")
        appendLine()
        appendLine("【诊断】")
        appendLine("prefix：${AcsEnvironmentManager.prefixDir(context)}")
        appendLine("bin：${AcsEnvironmentManager.binDir(context)}")
        appendLine()
        appendLine("【堆栈】")
        error.stackTraceToString().lineSequence().take(40).forEach { appendLine(it) }
    }
}

/**
 * 通用错误详情弹窗：支持滚动与一键复制，避免长错误被截断。
 */
@Composable
private fun ErrorDetailDialog(
    title: String,
    detail: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Warning,
                                null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        Text(
                            detail,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            lineHeight = 16.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                                as android.content.ClipboardManager
                            clipboard.setPrimaryClip(
                                android.content.ClipData.newPlainText("$title 诊断", detail)
                            )
                            android.widget.Toast.makeText(
                                context, "诊断信息已复制", android.widget.Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("复制诊断") }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("关闭", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun BootstrapProgressDialog(stage: Int) {
    val stages = listOf(
        "准备 bash 运行环境",
        "下载引导工具",
        "校验工具可用性",
        "完成初始化"
    )
    val clamped = stage.coerceIn(0, stages.lastIndex)
    val targetProgress = (clamped + 1).toFloat() / stages.size
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(500, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "bootstrapProgress"
    )
    val accent = MaterialTheme.colorScheme.primary
    val infinite = rememberInfiniteTransition(label = "bootstrapSpin")
    val glow by infinite.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "bootstrapGlow"
    )

    Dialog(onDismissRequest = {}) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(accent.copy(alpha = glow), Color.Transparent)
                        )
                    )
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Surface(shape = CircleShape, color = accent.copy(alpha = 0.14f), modifier = Modifier.size(84.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Terminal,
                                null,
                                tint = accent,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "正在初始化构建环境",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            "首次使用需要准备终端运行环境",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // 进度条
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(accent.copy(alpha = 0.14f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedProgress)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(accent)
                        )
                    }

                    // 阶段列表
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        stages.forEachIndexed { index, label ->
                            val done = index < clamped
                            val active = index == clamped
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier.size(18.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        done -> Icon(Icons.Default.CheckCircle, null, tint = accent, modifier = Modifier.size(18.dp))
                                        active -> ExpressiveLoadingIndicator(modifier = Modifier.size(16.dp), contained = false)
                                        else -> Icon(
                                            Icons.Default.RadioButtonUnchecked,
                                            null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    label,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = when {
                                        done -> MaterialTheme.colorScheme.onSurfaceVariant
                                        active -> accent
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    }
                                )
                            }
                        }
                    }

                    Text(
                        "请保持页面打开，完成后将自动进入安装",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

private fun bootstrapStageOf(line: String): Int = when {
    line.contains("bash", ignoreCase = true) -> 0
    line.contains("准备引导环境", ignoreCase = true) -> 0
    line.contains("coreutils", true) || line.contains("curl", true) ||
        line.contains("xz", true) || line.contains("unzip", true) ||
        line.contains("tar", true) || line.contains("binutils", true) -> 1
    line.contains("已就绪", true) || line.contains("校验", true) -> 2
    else -> 1
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CoreEnvironmentSheet(
    components: List<EnvironmentComponentManager.Component>,
    installing: Boolean,
    message: String,
    onDismiss: () -> Unit,
    onInstallAll: () -> Unit,
    onDeleteComponent: (EnvironmentComponentManager.Component) -> Unit
) {
    // 必须跳过半展开状态：这些弹窗内容（环境清单、自定义下载源五项配置、
    // Node/PHP 参数）都超过半屏高度，停留在 HALF_EXPANDED 时用户得先上滑
    // 才能看到按钮和后续字段，容易误以为内容缺失。
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        SheetScaffold(
            icon = Icons.Default.Build,
            title = "核心构建环境",
            subtitle = "JDK · Gradle · SDK · AAPT2 · NDK · CMake",
            accent = MaterialTheme.colorScheme.primary
        ) {
            if (message.isNotBlank()) {
                Text(
                    message,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                components.forEach { component ->
                    ComponentSheetRow(
                        component = component,
                        installing = installing,
                        onDelete = { onDeleteComponent(component) }
                    )
                }
            }
            FilledTonalButton(
                onClick = onInstallAll,
                enabled = !installing,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (installing) ExpressiveLoadingIndicator(modifier = Modifier.size(18.dp), contained = false)
                else Icon(Icons.Default.Terminal, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (installing) "正在安装…" else "在终端中安装完整环境", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ComponentSheetRow(
    component: EnvironmentComponentManager.Component,
    installing: Boolean,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (component.installed) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                null,
                modifier = Modifier.size(18.dp),
                tint = if (component.installed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(component.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (component.installed) "已安装" else "缺失",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (component.installed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
                Text(
                    component.path,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDelete,
                enabled = !installing,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    Icons.Default.DeleteOutline,
                    "清理 ${component.name}",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.75f)
                )
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════════
//  环境残留清理弹窗（按项单独清理）
// ════════════════════════════════════════════════════════════════════════════
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EnvironmentCleanupSheet(
    onDismiss: () -> Unit,
    onDeleted: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var targets by remember { mutableStateOf(EnvironmentComponentManager.fullEnvironmentCleanupTargets(context)) }
    var busyPath by remember { mutableStateOf<String?>(null) }
    var pendingTarget by remember { mutableStateOf<File?>(null) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        SheetScaffold(
            icon = Icons.Default.DeleteSweep,
            title = "环境残留清理",
            subtitle = "每个目录可单独清理，清理后需重新安装对应组件",
            accent = MaterialTheme.colorScheme.tertiary
        ) {
            if (targets.isEmpty()) {
                Text(
                    "当前没有可清理的残留目录",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    targets.forEach { target ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.FolderOpen,
                                    null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        target.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        target.absolutePath,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (busyPath == target.absolutePath) {
                                    ExpressiveLoadingIndicator(modifier = Modifier.size(18.dp), contained = false)
                                } else {
                                    TextButton(
                                        onClick = { pendingTarget = target }
                                    ) {
                                        Text("清理", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 二次确认：清理不可撤销，避免误触。
    pendingTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingTarget = null },
            icon = { Icon(Icons.Default.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("确认清理该目录？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(target.name, fontWeight = FontWeight.SemiBold)
                    Text(
                        target.absolutePath,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "清理后需要重新安装对应组件，此操作不可撤销。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingTarget = null
                        busyPath = target.absolutePath
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    if (target.exists()) target.deleteRecursively()
                                }.fold(
                                    onSuccess = { "已清理：${target.name}" },
                                    onFailure = { "清理失败：${it.message ?: it.javaClass.simpleName}" }
                                )
                            }
                            onMessage(result)
                            busyPath = null
                            targets = EnvironmentComponentManager.fullEnvironmentCleanupTargets(context)
                            onDeleted()
                        }
                    }
                ) { Text("确认清理", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingTarget = null }) { Text("取消") }
            }
        )
    }
}

// ════════════════════════════════════════════════════════════════════════════
//  Node.js 弹窗
// ════════════════════════════════════════════════════════════════════════════
private data class NodeSheetConfig(
    val sourceUrl: String,
    val installMode: String,
    val selectedAbis: Set<String>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NodeRuntimeSheet(
    config: NodeSheetConfig,
    installing: Boolean,
    ready: Boolean,
    message: String,
    onDismiss: () -> Unit,
    onConfigChange: (NodeSheetConfig) -> Unit,
    onInstall: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        SheetScaffold(
            icon = Icons.Default.Memory,
            title = "Node.js Runtime",
            subtitle = if (ready) "已就绪" else "未安装",
            accent = MaterialTheme.colorScheme.secondary
        ) {
            Text("下载源", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = config.sourceUrl,
                onValueChange = { onConfigChange(config.copy(sourceUrl = it.trim())) },
                placeholder = { Text("留空使用内置 nodejs-mobile 源") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Text("安装范围", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("auto" to "当前设备", "manual" to "自选 ABI").forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = config.installMode == option.first,
                        onClick = { onConfigChange(config.copy(installMode = option.first)) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                        label = { Text(option.second) }
                    )
                }
            }

            if (config.installMode == "manual") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    NodeRuntimeManager.SUPPORTED_ABIS.forEach { abi ->
                        val selected = abi in config.selectedAbis
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected) config.selectedAbis - abi else config.selectedAbis + abi
                                onConfigChange(config.copy(selectedAbis = next))
                            },
                            label = { Text(abi, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            if (message.isNotBlank()) {
                Text(
                    message,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FilledTonalButton(
                onClick = onInstall,
                enabled = !installing,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (installing) ExpressiveLoadingIndicator(modifier = Modifier.size(18.dp), contained = false)
                else Icon(Icons.Default.Terminal, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (installing) "正在安装…" else "在终端中安装", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════════
//  PHP 弹窗
// ════════════════════════════════════════════════════════════════════════════
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhpRuntimeSheet(
    installing: Boolean,
    ready: Boolean,
    message: String,
    onDismiss: () -> Unit,
    onInstall: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        SheetScaffold(
            icon = Icons.Default.Code,
            title = "PHP Runtime",
            subtitle = if (ready) "已就绪" else "未安装",
            accent = MaterialTheme.colorScheme.tertiary
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("固定可信运行包", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "下载完成后自动进行 SHA-256 校验，不匹配立即中止",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (message.isNotBlank()) {
                Text(
                    message,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onInstall,
                enabled = !installing,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (installing) ExpressiveLoadingIndicator(modifier = Modifier.size(18.dp), contained = false)
                else Icon(Icons.Default.Terminal, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (installing) "正在安装…" else "在终端中安装", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════════
//  下载线路弹窗
// ════════════════════════════════════════════════════════════════════════════
private data class DownloadSourceConfig(
    val mode: String,
    val cmdlineUrl: String,
    val sdkRepoUrl: String,
    val gradleUrl: String,
    val termuxBaseUrl: String,
    val acsManifestUrl: String,
    val githubAccelerator: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadSourceSheet(
    mode: String,
    customCmdlineUrl: String,
    customSdkRepoUrl: String,
    customGradleUrl: String,
    customTermuxBaseUrl: String,
    customAcsManifestUrl: String,
    customGithubAccelerator: String,
    onDismiss: () -> Unit,
    onApply: (DownloadSourceConfig) -> Unit
) {
    var cfg by remember {
        mutableStateOf(
            DownloadSourceConfig(
                mode = mode,
                cmdlineUrl = customCmdlineUrl,
                sdkRepoUrl = customSdkRepoUrl,
                gradleUrl = customGradleUrl,
                termuxBaseUrl = customTermuxBaseUrl,
                acsManifestUrl = customAcsManifestUrl,
                githubAccelerator = customGithubAccelerator
            )
        )
    }

    // 自定义线路下有 5 个地址输入框，半展开高度必然不够，
    // 用户需上滑才能看全「ACS 清单」「GitHub 加速前缀」等字段。
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        SheetScaffold(
            icon = Icons.Default.Download,
            title = "下载线路",
            subtitle = "选择镜像以适配当前网络",
            accent = MaterialTheme.colorScheme.secondary
        ) {
            MirrorModeSelector(mode = cfg.mode, onModeChange = { cfg = cfg.copy(mode = it) })

            if (cfg.mode == "custom") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SourceField("SDK commandline-tools", cfg.cmdlineUrl) { cfg = cfg.copy(cmdlineUrl = it) }
                    SourceField("SDK 仓库基址", cfg.sdkRepoUrl) { cfg = cfg.copy(sdkRepoUrl = it) }
                    SourceField("Gradle 发行包", cfg.gradleUrl) { cfg = cfg.copy(gradleUrl = it) }
                    SourceField("Termux 仓库", cfg.termuxBaseUrl) { cfg = cfg.copy(termuxBaseUrl = it) }
                    SourceField("ACS 清单", cfg.acsManifestUrl) { cfg = cfg.copy(acsManifestUrl = it) }
                    SourceField("GitHub 加速前缀", cfg.githubAccelerator) { cfg = cfg.copy(githubAccelerator = it) }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) { Text("取消") }
                FilledTonalButton(
                    onClick = { onApply(cfg) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) { Text("保存", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun SourceField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    )
}
// ──────────────────────────────────────────────────────────────
//  全新顶部英雄卡片
// ──────────────────────────────────────────────────────────────

@Composable
private fun EnvironmentHeroCard(
    scanState: RuntimeScanState,
    installing: Boolean,
    installProgress: Int,
    currentStep: String,
    terminalInstalled: Boolean,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onOpenTerminalInstall: () -> Unit
) {
    val primary   = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val surface   = MaterialTheme.colorScheme.surfaceContainerHigh

    val loaded = scanState as? RuntimeScanState.Loaded
    val readyCount = loaded?.readyCount ?: 0
    val totalCount = 5
    val animatedProgress by animateFloatAsState(
        targetValue = (readyCount / totalCount.toFloat()).coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "envProgress"
    )

    val allReady = loaded != null && readyCount == totalCount && !installing

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.12f),
                            primary.copy(alpha = 0.00f)
                        ),
                        radius = 600f
                    )
                )
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // ── 标题行 ──
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 图标气泡
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = primary.copy(alpha = 0.16f),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AnimatedContent(
                                targetState = installing,
                                transitionSpec = { VdsMotion.fadeContent },
                                label = "heroIcon"
                            ) { isInstalling ->
                                if (isInstalling) {
                                    ExpressiveLoadingIndicator(
                                        modifier = Modifier.size(28.dp),
                                        color = primary
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.Terminal,
                                        contentDescription = null,
                                        tint = primary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.width(14.dp))

                    Column(Modifier.weight(1f)) {
                        Text(
                            "自托管构建环境",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            "JDK · SDK · NDK · Gradle",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.65f)
                        )
                    }

                    if (loaded != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (allReady) primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    "$readyCount",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (allReady) primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "/ $totalCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // ── 进度条区 ──
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExpressiveWavyProgressIndicator(
                        progress = {
                            if (loaded == null && !installing) 0f
                            else if (installing) (installProgress / 100f).coerceIn(0f, 1f)
                            else animatedProgress
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        color = primary,
                        trackColor = primary.copy(alpha = 0.14f)
                    )
                    // 当前步骤文字
                    AnimatedContent(
                        targetState = when (scanState) {
                            RuntimeScanState.Loading -> "正在扫描运行环境"
                            is RuntimeScanState.Error -> "扫描失败：${scanState.message}"
                            is RuntimeScanState.Loaded -> when {
                                !terminalInstalled -> "先安装终端 RootFS，才能安装编译环境"
                                installing -> currentStep
                                allReady -> "所有组件已就绪"
                                else -> "部分组件未安装"
                            }
                        },
                        transitionSpec = { VdsMotion.fadeContent },
                        label = "stepText"
                    ) { step ->
                        Text(
                            step,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // ── 按钮行 ──
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = when {
                            scanState is RuntimeScanState.Error -> onRetry
                            !terminalInstalled -> onOpenTerminalInstall
                            else -> onInstall
                        },
                        enabled = scanState !is RuntimeScanState.Loading && !installing,
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = primary,
                            contentColor = onPrimary,
                            disabledContainerColor = primary.copy(alpha = 0.45f),
                            disabledContentColor = onPrimary.copy(alpha = 0.55f)
                        )
                    ) {
                        Icon(
                            when {
                                scanState is RuntimeScanState.Error -> Icons.Default.Refresh
                                !terminalInstalled -> Icons.Default.Terminal
                                else -> Icons.Default.Download
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                scanState is RuntimeScanState.Loading -> "扫描中…"
                                scanState is RuntimeScanState.Error -> "重试扫描"
                                installing -> "安装中…"
                                !terminalInstalled -> "先安装终端"
                                allReady -> "重新安装"
                                else -> "下载并安装"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // 中断按钮（仅安装中显示）
                    if (installing) {
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier.height(50.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("中断", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun BuildResourceVerifyCard(
    verifying: Boolean,
    result: BuildResourceVerifier.Result?,
    onVerify: () -> Unit
) {
    val ok = result?.allOk == true
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = (if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary).copy(alpha = 0.14f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (ok) Icons.Default.CheckCircle else Icons.Default.TaskAlt,
                            null,
                            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("构建环境检测", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        result?.let { it.summary() } ?: "逐项检查 JDK、Gradle、SDK、AAPT2、NDK、CMake 与 Node 运行时",
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            result == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            ok -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.error
                        }
                    )
                }
            }
            FilledTonalButton(onClick = onVerify, enabled = !verifying, modifier = Modifier.fillMaxWidth()) {
                if (verifying) ExpressiveLoadingIndicator(modifier = Modifier.size(18.dp), contained = false)
                else Icon(Icons.Default.CheckCircle, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (verifying) "正在检测" else "打开检测面板")
            }
        }
    }
}
// ════════════════════════════════════════════════════════════════════════════
//  构建资源检测弹窗
//  - 逐项扫描带进度动画，全部通过后切换为“一切正常”的完成态
//  - 检测结果按通过/缺失分组，失败项可展开查看路径与原因
// ════════════════════════════════════════════════════════════════════════════
// ════════════════════════════════════════════════════════════════════════════
//  终端缺失拦截弹窗
//  - 编译环境安装依赖终端 shell，RootFS 未就绪时先引导安装终端
// ════════════════════════════════════════════════════════════════════════════
@Composable
private fun TerminalRequiredDialog(
    scanning: Boolean,
    onDismiss: () -> Unit,
    onOpenTerminal: () -> Unit
) {
    val pulse by rememberInfiniteTransition(label = "terminalPulse").animateFloat(
        initialValue = 0.8f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "terminalPulseAlpha"
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                                androidx.compose.ui.graphics.Color.Transparent
                            )
                        )
                    )
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
                    modifier = Modifier.size(76.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Terminal,
                            null,
                            modifier = Modifier.size(34.dp).alpha(pulse),
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
                Text(
                    "需要先安装终端",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    "编译环境的下载、校验与解包都在终端 shell 中执行。请先安装终端 RootFS，返回后即可继续安装 JDK、SDK、Gradle、Node.js 与 PHP。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = onOpenTerminal,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.Terminal, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("去安装终端", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) { Text("稍后") }
                }
            }
        }
    }
}

@Composable
private fun BuildResourceVerifyDialog(
    verifying: Boolean,
    result: BuildResourceVerifier.Result?,
    onDismiss: () -> Unit,
    onRunVerify: () -> Unit
) {
    val okCount = result?.okCount ?: 0
    val total = result?.items?.size ?: 0
    val allOk = result?.allOk == true

    // 阶段由数据直接推导，不做延迟切换：
    // 之前的延迟会让「扫描中」与「结论」短暂共存，导致通过项与失败项重叠。
    val stage = when {
        verifying -> VerifyStage.SCANNING
        result == null -> VerifyStage.IDLE
        allOk -> VerifyStage.PASSED
        else -> VerifyStage.FAILED
    }

    val progress by animateFloatAsState(
        targetValue = if (total == 0) 0f else okCount.toFloat() / total,
        animationSpec = tween(durationMillis = 400),
        label = "verifyProgress"
    )

    Dialog(onDismissRequest = { if (!verifying) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                VerifyStageHeader(stage = stage, okCount = okCount, total = total)
                Spacer(Modifier.height(18.dp))

                // 中部内容互斥：扫描中只显示进度条，出结果后只显示一个列表。
                // 用 AnimatedContent 交叉淡入，容器高度随内容收缩，不留空白。
                AnimatedContent(
                    targetState = stage,
                    transitionSpec = {
                        fadeIn(tween(220)).togetherWith(fadeOut(tween(120)))
                    },
                    label = "verifyBody"
                ) { current ->
                    when (current) {
                        VerifyStage.IDLE, VerifyStage.SCANNING -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ExpressiveWavyProgressIndicator(
                                    progress = { if (verifying) progress.coerceAtMost(0.98f) else 0f },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                )
                                Text(
                                    if (verifying) "正在检查 JDK、Gradle、SDK、AAPT2、NDK、CMake 与 Node 运行时…"
                                    else "点击开始检测，确认编译链路是否完整",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        VerifyStage.PASSED -> {
                            VerifyItemList(
                                items = result?.items?.filter { it.ok }.orEmpty(),
                                ok = true,
                                maxHeight = 260.dp
                            )
                        }
                        VerifyStage.FAILED -> {
                            VerifyItemList(
                                items = result?.items?.filterNot { it.ok }.orEmpty(),
                                ok = false,
                                maxHeight = 300.dp
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (stage) {
                        VerifyStage.IDLE, VerifyStage.FAILED -> {
                            FilledTonalButton(
                                onClick = onRunVerify,
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(Icons.Default.Refresh, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (stage == VerifyStage.FAILED) "重新检测" else "开始检测",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) { Text("关闭") }
                        }
                        VerifyStage.PASSED -> {
                            FilledTonalButton(
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("完成", fontWeight = FontWeight.Bold)
                            }
                        }
                        VerifyStage.SCANNING -> {
                            OutlinedButton(
                                onClick = {},
                                enabled = false,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) { Text("检测中…") }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 检测结果列表：一次只渲染一个列表（全部通过项或全部缺失项），
 * 两类内容永远不会同时出现，从根本上避免条目重叠。
 */
@Composable
private fun VerifyItemList(
    items: List<BuildResourceVerifier.Item>,
    ok: Boolean,
    maxHeight: androidx.compose.ui.unit.Dp
) {
    val accent = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    if (items.isEmpty()) {
        Text(
            if (ok) "没有需要展示的条目" else "未发现异常项",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = accent.copy(alpha = 0.08f),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.16f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(if (ok) 6.dp else 12.dp)
        ) {
            items.forEach { item ->
                if (ok) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.CheckCircle, null,
                            modifier = Modifier.size(15.dp),
                            tint = accent
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            item.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    ResourceVerifyRow(item)
                }
            }
        }
    }
}

private enum class VerifyStage { IDLE, SCANNING, PASSED, FAILED }

@Composable
private fun VerifyStageHeader(stage: VerifyStage, okCount: Int, total: Int) {
    val accent = when (stage) {
        VerifyStage.PASSED -> MaterialTheme.colorScheme.primary
        VerifyStage.FAILED -> MaterialTheme.colorScheme.error
        VerifyStage.SCANNING, VerifyStage.IDLE -> MaterialTheme.colorScheme.primary
    }
    Surface(
        shape = CircleShape,
        color = accent.copy(alpha = 0.14f),
        modifier = Modifier.size(76.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = stage,
                transitionSpec = {
                    fadeIn(tween(260)).togetherWith(fadeOut(tween(160)))
                },
                label = "verifyStageIcon"
            ) { current ->
                when (current) {
                    VerifyStage.SCANNING -> ExpressiveLoadingIndicator(
                        modifier = Modifier.size(34.dp),
                        color = accent
                    )
                    VerifyStage.IDLE -> Icon(
                        Icons.Default.CheckCircle,
                        null,
                        modifier = Modifier.size(34.dp),
                        tint = accent
                    )
                    VerifyStage.PASSED -> Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(38.dp), tint = accent)
                    VerifyStage.FAILED -> Icon(Icons.Default.Warning, null, modifier = Modifier.size(34.dp), tint = accent)
                }
            }
        }
    }
    Spacer(Modifier.height(2.dp))
    // 标题与副标题一起做淡入淡出，主色随阶段过渡，避免文字硬切。
    val titleColor by animateColorAsState(
        targetValue = when (stage) {
            VerifyStage.FAILED -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(360),
        label = "verifyTitleColor"
    )
    // 只用淡入淡出，不加位移：位移会在切换瞬间让文字与图标挤在一起。
    androidx.compose.animation.AnimatedContent(
        targetState = stage,
        transitionSpec = {
            fadeIn(tween(280)).togetherWith(fadeOut(tween(180)))
        },
        label = "verifyText"
    ) { current ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = when (current) {
                    VerifyStage.IDLE -> "构建环境检测"
                    VerifyStage.SCANNING -> "正在检测"
                    VerifyStage.PASSED -> "一切正常"
                    VerifyStage.FAILED -> "检测发现问题"
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                color = titleColor
            )
            Text(
                text = when (current) {
                    VerifyStage.IDLE -> "确认编译链路组件是否齐全"
                    VerifyStage.SCANNING -> if (total == 0) "正在读取环境信息…" else "已完成 $okCount / $total"
                    VerifyStage.PASSED -> "$okCount 项组件全部就绪，可以开始编译打包"
                    VerifyStage.FAILED -> "${total - okCount} 项缺失或异常，展开查看原因"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ResourceVerifyRow(item: BuildResourceVerifier.Item) {
    val color = if (item.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            if (item.ok) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            null,
            modifier = Modifier.size(18.dp),
            tint = color
        )
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = color)
            Text(item.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(item.path, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun NodeRuntimeSourceHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("知道了") }
        },
        title = { Text("Node.js runtime 下载源说明") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("留空使用内置固定源：nodejs-mobile v18.20.4 Android zip。", style = MaterialTheme.typography.bodySmall)
                Text("内置源地址：GitHub 官方 nodejs-mobile v18.20.4（开源版已移除私有地址，见 docs/RUNTIME_HOSTING.md）", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                Text("备用源地址：https://github.com/nodejs-mobile/nodejs-mobile/releases/download/v18.20.4/nodejs-mobile-v18.20.4-android.zip", style = MaterialTheme.typography.bodySmall)
                Text("自定义源支持 manifest JSON、直接 zip/7z、包含 {arch}/{abi} 的模板地址。", style = MaterialTheme.typography.bodySmall)
                Text("nodejs-mobile runtime 需要包含 bin/<abi>/libnode.so。", style = MaterialTheme.typography.bodySmall)
                Text("VDS native so 依赖按 ABI 单独下载：vds-native-arm64-v8a.zip、vds-native-armeabi-v7a.zip、vds-native-x86_64.zip。", style = MaterialTheme.typography.bodySmall)
                Text("模板地址可包含 {arch} 或 {abi}；{arch} 会替换成 arm64、arm 或 x86_64。", style = MaterialTheme.typography.bodySmall)
                Text("manifest JSON 规则：地址以 .json 结尾，并返回 packages 数组。每项包含 version、abi、url、archiveType，可选 sha256。", style = MaterialTheme.typography.bodySmall)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MirrorModeSelector(mode: String, onModeChange: (String) -> Unit) {
    val options = listOf("domestic" to "国内", "official" to "国外", "custom" to "自定义")
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = mode == option.first,
                onClick = { onModeChange(option.first) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                label = { Text(option.second) }
            )
        }
    }
}