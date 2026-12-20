package com.zfsn.visiodroidstudio

import org.json.JSONObject
import java.io.File
import java.util.UUID

object ProjectIdentity {
    private const val ID_KEY = "id"
    private val stableIdPattern = Regex("^[A-Za-z0-9._:-]{1,128}$")

    fun isValid(value: String): Boolean = stableIdPattern.matches(value)

    fun resolve(projectJsonId: String?, configJsonId: String?, generate: () -> String = { UUID.randomUUID().toString() }): String =
        listOf(projectJsonId, configJsonId).firstOrNull { isValid(it.orEmpty()) } ?: generate()

    fun ensure(projectDir: File): String {
        val projectFile = File(projectDir, "project.json")
        val configFile = File(projectDir, "project_config.json")
        val projectJson = readObject(projectFile)
        val configJson = readObject(configFile)
        val id = resolve(projectJson.optString(ID_KEY), configJson.optString(ID_KEY))
        val updates = linkedMapOf<File, String>()
        if (!projectFile.exists() || projectJson.optString(ID_KEY) != id) {
            projectJson.put(ID_KEY, id)
            updates[projectFile] = projectJson.toString(2)
        }
        if (!configFile.exists() || configJson.optString(ID_KEY) != id) {
            configJson.put(ID_KEY, id)
            updates[configFile] = configJson.toString(2)
        }
        AtomicProjectFiles.writePair(updates)
        return id
    }

    fun put(json: JSONObject, projectId: String): JSONObject {
        require(isValid(projectId)) { "项目 ID 无效" }
        return json.put(ID_KEY, projectId)
    }

    private fun readObject(file: File): JSONObject =
        file.takeIf(File::isFile)?.let { runCatching { JSONObject(it.readText()) }.getOrNull() } ?: JSONObject()
}
