package com.zfsn.visiodroidstudio.ui.editor.database

data class PhpIdentity(
    val projectPath: String,
    val port: Int,
    val runtimeProjectPath: String = projectPath,
    val snapshotGeneration: Long = 0L,
)

data class PhpOwner(
    val id: String,
    val persistent: Boolean = false,
)

data class PhpLease(
    val token: Long,
    val identity: PhpIdentity,
    val owner: PhpOwner,
    val serviceGeneration: Long = token,
)

class PhpAcquireRequest(
    val identity: PhpIdentity,
    val owner: PhpOwner,
    val generation: Long = PhpGeneration.next(),
    val token: Long = generation,
) {
    val serviceGeneration: Long
        get() = generation

    @Volatile var cancelled: Boolean = false
}
