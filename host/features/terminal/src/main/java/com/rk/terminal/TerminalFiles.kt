package com.rk.terminal

import com.rk.file.child
import com.rk.file.createFileIfNot
import com.rk.file.localBinDir
import com.rk.file.localDir
import com.rk.file.sandboxDir
import com.rk.utils.application

fun setupTerminalFiles() {
    if (sandboxDir().exists().not() || localBinDir().exists().not()) return

    with(localDir().child("stat")) {
        if (exists().not()) {
            createFileIfNot()
        }
    }

    with(localDir().child("vmstat")) {
        if (exists().not()) {
            createFileIfNot()
        }
    }

    with(localBinDir().child("termux-x11")) {
        if (exists().not()) {
            createFileIfNot()
            writeText(application!!.assets.open("terminal/termux-x11.sh").bufferedReader().use { it.readText() })
        }
    }

    val internalFiles = listOf("init", "sandbox", "setup", "utils")
    internalFiles.forEach { setupAssetFile(it) }

    // ubuntu-base 最小镜像不带 CA 证书，https 软件源会握手失败；而安装
    // ca-certificates 又依赖 apt，形成死锁。这里预置一份 Mozilla CA 包，
    // 由 init.sh 在首次进入终端时写入 /etc/ssl/certs/ca-certificates.crt。
    with(localDir().child("share").child("cacert.pem")) {
        parentFile?.mkdirs()
        val assetText = application!!.assets.open("terminal/cacert.pem")
            .bufferedReader().use { it.readText() }
        val shouldRefresh = exists() && runCatching { readText() != assetText }.getOrDefault(true)
        if (exists().not() || shouldRefresh) {
            createFileIfNot()
            writeText(assetText)
        }
    }

    application!!.assets.list("terminal/lsp")?.forEach { setupLspFile(it.removeSuffix(".sh")) }
}

fun setupLspFile(fileName: String) = setupAssetFile("lsp/$fileName")

fun setupAssetFile(fileName: String) {
    with(localBinDir().child(fileName)) {
        parentFile?.mkdir()
        // Refresh bundled scripts when their asset content changes. Previously
        // only init.sh was refreshed, leaving old LSP scripts installed after
        // an app upgrade.
        val assetText = application!!.assets.open("terminal/$fileName.sh").bufferedReader().use { it.readText() }
        val shouldRefresh = exists() && runCatching { readText() != assetText }.getOrDefault(true)
        if (exists().not() || shouldRefresh) {
            createFileIfNot()
            writeText(assetText)
        }
    }
}
