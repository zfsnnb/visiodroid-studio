package com.rk.editor

import com.rk.extension.api.XedExtensionPoint
import com.rk.file.FileObject
import com.rk.icons.Icon
import com.rk.settings.Preference
import io.github.rosemoe.sora.lang.format.Formatter
import io.github.rosemoe.sora.widget.CodeEditor

/**
 * 格式化器注册表。
 *
 * 原封搬迁自 Xed-Editor `core/main/.../editor/Formatters.kt`，
 * 仅把上游 `Settings.formatters`（可拖拽排序的格式化器优先级串）替换为
 * [Preference] 中的同名键，默认仅启用 LSP。
 *
 * LSP 侧用途：连接成功后若首选格式化器是 LSP 且服务器支持 formatting，
 * 就清空编辑器自带的 `formatterProvider`，让格式化走 LSP。
 */
abstract class FormatterProvider {
    abstract val id: String
    abstract val label: String
    abstract val supportedExtensions: List<String>
    abstract val icon: Icon?

    open fun getFormatter(): Formatter? {
        return null
    }

    open fun getFormatter(fileObject: FileObject?): Formatter? {
        return getFormatter()
    }

    open fun getFormatter(editor: CodeEditor, fileObject: FileObject?): Formatter? {
        return getFormatter(fileObject)
    }
}

sealed class FormatterSource {
    data object LSP : FormatterSource()

    data class EXTENSION(val provider: FormatterProvider) : FormatterSource()
}

object Formatters {
    const val LSP_FORMATTER_ID = "lsp"

    /** 格式化器优先级串（`|` 分隔的 id 列表）。 */
    private const val FORMATTERS_ORDER_KEY = "formatters"
    private const val DEFAULT_FORMATTERS_ORDER = LSP_FORMATTER_ID

    private val _providers = mutableListOf<FormatterProvider>()
    val providers: List<FormatterProvider>
        get() = _providers.toList()

    private val formattersOrder: String
        get() = Preference.getString(FORMATTERS_ORDER_KEY, DEFAULT_FORMATTERS_ORDER)

    @XedExtensionPoint
    fun registerFormatter(provider: FormatterProvider) {
        if (!_providers.contains(provider)) {
            _providers.add(provider)
        }
    }

    @XedExtensionPoint
    fun unregisterFormatter(provider: FormatterProvider) {
        _providers.remove(provider)
    }

    fun getSourceForId(id: String): FormatterSource? {
        if (id == LSP_FORMATTER_ID) return FormatterSource.LSP

        providers
            .find { it.id == id }
            ?.also {
                return FormatterSource.EXTENSION(it)
            }
        return null
    }

    fun getIdOf(source: FormatterSource): String {
        return when (source) {
            is FormatterSource.LSP -> LSP_FORMATTER_ID
            is FormatterSource.EXTENSION -> source.provider.id
        }
    }

    fun isProviderEnabled(provider: FormatterProvider): Boolean {
        return Preference.getBoolean("formatter_${provider.id}", true)
    }

    fun setProviderEnabled(formatter: FormatterProvider, enabled: Boolean) {
        Preference.setBoolean("formatter_${formatter.id}", enabled)
    }

    fun getPreferredSourceForFile(file: FileObject): FormatterSource? {
        val formatterIds = formattersOrder.split("|").toTypedArray()
        val formatters = formatterIds.mapNotNull { id -> getSourceForId(id) }

        for (formatterType in formatters) {
            when (formatterType) {
                is FormatterSource.LSP -> if (isLspFormatterEnabled()) return formatterType
                is FormatterSource.EXTENSION -> {
                    val formatter = formatterType.provider
                    val fileExt = file.getExtension()
                    val isSupported = formatter.supportedExtensions.contains(fileExt)
                    val isEnabled = isProviderEnabled(formatter)

                    if (isSupported && isEnabled) return formatterType
                }
            }
        }

        return null
    }

    fun getPreferredSourceForNonLspFile(file: FileObject): FormatterSource.EXTENSION? {
        val formatterIds = formattersOrder.split("|").toTypedArray()
        val formatters = formatterIds.mapNotNull { id -> getSourceForId(id) }

        for (formatterType in formatters) {
            if (formatterType is FormatterSource.EXTENSION) {
                val formatter = formatterType.provider
                val fileExt = file.getExtension()
                val isSupported = formatter.supportedExtensions.contains(fileExt)
                val isEnabled = isProviderEnabled(formatter)

                if (isSupported && isEnabled) return formatterType
            }
        }

        return null
    }

    fun isLspFormatterEnabled(): Boolean {
        return Preference.getBoolean("formatter_$LSP_FORMATTER_ID", true)
    }

    fun setLspFormatterEnabled(enabled: Boolean) {
        Preference.setBoolean("formatter_$LSP_FORMATTER_ID", enabled)
    }
}
