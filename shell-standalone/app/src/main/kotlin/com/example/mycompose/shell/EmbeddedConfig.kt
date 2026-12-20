package com.example.mycompose.shell

/**
 * 打包时由 ShellSourceProjectGenerator 覆写为真实配置载体。
 * 模板默认返回空串，此时壳端回退到 assets 中的随机载体文件。
 */
object EmbeddedConfig {
    fun read(): String = ""
}
