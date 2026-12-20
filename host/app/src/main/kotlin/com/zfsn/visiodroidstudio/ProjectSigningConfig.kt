package com.zfsn.visiodroidstudio

import android.content.Context
import java.io.File

data class ProjectSigningConfig(
    val keystoreFile: File,
    val alias: String,
    val storePassword: String,
    val keyPassword: String
)

fun ProjectConfigData.customSigningConfigOrNull(context: Context, projectDir: File): ProjectSigningConfig? {
    if (!enableCustomSignature) return null
    if (signingReference.isBlank()) {
        throw SigningConfigurationException("自定义签名缺少凭据引用，请重新选择 Keystore")
    }
    return when (val result = ProjectSigningCredentialStore.loadResult(context, ProjectIdentity.ensure(projectDir), signingReference)) {
        is ProjectSigningCredentialStore.LoadResult.Success -> result.config
        is ProjectSigningCredentialStore.LoadResult.Failure ->
            throw SigningConfigurationException(result.message, result.cause)
    }
}
