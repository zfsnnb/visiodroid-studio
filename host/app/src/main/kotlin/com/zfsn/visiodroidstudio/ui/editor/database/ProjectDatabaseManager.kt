package com.zfsn.visiodroidstudio.ui.editor.database

import java.io.File
import java.nio.file.Files
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.ZipInputStream

enum class DatabaseCharset(
    val charset: String,
    val collation: String,
    val displayName: String,
) {
    UTF8MB4("utf8mb4", "utf8mb4_unicode_ci", "utf8mb4（推荐）"),
    UTF8MB3("utf8mb3", "utf8mb3_general_ci", "utf8mb3"),
    LATIN1("latin1", "latin1_swedish_ci", "latin1");

    companion object {
        fun from(charset: String?, collation: String?): DatabaseCharset? =
            entries.firstOrNull { it.charset == charset && it.collation == collation }
    }
}

data class ProjectDatabaseConfig(
    val port: Int = ProjectDatabaseManager.DEFAULT_PORT,
    val databaseName: String = "vds_app",
    val username: String = "vds_app",
    val password: String = "",
    val charset: String = DatabaseCharset.UTF8MB4.charset,
    val collation: String = DatabaseCharset.UTF8MB4.collation,
    val keepConnected: Boolean = true,
) {
    val databaseCharset: DatabaseCharset
        get() = DatabaseCharset.from(charset, collation) ?: DatabaseCharset.UTF8MB4
}

data class ProjectDatabaseValidation(
    val isValid: Boolean,
    val message: String = "",
)

