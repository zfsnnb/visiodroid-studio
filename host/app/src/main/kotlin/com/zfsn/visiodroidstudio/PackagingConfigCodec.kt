package com.zfsn.visiodroidstudio

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import org.json.JSONObject

data class PackagingConfigState(
    val projectType: ProjectType,
    val packagingMode: ApkPackagingMode,
    val resourceMode: WebResourceMode,
    val enablePackageProtection: Boolean,
    val protectionOptions: Set<ProtectionOption> = emptySet()
)

fun normalizePackagingConfig(
    projectType: ProjectType,
    packagingMode: ApkPackagingMode,
    resourceMode: WebResourceMode,
    enablePackageProtection: Boolean,
    protectionOptions: Set<ProtectionOption> = emptySet()
): PackagingConfigState {
    val capabilities = PackagingCapabilities.forProjectType(projectType)
    val normalizedMode = capabilities.normalizeResourceMode(packagingMode, resourceMode)
    return PackagingConfigState(
        projectType = projectType,
        packagingMode = packagingMode,
        resourceMode = normalizedMode,
        enablePackageProtection = enablePackageProtection &&
            normalizedMode == WebResourceMode.BUNDLED_ASSETS &&
            capabilities.supportsPackaging(packagingMode) &&
            capabilities.supportsResourceMode(normalizedMode),
        protectionOptions = when {
            normalizedMode == WebResourceMode.BUNDLED_ASSETS &&
                enablePackageProtection &&
                capabilities.supportsPackaging(packagingMode) &&
                capabilities.supportsResourceMode(normalizedMode) -> protectionOptions
            // DEX/SO 资源模式不属于 packageProtection，但用户勾选的运行时
            // 检测项（Root/Hook/模拟器/VPN/多开/签名）仍需写入壳端配置。
            normalizedMode != WebResourceMode.BUNDLED_ASSETS ->
                ProtectionOption.runtimeDetectionOptions(protectionOptions)
            else -> emptySet()
        }
    )
}

object PackagingConfigCodec {
    fun writeInto(json: JSONObject, state: PackagingConfigState): PackagingConfigState {
        val normalized = normalizePackagingConfig(state.projectType, state.packagingMode, state.resourceMode, state.enablePackageProtection)
        json.put("projectType", normalized.projectType.name)
        json.put("packagingMode", normalized.packagingMode.name)
        json.put("resourceMode", normalized.resourceMode.name)
        json.put("enablePackageProtection", normalized.enablePackageProtection)
        json.put("protectionOptions", normalized.protectionOptions.map { it.name }.sorted())
        return normalized
    }

    fun readFrom(json: JSONObject): PackagingConfigState = normalizePackagingConfig(
        runCatching { ProjectType.valueOf(json.optString("projectType", ProjectType.WEB.name)) }.getOrDefault(ProjectType.WEB),
        ApkPackagingMode.fromName(json.optString("packagingMode", null)),
        WebResourceMode.fromName(json.optString("resourceMode", null)),
        json.optBoolean("enablePackageProtection", false),
        json.optJSONArray("protectionOptions")?.let { options ->
            buildSet {
                for (index in 0 until options.length()) {
                    runCatching { add(ProtectionOption.valueOf(options.optString(index))) }
                }
            }
        } ?: emptySet()
    )

    fun write(file: File, state: PackagingConfigState) {
        file.writeText(encode(state))
    }

    fun read(file: File): PackagingConfigState = decode(file.readText())

    fun encode(state: PackagingConfigState): String {
        val normalized = normalizePackagingConfig(
            state.projectType,
            state.packagingMode,
            state.resourceMode,
            state.enablePackageProtection
        )
        return buildJsonObject {
            put("projectType", normalized.projectType.name)
            put("packagingMode", normalized.packagingMode.name)
            put("resourceMode", normalized.resourceMode.name)
            put("enablePackageProtection", normalized.enablePackageProtection)
            put("protectionOptions", buildJsonArray {
                normalized.protectionOptions.map { it.name }.sorted().forEach { add(JsonPrimitive(it)) }
            })
        }.toString()
    }

    fun decode(content: String): PackagingConfigState {
        val json = Json.parseToJsonElement(content).let {
            require(it is kotlinx.serialization.json.JsonObject) { "项目打包配置必须是 JSON 对象" }
            it
        }
        val projectType = json["projectType"]?.jsonPrimitive?.content?.let { value ->
            ProjectType.values().firstOrNull { it.name.equals(value, ignoreCase = true) }
        } ?: ProjectType.WEB
        val packagingMode = ApkPackagingMode.fromName(json["packagingMode"]?.jsonPrimitive?.content)
        val resourceMode = WebResourceMode.fromName(json["resourceMode"]?.jsonPrimitive?.content)
        val protectionEnabled = json["enablePackageProtection"]?.jsonPrimitive?.booleanOrNull ?: false
        val protectionOptions = json["protectionOptions"]?.let { element ->
            (element as? kotlinx.serialization.json.JsonArray)?.mapNotNull {
                runCatching { ProtectionOption.valueOf(it.jsonPrimitive.content) }.getOrNull()
            }?.toSet()
        } ?: emptySet()
        return normalizePackagingConfig(projectType, packagingMode, resourceMode, protectionEnabled, protectionOptions)
    }
}
