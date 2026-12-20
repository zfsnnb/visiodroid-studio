package com.zfsn.visiodroidstudio.ui.editor.database

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectDatabaseManagerTest {
    @Test
    fun initializeCreatesIsolatedMariaDbLayoutAndPhpClients() {
        val projectDir = createTempDirectory("vds-database").toFile()
        val manager = ProjectDatabaseManager(projectDir) { "fixed-local-password" }

        val config = manager.initialize(ProjectDatabaseConfig(port = 3308, databaseName = "demo_db"))

        val databaseDir = File(projectDir, ".vds/database")
        assertTrue(File(databaseDir, "data").isDirectory)
        assertTrue(File(databaseDir, "tmp").isDirectory)
        assertTrue(File(databaseDir, "run").isDirectory)
        assertTrue(File(databaseDir, "logs").isDirectory)
        assertTrue(File(databaseDir, "my.cnf").readText().contains("port=3308"))
        assertTrue(File(databaseDir, "my.cnf").readText().contains("bind-address=127.0.0.1"))
        assertTrue(File(databaseDir, "my.cnf").readText().contains("VDS 项目数据库配置说明"))
        assertTrue(File(databaseDir, "my.cnf").readText().contains("运行时 Socket、临时文件和日志由应用放在私有目录"))
        assertTrue(File(databaseDir, "database.config.php").readText().startsWith("<?php"))
        assertFalse(File(databaseDir, "database.properties").exists())
        assertTrue(File(databaseDir, "php/pdo.php").readText().contains("mysql:host=127.0.0.1"))
        assertTrue(File(databaseDir, "php/mysqli.php").readText().contains("new mysqli"))
        assertTrue(File(databaseDir, "php/self_test.php").readText().contains("CREATE TABLE IF NOT EXISTS vds_runtime_probe"))
        assertTrue(File(databaseDir, "php/self_test.php").readText().contains("DROP TABLE vds_runtime_probe"))
        assertEquals("fixed-local-password", config.password)
        assertEquals(config, manager.readConfig())
    }

    @Test
    fun defaultsAndLegacyConfigMigrateToUtf8mb4AndKeepConnected() {
        val projectDir = createTempDirectory("vds-database-legacy").toFile()
        val manager = ProjectDatabaseManager(projectDir) { "password" }
        requireNotNull(manager.configFile.parentFile).mkdirs()
        manager.configFile.writeText("""<?php
            return [
                'host' => '127.0.0.1',
                'port' => 3306,
                'database' => base64_decode('dmRzX2FwcA=='),
                'username' => base64_decode('dmRzX2FwcA=='),
                'password' => base64_decode('cGFzc3dvcmQ='),
            ];
        """.trimIndent())

        val config = requireNotNull(manager.readConfig())

        assertEquals(DatabaseCharset.UTF8MB4, config.databaseCharset)
        assertEquals("utf8mb4", config.charset)
        assertEquals("utf8mb4_unicode_ci", config.collation)
        assertTrue(config.keepConnected)
        assertEquals(ProjectDatabaseManager.DEFAULT_PORT, config.port)
        assertTrue(manager.configFile.readText().contains("'port' => 55306"))
    }

    @Test
    fun legacyConfigReadMaterializesDefaultsAcrossPersistentDatabaseFiles() {
        val projectDir = createTempDirectory("vds-database-legacy-materialized").toFile()
        val manager = ProjectDatabaseManager(projectDir) { "unused-password" }
        requireNotNull(manager.configFile.parentFile).mkdirs()
        manager.configFile.writeText("""<?php
            return [
                'host' => '127.0.0.1',
                'port' => 3311,
                'database' => base64_decode('bGVnYWN5X2Ri'),
                'username' => base64_decode('bGVnYWN5X3VzZXI='),
                'password' => base64_decode('cHJlc2VydmUtbWU='),
            ];
        """.trimIndent())
        manager.serverConfigFile.writeText("legacy")
        File(manager.databaseDir, "data/mysql/global_priv.frm").apply { requireNotNull(parentFile).mkdirs(); writeText("tables") }
        File(manager.databaseDir, "charsets/Index.xml").apply { requireNotNull(parentFile).mkdirs(); writeText("charsets") }
        File(manager.databaseDir, "tmp").mkdirs()
        File(manager.databaseDir, "data/legacy_db").mkdirs()

        val config = requireNotNull(manager.readConfig())

        assertEquals("preserve-me", config.password)
        assertTrue(manager.configFile.readText().contains("'charset' => 'utf8mb4'"))
        assertTrue(manager.configFile.readText().contains("'keepConnected' => true"))
        assertTrue(manager.serverConfigFile.readText().contains("character-set-server=utf8mb4"))
        assertEquals(
            "default-character-set=utf8mb4\ndefault-collation=utf8mb4_unicode_ci\n",
            File(manager.databaseDir, "data/legacy_db/db.opt").readText(),
        )
    }

    @Test
    fun updateKeepConnectedFalsePersistsInDatabaseConfigWithoutChangingOtherFields() {
        val projectDir = createTempDirectory("vds-database-keep-connected").toFile()
        val manager = ProjectDatabaseManager(projectDir) { "password" }
        manager.initialize(ProjectDatabaseConfig(port = 3312, databaseName = "keep_db", keepConnected = true))

        manager.updateKeepConnected(false)

        val config = requireNotNull(manager.readConfig())
        assertFalse(config.keepConnected)
        assertEquals(3312, config.port)
        assertEquals("keep_db", config.databaseName)
        assertEquals("password", config.password)
        assertFalse(manager.configFile.readText().contains("'keepConnected' => true"))
    }

    @Test
    fun validationOnlyAllowsCharsetWhitelistPairs() {
        val manager = ProjectDatabaseManager(createTempDirectory("vds-database-charsets").toFile()) { "password" }

        DatabaseCharset.entries.forEach { databaseCharset ->
            assertTrue(manager.validate(ProjectDatabaseConfig(charset = databaseCharset.charset, collation = databaseCharset.collation)).isValid)
        }
        assertFalse(manager.validate(ProjectDatabaseConfig(charset = "utf8", collation = "utf8_general_ci")).isValid)
        assertFalse(manager.validate(ProjectDatabaseConfig(charset = "utf8mb4", collation = "latin1_swedish_ci")).isValid)
    }

    @Test
    fun selectedCharsetPropagatesToEveryGeneratedDatabaseClient() {
        val projectDir = createTempDirectory("vds-database-latin1").toFile()
        val manager = ProjectDatabaseManager(projectDir) { "password" }
        val requested = ProjectDatabaseConfig(
            databaseName = "latin_db",
            charset = DatabaseCharset.LATIN1.charset,
            collation = DatabaseCharset.LATIN1.collation,
            keepConnected = false,
        )

        val config = manager.initialize(requested)

        assertEquals(requested.copy(password = "password"), config)
        assertEquals("default-character-set=latin1\ndefault-collation=latin1_swedish_ci\n", File(manager.databaseDir, "data/latin_db/db.opt").readText())
        assertTrue(manager.serverConfigFile.readText().contains("default-character-set=latin1"))
        assertTrue(manager.serverConfigFile.readText().contains("character-set-server=latin1"))
        assertTrue(manager.serverConfigFile.readText().contains("collation-server=latin1_swedish_ci"))
        assertTrue(manager.configFile.readText().contains("'charset' => 'latin1'"))
        assertTrue(manager.configFile.readText().contains("'collation' => 'latin1_swedish_ci'"))
        assertTrue(manager.configFile.readText().contains("'keepConnected' => false"))
        assertTrue(File(manager.databaseDir, "php/pdo.php").readText().contains("charset={${'$'}config['charset']}"))
        assertTrue(File(manager.databaseDir, "php/mysqli.php").readText().contains("set_charset(${'$'}config['charset'])"))
        assertTrue(File(manager.databaseDir, "php/self_test.php").readText().contains("charset={${'$'}config['charset']}"))
        assertTrue(File(manager.databaseDir, "php/self_test.php").readText().contains("set_charset(${'$'}config['charset'])"))
    }

    @Test
    fun invalidPortAndDatabaseNameAreRejected() {
        val projectDir = createTempDirectory("vds-database-invalid").toFile()
        val manager = ProjectDatabaseManager(projectDir) { "password" }

        assertFalse(manager.validate(ProjectDatabaseConfig(port = 80)).isValid)
        assertFalse(manager.validate(ProjectDatabaseConfig(databaseName = "bad-name")).isValid)
        assertTrue(manager.validate(ProjectDatabaseConfig(port = 3307, databaseName = "app_db")).isValid)
    }

    @Test
    fun defaultDatabasePortUsesDedicatedVdsPort() {
        assertEquals(55306, ProjectDatabaseConfig().port)
    }

    @Test
    fun runtimeConfigKeepsUnixSocketAndTransientFilesInPrivateDirectory() {
        val projectDir = createTempDirectory("vds-database-private-runtime").toFile()
        val privateRuntimeDir = createTempDirectory("vds-database-runtime-private").toFile()
        val manager = ProjectDatabaseManager(projectDir) { "password" }
        manager.initialize(ProjectDatabaseConfig(port = 3308))

        val runtimeConfig = manager.writeRuntimeServerConfig(privateRuntimeDir)
        val source = runtimeConfig.readText()

        assertTrue(runtimeConfig.parentFile == privateRuntimeDir)
        assertTrue(source.contains("socket=${File(privateRuntimeDir, "run/mariadb.sock").absolutePath}"))
        assertTrue(source.contains("tmpdir=${File(privateRuntimeDir, "tmp").absolutePath}"))
        assertTrue(source.contains("pid-file=${File(privateRuntimeDir, "run/mariadb.pid").absolutePath}"))
        assertTrue(source.contains("log-error=${File(privateRuntimeDir, "logs/mariadb.log").absolutePath}"))
        assertTrue(source.contains("datadir=${File(projectDir, ".vds/database/data").absolutePath}"))
    }

    @Test
    fun existingPasswordIsPreservedAcrossReinitialization() {
        val projectDir = createTempDirectory("vds-database-existing").toFile()
        val manager = ProjectDatabaseManager(projectDir) { "first-password" }
        manager.initialize()

        val secondManager = ProjectDatabaseManager(projectDir) { "second-password" }
        val config = secondManager.initialize(ProjectDatabaseConfig(port = 3310))

        assertEquals("first-password", config.password)
        assertEquals(3310, config.port)
    }

    @Test
    fun initializeFromRuntimePublishesHopWebSystemTablesAndCharsets() {
        val projectDir = createTempDirectory("vds-database-runtime").toFile()
        val runtimeDir = createTempDirectory("vds-mariadb-runtime").toFile()
        zip(File(runtimeDir, "mysql_res.zip"), mapOf("data/mysql/global_priv.frm" to "table", "tmp/" to ""))
        zip(File(runtimeDir, "mysql_charsets.zip"), mapOf("charsets/Index.xml" to "charset"))
        val manager = ProjectDatabaseManager(projectDir) { "password" }

        manager.initializeFromRuntime(runtimeDir)

        assertTrue(File(projectDir, ".vds/database/data/mysql/global_priv.frm").isFile)
        assertTrue(File(projectDir, ".vds/database/charsets/Index.xml").isFile)
        assertTrue(manager.isInitialized())
    }

    @Test
    fun initializeFromRuntimeAlwaysWritesSelectedDbOptInsteadOfRuntimeTestDefaults() {
        val projectDir = createTempDirectory("vds-database-runtime-db-opt").toFile()
        val runtimeDir = createTempDirectory("vds-mariadb-runtime-db-opt").toFile()
        zip(File(runtimeDir, "mysql_res.zip"), mapOf(
            "data/mysql/global_priv.frm" to "table",
            "data/test/db.opt" to "default-character-set=utf8mb4\ndefault-collation=utf8mb4_unicode_ci\n",
        ))
        zip(File(runtimeDir, "mysql_charsets.zip"), mapOf("charsets/Index.xml" to "charset"))
        val manager = ProjectDatabaseManager(projectDir) { "password" }

        manager.initializeFromRuntime(
            runtimeDir,
            ProjectDatabaseConfig(databaseName = "latin_db", charset = "latin1", collation = "latin1_swedish_ci"),
        )

        assertEquals(
            "default-character-set=latin1\ndefault-collation=latin1_swedish_ci\n",
            File(manager.databaseDir, "data/latin_db/db.opt").readText(),
        )
    }

    @Test
    fun reinitializePreservesExistingProjectData() {
        val projectDir = createTempDirectory("vds-database-preserve").toFile()
        val runtimeDir = createTempDirectory("vds-mariadb-runtime-preserve").toFile()
        zip(File(runtimeDir, "mysql_res.zip"), mapOf("data/mysql/global_priv.frm" to "table"))
        zip(File(runtimeDir, "mysql_charsets.zip"), mapOf("charsets/Index.xml" to "charset"))
        val manager = ProjectDatabaseManager(projectDir) { "password" }
        manager.initializeFromRuntime(runtimeDir, ProjectDatabaseConfig(port = 3308, databaseName = "app_db"))
        File(manager.databaseDir, "data/app_db/user-data.ibd").writeText("keep")

        manager.initializeFromRuntime(runtimeDir, ProjectDatabaseConfig(port = 3309, databaseName = "app_db"))

        assertEquals("keep", File(manager.databaseDir, "data/app_db/user-data.ibd").readText())
        assertEquals(3309, manager.readConfig()?.port)
    }

    @Test
    fun initializeFromRuntimeRestoresPreviousDatabaseWhenPublishFailsAfterBackup() {
        val projectDir = createTempDirectory("vds-database-rollback").toFile()
        val runtimeDir = createTempDirectory("vds-mariadb-runtime-rollback").toFile()
        zip(File(runtimeDir, "mysql_res.zip"), mapOf("data/mysql/global_priv.frm" to "table"))
        zip(File(runtimeDir, "mysql_charsets.zip"), mapOf("charsets/Index.xml" to "charset"))
        val initialManager = ProjectDatabaseManager(projectDir) { "password" }
        initialManager.initialize(ProjectDatabaseConfig(port = 3308, databaseName = "old_db"))
        File(initialManager.databaseDir, "data/old-marker.txt").writeText("keep")
        var moves = 0
        val manager = ProjectDatabaseManager(
            projectDir = projectDir,
            moveDirectory = { source, target ->
                moves++
                if (moves == 2) false else source.renameTo(target)
            },
            passwordFactory = { "password" },
        )

        val error = runCatching {
            manager.initializeFromRuntime(runtimeDir, ProjectDatabaseConfig(port = 3309, databaseName = "new_db"))
        }.exceptionOrNull()

        assertTrue(error?.message.orEmpty().contains("发布失败"))
        assertEquals(3308, manager.readConfig()?.port)
        assertEquals("old_db", manager.readConfig()?.databaseName)
        assertEquals("keep", File(manager.databaseDir, "data/old-marker.txt").readText())
    }

    private fun zip(file: File, entries: Map<String, String>) {
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                if (!name.endsWith('/')) zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
    }
}
