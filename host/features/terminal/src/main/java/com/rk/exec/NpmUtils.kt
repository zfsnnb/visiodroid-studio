package com.rk.exec

import io.github.z4kn4fein.semver.toVersionOrNull
import org.json.JSONObject

object NpmUtils {
    private const val REGISTRY = "https://registry.npmmirror.com"
    private const val OFFICIAL_REGISTRY = "https://registry.npmjs.org"

    suspend fun getInstalledVersion(packageName: String): String? {
        val result =
            ShellUtils.runUbuntu(
                command = arrayOf("npm", "--registry", REGISTRY, "list", "-g", "--prefix", "/usr", packageName, "--depth=0", "--json"),
                timeoutSeconds = 5L,
            )
        if (result.timedOut || result.exitCode != 0) return null

        return runCatching {
                val obj = JSONObject(result.output)
                obj.getJSONObject("dependencies").getJSONObject(packageName).getString("version")
            }
            .getOrNull()
    }

    suspend fun getLatestVersion(packageName: String): String? {
        val registries = listOf(REGISTRY, OFFICIAL_REGISTRY)
        for (registry in registries) {
            val result = ShellUtils.runUbuntu(
                command = arrayOf("npm", "--registry", registry, "view", packageName, "version"),
                timeoutSeconds = 20L,
            )
            if (!result.timedOut && result.exitCode == 0) return result.output
        }
        return null
    }

    suspend fun hasUpdate(packageName: String): Boolean {
        val currentVersion = getInstalledVersion(packageName)?.toVersionOrNull(false) ?: return false
        val latestVersion = getLatestVersion(packageName)?.toVersionOrNull(false) ?: return false
        return currentVersion < latestVersion
    }
}
