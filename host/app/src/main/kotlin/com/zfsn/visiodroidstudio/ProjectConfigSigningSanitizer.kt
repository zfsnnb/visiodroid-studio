package com.zfsn.visiodroidstudio

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File

object ProjectConfigSigningSanitizer {
    private val secretKeys = setOf("keystoreStorePwd", "keystoreKeyPwd", "keystoreFileUri")

    fun sanitize(json: JSONObject): JSONObject {
        val copy = JSONObject(json.toString())
        sanitizeSignature(copy.optJSONObject("signature"))
        secretKeys.forEach(copy::remove)
        return copy
    }

    fun sanitizeSignature(signature: JSONObject?): JSONObject? {
        signature ?: return null
        secretKeys.forEach(signature::remove)
        return signature
    }

    fun signature(signingReference: String, enabled: Boolean): JSONObject = JSONObject().apply {
        put("enableCustomSignature", enabled)
        put("signingReference", signingReference)
        put("hasKeystore", signingReference.isNotBlank())
    }

    fun migrateAndSanitize(context: Context, projectDir: File, json: JSONObject): JSONObject {
        val projectFile = File(projectDir, "project.json")
        val configFile = File(projectDir, "project_config.json")
        val projectOriginal = projectFile.takeIf(File::isFile)?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }
        val configOriginal = configFile.takeIf(File::isFile)?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }
        val sanitizedProject = projectOriginal?.let(::sanitize)
        val sanitizedConfig = configOriginal?.let(::sanitize)
        val legacySignature = configOriginal?.optJSONObject("signature") ?: json.optJSONObject("signature")
        if (legacySignature?.optBoolean("enableCustomSignature", false) == true &&
            legacySignature.optString("signingReference").isBlank() &&
            legacySignature.optString("keystoreFileUri").isNotBlank()
        ) {
            (sanitizedConfig ?: sanitizedProject)?.optJSONObject("signature")
                ?.put("credentialStatus", "needs_reselection")
        }
        val sanitized = when (json.toString()) {
            projectOriginal?.toString() -> sanitizedProject ?: sanitize(json)
            configOriginal?.toString() -> sanitizedConfig ?: sanitize(json)
            else -> sanitize(json)
        }
        val updates = linkedMapOf<File, String>()
        sanitizedProject?.let { updates[projectFile] = it.toString(2) }
        sanitizedConfig?.let { updates[configFile] = it.toString(2) }
        AtomicProjectFiles.writePair(updates)

        val migrationTarget = sanitizedConfig ?: sanitized
        val signature = legacySignature
        if (signature?.optBoolean("enableCustomSignature", false) == true && signature.optString("signingReference").isBlank()) {
            val rawUri = signature.optString("keystoreFileUri")
            if (rawUri.isNotBlank()) {
                val projectId = ProjectIdentity.ensure(projectDir)
                runCatching {
                    ProjectSigningCredentialStore.store(
                        context, projectId, Uri.parse(rawUri), signature.optString("keystoreAlias"),
                        signature.optString("keystoreStorePwd"), signature.optString("keystoreKeyPwd")
                    )
                }.onSuccess { reference ->
                    migrationTarget.put("signature", signature(reference, true))
                    AtomicProjectFiles.writeText(configFile, migrationTarget.toString(2))
                }
            }
        }
        return if (sanitized === sanitizedConfig) migrationTarget else sanitized
    }
}
