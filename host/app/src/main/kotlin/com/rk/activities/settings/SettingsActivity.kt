package com.rk.activities.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.rk.theme.XedTheme
import java.lang.ref.WeakReference

/**
 * LSP 设置页承载 Activity。
 *
 * 结构对齐 Xed-Editor `core/main/.../activities/settings/SettingsActivity.kt`：
 * - 通过 `intent` 的 `"route"` extra 完成深链跳转（`LspConnector` 连接失败时使用）
 * - 暴露 [snackbarHostStateRef] 供 `LspServerDetail` 显示「需要重启服务器」提示
 *
 * VDS 的主设置界面是 Compose 内部路由（`SettingsScreen.kt`），LSP 的四个页面
 * 走 Navigation Compose（上游原样实现），因此单独用一个 Activity 承载，
 * 由 VDS 设置页的「LSP」分类卡片启动。
 */
class SettingsActivity : ComponentActivity() {

    companion object {
        private var activityRef = WeakReference<SettingsActivity?>(null)
        var instance: SettingsActivity?
            get() = activityRef.get()
            private set(value) {
                activityRef = WeakReference(value)
            }

        /** Intent extra：启动后立即跳转到的路由。 */
        const val EXTRA_ROUTE = "route"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        instance = this
        enableEdgeToEdge()
        // Match the in-app settings AnimatedContent transition when this
        // legacy host is opened from the main settings list.
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        setContent {
            XedTheme {
                val navController = rememberNavController()
                settingsNavController = WeakReference(navController)

                val snackbarHostState = remember { SnackbarHostState() }
                LaunchedEffect(snackbarHostState) { snackbarHostStateRef = WeakReference(snackbarHostState) }

                Scaffold(
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                ) { padding ->
                    Surface(modifier = Modifier.fillMaxSize().padding(paddingValues = padding)) {
                        SettingsNavHost(navController = navController)
                    }
                }

                LaunchedEffect(intent) {
                    intent.getStringExtra(EXTRA_ROUTE)?.let { route ->
                        if (route != SettingsRoutes.LspSettings.route) {
                            navController.navigate(route)
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }
}

/** 设置页 Snackbar 引用。原封搬迁自上游同名全局变量。 */
var snackbarHostStateRef: WeakReference<SnackbarHostState?> = WeakReference(null)

/** 设置页 NavController 引用。原封搬迁自上游同名全局变量。 */
var settingsNavController: WeakReference<androidx.navigation.NavController?> = WeakReference(null)
