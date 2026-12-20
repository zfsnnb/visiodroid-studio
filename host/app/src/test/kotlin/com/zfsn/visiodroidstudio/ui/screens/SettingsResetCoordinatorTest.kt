package com.zfsn.visiodroidstudio.ui.screens

import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsResetCoordinatorTest {
    private val sourceRoot = File(System.getProperty("user.dir")).let { root ->
        if (File(root, "src/main/kotlin").isDirectory) File(root, "src/main/kotlin")
        else File(root, "app/src/main/kotlin")
    }

    @Test
    fun resetConfirmationUsesConciseActionLabel() {
        val source = File(sourceRoot, "com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt").readText()

        assertTrue(source.contains("}) { Text(\"恢复\") }"))
        assertFalse(source.contains("Text(\"确认恢复\")"))
    }

    @Test
    fun persistenceFailureSkipsEveryRuntimeSideEffect() {
        var sideEffects = 0
        val result = SettingsResetCoordinator.run(
            persist = { false },
            sideEffects = listOf(SettingsResetFailureDomain.THEME_RUNTIME to { sideEffects++ }),
        )

        assertEquals(SettingsResetResult.PersistenceFailure, result)
        assertEquals(0, sideEffects)
    }

    @Test
    fun successfulPersistenceReportsAllFailedRuntimeDomains() {
        val result = SettingsResetCoordinator.run(
            persist = { true },
            sideEffects = listOf(
                SettingsResetFailureDomain.THEME_RUNTIME to { error("theme") },
                SettingsResetFailureDomain.KEEP_ALIVE to {},
                SettingsResetFailureDomain.BACKUP to { error("backup") },
            ),
        )

        assertEquals(
            SettingsResetResult.PartialFailure(
                setOf(SettingsResetFailureDomain.THEME_RUNTIME, SettingsResetFailureDomain.BACKUP)
            ),
            result,
        )
    }

    @Test
    fun consecutiveResetsExecuteSerially() {
        val executor = Executors.newFixedThreadPool(2)
        val firstEntered = CountDownLatch(1)
        val releaseFirst = CountDownLatch(1)
        val order = mutableListOf<String>()
        val first = executor.submit {
            SettingsResetCoordinator.run(
                persist = {
                    synchronized(order) { order += "first-start" }
                    firstEntered.countDown()
                    releaseFirst.await(2, TimeUnit.SECONDS)
                    synchronized(order) { order += "first-end" }
                    true
                },
                sideEffects = emptyList(),
            )
        }
        assertTrue(firstEntered.await(2, TimeUnit.SECONDS))
        val second = executor.submit {
            SettingsResetCoordinator.run(
                persist = {
                    synchronized(order) { order += "second" }
                    true
                },
                sideEffects = emptyList(),
            )
        }
        releaseFirst.countDown()
        first.get(2, TimeUnit.SECONDS)
        second.get(2, TimeUnit.SECONDS)
        executor.shutdownNow()

        assertEquals(listOf("first-start", "first-end", "second"), order)
    }

    @Test
    fun queuedWriteFinishesBeforeResetAndCannotOverwriteItsResult() {
        val executor = Executors.newFixedThreadPool(2)
        val writeEntered = CountDownLatch(1)
        val releaseWrite = CountDownLatch(1)
        val values = mutableListOf<String>()
        val write = executor.submit {
            SettingsResetCoordinator.edit {
                values += "write-start"
                writeEntered.countDown()
                releaseWrite.await(2, TimeUnit.SECONDS)
                values += "write-end"
            }
        }
        assertTrue(writeEntered.await(2, TimeUnit.SECONDS))
        val reset = executor.submit {
            SettingsResetCoordinator.run(
                persist = { values += "reset"; true },
                sideEffects = emptyList(),
            )
        }
        releaseWrite.countDown()
        write.get(2, TimeUnit.SECONDS)
        reset.get(2, TimeUnit.SECONDS)
        executor.shutdownNow()

        assertEquals(listOf("write-start", "write-end", "reset"), values)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unsupportedSchemaValueFailsValidation() {
        SettingsDefaults.validateResettable(mapOf("bad" to listOf("unsupported")))
    }

    @Test
    fun recursivelyDiscoveredStaticSettingsKeysHaveOneCategoryAndMatchingTypes() {
        val categories = listOf(
            SettingsDefaults.RESETTABLE.keys,
            SettingsDefaults.ASSET_DYNAMIC,
            SettingsDefaults.METADATA,
        )
        val constantPattern = Regex("(?:const\\s+val|val)\\s+(\\w+)\\s*=\\s*\"([^\"]+)\"")
        val accessPattern = Regex("(settingsPrefs|appSettings|prefs|settingsPrefs\\(context\\))\\.(get|put)(Boolean|Int|Float|Long|String|StringSet)\\(\\s*(\"[^\"]*\"|\\w+)")
        val expectedTypes = mapOf(
            "Boolean" to Boolean::class,
            "Int" to Int::class,
            "Float" to Float::class,
            "Long" to Long::class,
            "String" to String::class,
        )
        val allKotlinFiles = sourceRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .toList()
        val settingsDomainFiles = allKotlinFiles.filter { file ->
            val source = file.readText()
            source.contains(SettingsDefaults.PREFERENCES_NAME) ||
                source.contains("SettingsDefaults.PREFERENCES_NAME") ||
                source.contains("SettingsRepository") ||
                Regex("(?:PREFS_NAME|PREFS_SETTINGS|PREFS_APP_SETTINGS)\\s*=\\s*\"${SettingsDefaults.PREFERENCES_NAME}\"").containsMatchIn(source) ||
                source.contains("EditorPreferenceStore.") ||
                source.contains("BackupManager.") ||
                source.contains("KeepAliveHelper.")
        }

        assertTrue("未发现设置偏好访问文件", settingsDomainFiles.isNotEmpty())
        settingsDomainFiles.forEach { file ->
            val source = file.readText()
            val constants = constantPattern.findAll(source).associate { it.groupValues[1] to it.groupValues[2] }
            val plainPrefsUsesSettingsDomain = file.name in setOf(
                "BackupManager.kt", "EditorPreferenceStore.kt", "EditorScreen.kt",
                "SettingsScreen.kt", "TerminalEnvironmentScreen.kt",
            )
            accessPattern.findAll(source).forEach { match ->
                val receiver = match.groupValues[1]
                if (receiver == "prefs" && !plainPrefsUsesSettingsDomain) return@forEach
                val operation = match.groupValues[2]
                val type = match.groupValues[3]
                val token = match.groupValues[4]
                val key = if (token.startsWith('"')) token.removeSurrounding("\"") else constants[token]
                if (key == null || '$' in key) return@forEach
                val categoryCount = categories.count { key in it }
                assertEquals("${file.name}: $key 必须恰好归类一次", 1, categoryCount)
                if (operation == "get" && key in SettingsDefaults.RESETTABLE && type != "StringSet") {
                    val defaultValue = SettingsDefaults.RESETTABLE.getValue(key)
                    if (defaultValue != null) {
                        assertEquals("${file.name}: $key 默认值类型", expectedTypes.getValue(type), defaultValue::class)
                    }
                }
            }
        }
        assertTrue(SettingsDefaults.DYNAMIC_KEY_PREFIXES.all(String::isNotBlank))
    }

    @Test
    fun realDynamicKeySamplesMatchDeclaredPrefixes() {
        val editor = File(sourceRoot, "com/zfsn/visiodroidstudio/ui/editor/EditorScreen.kt").readText()
        val settings = File(sourceRoot, "com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt").readText()
        assertTrue(settings.contains("\"custom_\${System.currentTimeMillis()}\""))
        assertTrue(editor.contains("\"last_file_\${projectPath.hashCode()}\""))
        assertTrue(editor.contains("\"opened_tabs_\${projectPath.hashCode()}\""))
        assertTrue(editor.contains("\"tree_expanded_\${projectPath.hashCode()}\""))
        val samples = listOf(
            "custom_1720000000000",
            "custom_1720000000000_p",
            "custom_1720000000000_s",
            "custom_1720000000000_t",
            "custom_1720000000000_label",
            "last_file_123456",
            "opened_tabs_123456",
            "tree_expanded_123456",
        )
        samples.forEach { key -> assertTrue("动态键未匹配：$key", SettingsDefaults.isDynamicKey(key)) }
    }

    @Test
    fun invalidatedBackupGenerationCannotWriteMetadata() {
        val gate = BackupGenerationGate()
        val generation = gate.snapshot()
        var metadataWrites = 0

        SettingsResetCoordinator.edit { gate.invalidate() }
        val written = gate.writeIfCurrent(generation) { metadataWrites++ }

        assertFalse(written)
        assertEquals(0, metadataWrites)
    }
}
