package com.zfsn.visiodroidstudio

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.zfsn.visiodroidstudio.ui.editor.EditorLanguageManager
import com.zfsn.visiodroidstudio.ads.AdsRuntime
import com.zfsn.visiodroidstudio.ui.editor.PreviewSnapshotCoordinator
import com.zfsn.visiodroidstudio.ui.editor.node.NodeHttpReadinessProbe
import com.zfsn.visiodroidstudio.ui.editor.node.NodeProcess
import com.zfsn.visiodroidstudio.ui.editor.node.NodeTargetStore
import com.zfsn.visiodroidstudio.update.UpdateDownloadCoordinator
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class VisioDroidStudioApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && Application.getProcessName() != packageName) return
        val targetStore = NodeTargetStore(filesDir)
        val targetSnapshot = targetStore.read()
        val persistedTarget = targetSnapshot.recoverableTarget
        val leaseActiveTarget = targetSnapshot.activeTarget()
        val identityConfirmed = leaseActiveTarget == null && persistedTarget
            ?.takeIf { it.runMode == NodeProcess.MODE_SERVER }
            ?.let { target ->
                NodeHttpReadinessProbe.isReady(
                    "127.0.0.1",
                    target.identity.port,
                    NodeHttpReadinessProbe.expectedBody(target.identity, target.generation),
                )
            } == true
        val activeTarget = leaseActiveTarget ?: targetSnapshot.activeTarget(identityConfirmed = identityConfirmed)
        if (activeTarget == null && persistedTarget != null) {
            targetStore.reclaimExpired(expectedGeneration = persistedTarget.generation)
        }
        val activeSnapshot = activeTarget?.identity?.snapshotGeneration?.takeIf { it > 0L }
        val activeGenerations = listOfNotNull(activeSnapshot).toSet()
        PreviewSnapshotCoordinator.recover(cacheDir, activeGenerations)
        Thread { UpdateDownloadCoordinator.cleanupCachedUpdates(applicationContext) }.start()
        com.rk.VdsTerminalAdapter.initialize(this)
        com.rk.lsp.LspInitializer.initialize(this)
        EditorLanguageManager.prewarm(this)
        GlobalCrashReporter.install(this)
        AdsRuntime.update(this)
        prewarmMcpKtorClasses()
    }

    private fun prewarmMcpKtorClasses() {
        Thread {
            try {
                Class.forName("io.ktor.server.cio.CIO")
                Class.forName("io.ktor.server.engine.EmbeddedServer")
                Class.forName("io.ktor.server.application.Application")
                Class.forName("io.ktor.utils.io.CoroutineDispatchers")
                Class.forName("io.ktor.server.routing.Routing")
                Class.forName("io.ktor.server.sse.SSE")
                Class.forName("io.modelcontextprotocol.kotlin.sdk.server.Server")
                Class.forName("io.modelcontextprotocol.kotlin.sdk.server.mcpStreamableHttp")
                android.util.Log.i("MCP", "Ktor CIO 类预热完成")
            } catch (e: Throwable) {
                android.util.Log.w("MCP", "类预热跳过: ${e::class.java.name}")
            }
        }.start()
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(100L * 1024 * 1024)
                    .build()
            }
            .build()
}
