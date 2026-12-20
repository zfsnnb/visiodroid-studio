package com.zfsn.visiodroidstudio.ui.editor.plugin

import android.content.Context
import android.content.Intent
import android.text.method.LinkMovementMethod
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.noties.markwon.Markwon
import io.noties.markwon.ext.tables.TablePlugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PLUGIN_DOC_ASSET = "docs/plugin-development.md"
private const val PLUGIN_DOC_FILE_NAME = "VisioDroidStudio-插件开发指南.md"

private fun readBundledPluginDoc(context: Context): String =
    runCatching {
        context.assets.open(PLUGIN_DOC_ASSET).bufferedReader().use { it.readText() }
    }.getOrElse {
        "# 插件开发指南\n\n文档资源加载失败：${it.message ?: "未知错误"}"
    }

/**
 * 插件开发文档页。
 *
 * 顶栏采用官方推荐的 Scaffold + TopAppBar 结构：正文由 innerPadding 约束在顶栏下方，
 * 顶栏容器色固定为 surface（scrolledContainerColor 同色），滚动内容不会透出到标题区。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginMarkdownDocsScreen(
    onBack: () -> Unit,
    onNotify: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val markdown = remember(context) { readBundledPluginDoc(context) }
    val markwon = remember(context) {
        Markwon.builder(context)
            .usePlugin(TablePlugin.create(context))
            .build()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val written = withContext(Dispatchers.IO) {
                    runCatching {
                        val stream = context.contentResolver.openOutputStream(uri)
                            ?: return@runCatching false
                        stream.bufferedWriter().use { writer -> writer.write(markdown) }
                        true
                    }.getOrDefault(false)
                }
                onNotify(if (written) "已导出 Markdown 文档" else "导出失败，请检查存储权限")
            }
        }
    }

    val shareDocument: () -> Unit = {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, PLUGIN_DOC_FILE_NAME)
            putExtra(Intent.EXTRA_TEXT, markdown)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "分享开发文档"))
        }.onFailure {
            onNotify("没有可用的分享应用")
        }
        Unit
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            PLUGIN_DOC_FILE_NAME,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "Markdown · ${markdown.length} 字符",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = shareDocument) {
                        Icon(Icons.Filled.Share, contentDescription = "分享文档")
                    }
                    IconButton(onClick = { exportLauncher.launch(PLUGIN_DOC_FILE_NAME) }) {
                        Icon(Icons.Filled.FileDownload, contentDescription = "导出 Markdown")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
        ) {
            MarkdownContent(markdown = markdown, markwon = markwon)
        }
    }
}

@Composable
private fun MarkdownContent(markdown: String, markwon: Markwon) {
    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val linkColor = MaterialTheme.colorScheme.primary.toArgb()
    val density = LocalContext.current.resources.displayMetrics.density

    key(markdown, textColor, linkColor) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { context ->
                ScrollView(context).apply {
                    isFillViewport = false
                    addView(
                        TextView(context).apply {
                            setTextIsSelectable(true)
                            isClickable = true
                            linksClickable = true
                            movementMethod = LinkMovementMethod.getInstance()
                            textSize = 15f
                            setLineSpacing(0f, 1.28f)
                            setPadding(
                                (20 * density).toInt(),
                                (16 * density).toInt(),
                                (20 * density).toInt(),
                                (72 * density).toInt(),
                            )
                        },
                        android.view.ViewGroup.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                        ),
                    )
                }
            },
            update = { scrollView ->
                val view = scrollView.getChildAt(0) as? TextView ?: return@AndroidView
                view.setTextColor(textColor)
                view.setLinkTextColor(linkColor)
                markwon.setMarkdown(view, markdown)
            },
        )
    }
}