class ProjectDatabaseManager(
    private val projectDir: File,
    private val moveDirectory: (File, File) -> Boolean = { source, target -> source.renameTo(target) },
    private val passwordFactory: () -> String = ::generatePassword,
) {
    val databaseDir = File(projectDir, DATABASE_PATH)
    val configFile = File(databaseDir, "database.config.php")
    val serverConfigFile = File(databaseDir, "my.cnf")
    val logFile = File(databaseDir, "logs/mariadb.log")
    val pidFile = File(databaseDir, "run/mariadb.pid")
    val socketFile = File(databaseDir, "run/mariadb.sock")

    fun validate(config: ProjectDatabaseConfig): ProjectDatabaseValidation = when {
        config.port !in 1024..65535 -> ProjectDatabaseValidation(false, "端口范围需要在 1024-65535 之间")
        !DATABASE_NAME.matches(config.databaseName) -> ProjectDatabaseValidation(false, "数据库名仅支持字母、数字和下划线")
        !DATABASE_NAME.matches(config.username) -> ProjectDatabaseValidation(false, "用户名仅支持字母、数字和下划线")
        DatabaseCharset.from(config.charset, config.collation) == null -> ProjectDatabaseValidation(false, "请选择支持的数据库字符集")
        else -> ProjectDatabaseValidation(true)
    }

    fun initialize(requested: ProjectDatabaseConfig = ProjectDatabaseConfig()): ProjectDatabaseConfig {
        require(projectDir.isDirectory || projectDir.mkdirs()) { "项目目录不可用: ${projectDir.absolutePath}" }
        val validation = validate(requested)
        require(validation.isValid) { validation.message }

        listOf("data", "tmp", "run", "logs", "php").forEach { relative ->
            val directory = File(databaseDir, relative)
            require(directory.isDirectory || directory.mkdirs()) { "无法创建数据库目录: ${directory.absolutePath}" }
        }

        val existingPassword = readConfig()?.password.orEmpty()
        val config = requested.copy(password = existingPassword.ifBlank {
            requested.password.ifBlank(passwordFactory)
        })
        writeDatabaseOptions(config)
        writePhpConfig(config)
        serverConfigFile.writeText(buildServerConfig(config, runtimeDir = null))
        File(databaseDir, "php/pdo.php").writeText(buildPdoExample(config))
        File(databaseDir, "php/mysqli.php").writeText(buildMysqliExample(config))
        File(databaseDir, "php/self_test.php").writeText(buildSelfTest(config))
        return config
    }

    fun writeRuntimeServerConfig(runtimeDir: File): File {
        val config = requireNotNull(readConfig()) { "请先初始化项目数据库" }
        require(runtimeDir.isDirectory || runtimeDir.mkdirs()) { "无法创建 MariaDB 私有运行目录" }
        listOf("run", "tmp", "logs").forEach { relative ->
            val directory = File(runtimeDir, relative)
            require(directory.isDirectory || directory.mkdirs()) { "无法创建 MariaDB 私有运行子目录" }
        }
        return File(runtimeDir, "my.cnf").apply {
            writeText(buildServerConfig(config, runtimeDir))
        }
    }

    fun initializeFromRuntime(
        runtimeDir: File,
        requested: ProjectDatabaseConfig = ProjectDatabaseConfig(),
    ): ProjectDatabaseConfig {
        val validation = validate(requested)
        require(validation.isValid) { validation.message }
        val systemTables = File(runtimeDir, "mysql_res.zip")
        val charsets = File(runtimeDir, "mysql_charsets.zip")
        require(systemTables.isFile) { "MariaDB 初始化系统表缺失" }
        require(charsets.isFile) { "MariaDB 字符集资源缺失" }
        if (isInitialized()) return initialize(requested)

        val staging = File(projectDir, ".vds/.database-staging-${System.nanoTime()}")
        require(staging.mkdirs()) { "无法创建数据库初始化目录" }
        val previous = File(projectDir, ".vds/.database-previous-${System.nanoTime()}")
        var backedUp = false
        try {
            unzipSafely(systemTables, staging)
            unzipSafely(charsets, staging)
            require(File(staging, "data/mysql/global_priv.frm").isFile) { "MariaDB 权限系统表不完整" }
            require(File(staging, "charsets/Index.xml").isFile) { "MariaDB 字符集不完整" }
            listOf("tmp", "run", "logs", "php").forEach { File(staging, it).mkdirs() }
            File(staging, "data/${requested.databaseName}").mkdirs()

            databaseDir.parentFile?.mkdirs()
            if (databaseDir.isDirectory) {
                check(moveDirectory(databaseDir, previous)) { "旧数据库目录备份失败" }
                backedUp = true
            }
            check(moveDirectory(staging, databaseDir)) { "数据库目录发布失败" }
            val config = initialize(requested)
            previous.deleteRecursively()
            backedUp = false
            return config
        } catch (error: Exception) {
            staging.deleteRecursively()
            if (backedUp) {
                databaseDir.deleteRecursively()
                check(moveDirectory(previous, databaseDir)) { "旧数据库目录恢复失败" }
                backedUp = false
            }
            throw error
        } finally {
            if (!backedUp) previous.deleteRecursively()
        }
    }

    fun readConfig(): ProjectDatabaseConfig? {
        if (!configFile.isFile) return null
        return runCatching {
            val source = configFile.readText()
            val hasCharset = PHP_CHARSET.containsMatchIn(source)
            val hasCollation = PHP_COLLATION.containsMatchIn(source)
            val hasKeepConnected = PHP_KEEP_CONNECTED.containsMatchIn(source)
            val storedPort = PHP_PORT.find(source)!!.groupValues[1].toInt()
            val config = ProjectDatabaseConfig(
                port = if (storedPort == LEGACY_DEFAULT_PORT) DEFAULT_PORT else storedPort,
                databaseName = decode(PHP_DATABASE.find(source)!!.groupValues[1]),
                username = decode(PHP_USERNAME.find(source)!!.groupValues[1]),
                password = decode(PHP_PASSWORD.find(source)!!.groupValues[1]),
                charset = PHP_CHARSET.find(source)?.groupValues?.get(1) ?: DatabaseCharset.UTF8MB4.charset,
                collation = PHP_COLLATION.find(source)?.groupValues?.get(1) ?: DatabaseCharset.UTF8MB4.collation,
                keepConnected = PHP_KEEP_CONNECTED.find(source)?.groupValues?.get(1)?.toBooleanStrictOrNull() ?: true,
            ).also { require(validate(it).isValid) }
            if (storedPort == LEGACY_DEFAULT_PORT || !hasCharset || !hasCollation || !hasKeepConnected) {
                materializeLegacyConfig(config)
            }
            config
        }.getOrNull()
    }

    fun updateKeepConnected(keepConnected: Boolean): ProjectDatabaseConfig {
        val config = requireNotNull(readConfig()) { "项目数据库配置不可用" }
        return config.copy(keepConnected = keepConnected).also(::saveConfig)
    }

    fun isInitialized(): Boolean = readConfig() != null &&
        serverConfigFile.isFile &&
        File(databaseDir, "data/mysql/global_priv.frm").isFile &&
        File(databaseDir, "charsets/Index.xml").isFile &&
        File(databaseDir, "tmp").isDirectory

    private fun unzipSafely(archive: File, target: File) {
        val root = target.canonicalFile
        val prefix = root.absolutePath + File.separator
        ZipInputStream(archive.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val output = File(root, entry.name).canonicalFile
                require(output.absolutePath == root.absolutePath || output.absolutePath.startsWith(prefix)) {
                    "MariaDB ZIP 条目越界"
                }
                if (entry.isDirectory) output.mkdirs() else {
                    output.parentFile?.mkdirs()
                    output.outputStream().use { zip.copyTo(it) }
                }
                zip.closeEntry()
            }
        }
    }

    private fun writePhpConfig(config: ProjectDatabaseConfig) {
        atomicWrite(configFile, """<?php
            return [
                'host' => '127.0.0.1',
                'port' => ${config.port},
                'database' => base64_decode('${encode(config.databaseName)}'),
                'username' => base64_decode('${encode(config.username)}'),
                'password' => base64_decode('${encode(config.password)}'),
                'charset' => '${config.charset}',
                'collation' => '${config.collation}',
                'keepConnected' => ${config.keepConnected},
            ];
            """.trimIndent() + "\n")
    }

    private fun saveConfig(config: ProjectDatabaseConfig) {
        writePhpConfig(config)
    }

    private fun materializeLegacyConfig(config: ProjectDatabaseConfig) {
        saveConfig(config)
        val initialized = File(databaseDir, "data/mysql/global_priv.frm").isFile &&
            File(databaseDir, "charsets/Index.xml").isFile &&
            File(databaseDir, "tmp").isDirectory
        if (!initialized) return
        atomicWrite(serverConfigFile, buildServerConfig(config, runtimeDir = null))
        val databaseData = File(databaseDir, "data/${config.databaseName}")
        if (databaseData.isDirectory) {
            atomicWrite(
                File(databaseData, "db.opt"),
                "default-character-set=${config.charset}\ndefault-collation=${config.collation}\n",
            )
        }
    }

    private fun atomicWrite(target: File, content: String) {
        target.parentFile?.mkdirs()
        val temporary = File(target.parentFile, ".${target.name}.${System.nanoTime()}.tmp")
        try {
            temporary.writeText(content)
            try {
                Files.move(
                    temporary.toPath(),
                    target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    private fun buildServerConfig(config: ProjectDatabaseConfig, runtimeDir: File?): String {
        val socket = File(runtimeDir ?: databaseDir, "run/mariadb.sock")
        val temporary = File(runtimeDir ?: databaseDir, "tmp")
        val pid = File(runtimeDir ?: databaseDir, "run/mariadb.pid")
        val log = File(runtimeDir ?: databaseDir, "logs/mariadb.log")
        return """
        # VDS 项目数据库配置说明
        # 基础连接信息由“项目数据库”页面统一保存，PHP 会自动读取 database.config.php。
        # 数据目录位于项目 .vds/database/data，方便随项目管理和备份。
        # 运行时 Socket、临时文件和日志由应用放在私有目录，避免 Android 共享存储拒绝 Unix Socket。

        [client]
        host=127.0.0.1
        port=${config.port}
        socket=${socket.absolutePath}
        default-character-set=${config.charset}

        [mysqld]
        bind-address=127.0.0.1
        port=${config.port}
        socket=${socket.absolutePath}
        datadir=${File(databaseDir, "data").absolutePath}
        tmpdir=${temporary.absolutePath}
        pid-file=${pid.absolutePath}
        log-error=${log.absolutePath}
        character-sets-dir=${File(databaseDir, "charsets").absolutePath}
        character-set-server=${config.charset}
        collation-server=${config.collation}
        skip-name-resolve=1
        """.trimIndent() + "\n"
    }

    private fun writeDatabaseOptions(config: ProjectDatabaseConfig) {
        val databaseData = File(databaseDir, "data/${config.databaseName}")
        require(databaseData.isDirectory || databaseData.mkdirs()) { "无法创建项目数据库数据目录" }
        atomicWrite(File(databaseData, "db.opt"),
            "default-character-set=${config.charset}\ndefault-collation=${config.collation}\n",
        )
    }

    private fun buildPdoExample(config: ProjectDatabaseConfig): String = """<?php
        ${'$'}config = require dirname(__DIR__) . '/database.config.php';

        ${'$'}pdo = new PDO(
            "mysql:host=127.0.0.1;port={${'$'}config['port']};dbname={${'$'}config['database']};charset={${'$'}config['charset']}",
            ${'$'}config['username'],
            ${'$'}config['password'],
            [PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION]
        );
        """.trimIndent() + "\n"

    private fun buildMysqliExample(config: ProjectDatabaseConfig): String = """<?php
        ${'$'}config = require dirname(__DIR__) . '/database.config.php';
        ${'$'}mysqli = new mysqli(
            ${'$'}config['host'],
            ${'$'}config['username'],
            ${'$'}config['password'],
            ${'$'}config['database'],
            ${'$'}config['port']
        );
        ${'$'}mysqli->set_charset(${'$'}config['charset']);
        """.trimIndent() + "\n"

    private fun buildSelfTest(config: ProjectDatabaseConfig): String = """<?php
        header('Content-Type: application/json; charset=utf-8');
        ${'$'}config = require dirname(__DIR__) . '/database.config.php';
        try {
            ${'$'}pdo = new PDO(
                "mysql:host=127.0.0.1;port={${'$'}config['port']};dbname={${'$'}config['database']};charset={${'$'}config['charset']}",
                ${'$'}config['username'],
                ${'$'}config['password'],
                [PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION]
            );
            ${'$'}pdo->exec('CREATE TABLE IF NOT EXISTS vds_runtime_probe (id INT PRIMARY KEY, value_text VARCHAR(64) NOT NULL)');
            ${'$'}statement = ${'$'}pdo->prepare('REPLACE INTO vds_runtime_probe (id, value_text) VALUES (?, ?)');
            ${'$'}statement->execute([1, 'vds-ok']);
            ${'$'}pdoValue = ${'$'}pdo->query('SELECT value_text FROM vds_runtime_probe WHERE id = 1')->fetchColumn();

            ${'$'}mysqli = new mysqli('127.0.0.1', ${'$'}config['username'], ${'$'}config['password'], ${'$'}config['database'], ${'$'}config['port']);
            ${'$'}mysqli->set_charset(${'$'}config['charset']);
            ${'$'}mysqliValue = ${'$'}mysqli->query('SELECT value_text FROM vds_runtime_probe WHERE id = 1')->fetch_row()[0] ?? '';
            ${'$'}mysqli->close();
            ${'$'}pdo->exec('DROP TABLE vds_runtime_probe');

            echo json_encode(['ok' => ${'$'}pdoValue === 'vds-ok' && ${'$'}mysqliValue === 'vds-ok', 'pdo' => ${'$'}pdoValue, 'mysqli' => ${'$'}mysqliValue]);
        } catch (Throwable ${'$'}error) {
            http_response_code(500);
            echo json_encode(['ok' => false, 'error' => ${'$'}error->getMessage()]);
        }
        """.trimIndent() + "\n"

    companion object {
        const val DATABASE_PATH = ".vds/database"
        const val DEFAULT_PORT = 55306
        const val LEGACY_DEFAULT_PORT = 3306
        private val DATABASE_NAME = Regex("[A-Za-z_][A-Za-z0-9_]{0,63}")
        private val PHP_PORT = Regex("'port'\\s*=>\\s*(\\d+)")
        private val PHP_DATABASE = Regex("'database'\\s*=>\\s*base64_decode\\('([^']+)'\\)")
        private val PHP_USERNAME = Regex("'username'\\s*=>\\s*base64_decode\\('([^']+)'\\)")
        private val PHP_PASSWORD = Regex("'password'\\s*=>\\s*base64_decode\\('([^']+)'\\)")
        private val PHP_CHARSET = Regex("'charset'\\s*=>\\s*'([^']+)'")
        private val PHP_COLLATION = Regex("'collation'\\s*=>\\s*'([^']+)'")
        private val PHP_KEEP_CONNECTED = Regex("'keepConnected'\\s*=>\\s*(true|false)")

        private fun encode(value: String): String = Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))
        private fun decode(value: String): String = String(Base64.getDecoder().decode(value), Charsets.UTF_8)

        private fun generatePassword(): String {
            val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
            val random = SecureRandom()
            return buildString { repeat(24) { append(alphabet[random.nextInt(alphabet.length)]) } }
        }
    }
}
