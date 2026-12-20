package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellParityTest {
    private val project = requireNotNull(requireNotNull(requireNotNull(File(requireNotNull(System.getProperty("user.dir"))).parentFile).parentFile).parentFile)
    private val embedded = TestLayout.resolve("main/VisioDroidStudio/app/src/main/assets/shell-source/app/src/main/kotlin/com/example/mycompose/shell")
    private val standalone = TestLayout.resolve("standalone-shell/shell-source-standalone/shell/app/src/main/kotlin/com/example/mycompose/shell")

    @Test
    fun runtimeAndLaunchSourcesRemainIdentical() {
        listOf("PHPServerHelper.kt", "PHPProcess.kt", "NodeServerHelper.kt", "NodeProcess.kt", "DatabaseProcess.kt", "MainActivity.kt").forEach { name ->
            assertEquals(name, File(embedded, name).readText(), File(standalone, name).readText())
        }
    }

    @Test
    fun everyShellMainActivityImportIsUnique() {
        listOf(embedded, standalone).forEach { sourceRoot ->
            val imports = File(sourceRoot, "MainActivity.kt").readLines().filter { it.startsWith("import ") }
            assertEquals(sourceRoot.path, imports.distinct(), imports)
            assertEquals(1, imports.count { it == "import java.security.MessageDigest" })
        }
    }

    @Test
    fun shellUsesPhpRootAndRestoresProtectedEntriesBeforeLaunch() {
        val helper = File(embedded, "PHPServerHelper.kt").readText()
        val activity = File(embedded, "MainActivity.kt").readText()
        assertTrue(helper.contains("assets/php/$" + "PHP_LIB_ZIP"))
        assertTrue(helper.contains("File(context.filesDir, \"php\")"))
        assertTrue(activity.contains("restoreProtectedRuntimeEntry"))
        assertTrue(activity.contains("phpEntryFile"))
        assertTrue(activity.contains("nodeEntryFile"))
        assertTrue(activity.contains("query"))
    }

    @Test
    fun shellDatabaseConfigUsesPackagedCharsetWithUtf8mb4LegacyDefaults() {
        val activity = File(embedded, "MainActivity.kt").readText()
        val database = File(embedded, "DatabaseProcess.kt").readText()
        val phpHelper = File(embedded, "PHPServerHelper.kt").readText()

        assertTrue(activity.contains("val databaseCharset: String = \"utf8mb4\""))
        assertTrue(activity.contains("val databaseCollation: String = \"utf8mb4_unicode_ci\""))
        assertTrue(activity.contains("database?.optString(\"charset\", \"utf8mb4\")"))
        assertTrue(activity.contains("database?.optString(\"collation\", \"utf8mb4_unicode_ci\")"))
        assertTrue(phpHelper.contains("DatabaseProcess.EXTRA_CHARSET"))
        assertTrue(phpHelper.contains("DatabaseProcess.EXTRA_COLLATION"))
        assertTrue(database.contains("character-set-server=${'$'}charset"))
        assertTrue(database.contains("collation-server=${'$'}collation"))
    }
}
