package com.rk.activities.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.activity.compose.BackHandler
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.rk.lsp.LspRegistry
import com.rk.settings.editor.EditorIntelligenceSettings
import com.rk.settings.lsp.LspInitializationOptions
import com.rk.settings.lsp.LspServerDetail
import com.rk.settings.lsp.LspServerLogs
import com.rk.settings.lsp.LspSettings
import com.rk.resources.withSimplifiedChineseResources
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import java.lang.ref.WeakReference

/**
 * Embeds the language-server settings in the VDS settings route instead of
 * opening a visually different Activity. Root back is handled by the parent
 * settings page; detail-page back is handled by this NavHost.
 */
@Composable
fun EmbeddedLspSettingsHost(onRootBack: () -> Unit) {
    val navController = androidx.navigation.compose.rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(navController, snackbarHostState) {
        settingsNavController = WeakReference(navController)
        snackbarHostStateRef = WeakReference(snackbarHostState)
    }

    BackHandler {
        if (!navController.popBackStack()) onRootBack()
    }

    SettingsNavHost(navController)
}

/**
 * LSP 设置页的导航图。
 *
 * 四条路由的注册方式、参数名与目标 Composable 与 Xed-Editor
 * `core/main/.../activities/settings/SettingsNavHost.kt:70-99` 完全一致。
 */
@Composable
fun SettingsNavHost(navController: NavHostController) {
    val context = LocalContext.current
    val chineseContext = remember(context) { context.withSimplifiedChineseResources() }
    CompositionLocalProvider(
        LocalContext provides chineseContext,
        LocalConfiguration provides chineseContext.resources.configuration,
        LocalResources provides chineseContext.resources,
    ) {
      NavHost(
          navController = navController,
          startDestination = SettingsRoutes.LspSettings.route,
          enterTransition = { VdsMotion.fadeEnter },
          exitTransition = { VdsMotion.fadeExit },
          popEnterTransition = { VdsMotion.fadeEnter },
          popExitTransition = { VdsMotion.fadeExit },
      ) {
        composable(SettingsRoutes.LspSettings.route) { LspSettings(navController) }
        composable(
            "${SettingsRoutes.LspServerDetail.route}/{serverId}",
            arguments = listOf(navArgument("serverId", builder = { type = NavType.StringType })),
        ) { backStackEntry ->
            val serverId = backStackEntry.arguments?.getString("serverId")!!
            val server = LspRegistry.getForId(serverId) ?: return@composable
            LspServerDetail(navController, server)
        }
        composable(
            "${SettingsRoutes.LspInitializationOptions.route}/{serverId}",
            arguments = listOf(navArgument("serverId", builder = { type = NavType.StringType })),
        ) { backStackEntry ->
            val serverId = backStackEntry.arguments?.getString("serverId")!!
            val server = LspRegistry.getForId(serverId) ?: return@composable
            LspInitializationOptions(server)
        }
        composable(
            "${SettingsRoutes.LspServerLogs.route}/{serverId}/{instanceId}",
            arguments =
                listOf(
                    navArgument("serverId", builder = { type = NavType.StringType }),
                    navArgument("instanceId", builder = { type = NavType.StringType }),
                ),
        ) { backStackEntry ->
            val serverId = backStackEntry.arguments?.getString("serverId")!!
            val server = LspRegistry.getForId(serverId) ?: return@composable
            val instanceId = backStackEntry.arguments?.getString("instanceId")!!
            LspServerLogs(server, instanceId)
        }
        composable(SettingsRoutes.EditorIntelligence.route) { EditorIntelligenceSettings() }
      }
    }
}

/** 便于非 Compose 侧读取当前 NavController。 */
val currentSettingsNavController: NavController?
    get() = settingsNavController.get()
