package com.zfsn.visiodroidstudio

private val signingFieldPatterns = mapOf(
    "enableV1Signing" to Regex("""enableV1Signing\s*=\s*(true|false)"""),
    "enableV2Signing" to Regex("""enableV2Signing\s*=\s*(true|false)"""),
    "enableV3Signing" to Regex("""enableV3Signing\s*=\s*(true|false)""")
)

private data class GradleBlock(val headerStart: Int, val bodyStart: Int, val end: Int) {
    fun body(source: String): String = source.substring(bodyStart + 1, end)
}

private fun stripGradleComments(content: String): String = content
    .replace(Regex("""(?s)/\*.*?\*/"""), "")
    .replace(Regex("""(?m)//.*$"""), "")

private fun findBlocks(source: String, header: Regex): List<GradleBlock> = header.findAll(source).map { match ->
    val openBrace = source.indexOf('{', match.range.first)
    check(openBrace >= 0) { "Gradle 块缺少左花括号：${match.value}" }
    var depth = 0
    var end = -1
    blockScan@ for (index in openBrace until source.length) {
        when (source[index]) {
            '{' -> depth++
            '}' -> {
                depth--
                if (depth == 0) {
                    end = index
                    break@blockScan
                }
            }
        }
    }
    check(end >= 0) { "Gradle 块花括号不完整：${match.value}" }
    GradleBlock(match.range.first, openBrace, end)
}.toList()

private fun requireSingleBlock(source: String, header: Regex, label: String): GradleBlock {
    val blocks = findBlocks(source, header)
    check(blocks.size == 1) { "$label 块缺失或重复" }
    return blocks.single()
}

private fun actualBuildTypes(buildTypesBody: String): Set<String> {
    val names = linkedSetOf<String>()
    Regex("""(?m)^\s*(release|debug)\s*\{""").findAll(buildTypesBody).forEach { names += it.groupValues[1] }
    Regex("""(?m)^\s*create\(\s*["']([^"']+)["']\s*\)\s*\{""").findAll(buildTypesBody).forEach { names += it.groupValues[1] }
    return names
}

data class GeneratedSigningConfig(
    val buildTypes: Set<String>,
    val effectiveSigningConfigByBuildType: Map<String, String>,
    val v1Enabled: Boolean,
    val v2Enabled: Boolean,
    val v3Enabled: Boolean
)

fun inspectSigningConfig(content: String): GeneratedSigningConfig {
    val source = stripGradleComments(content)
    val android = requireSingleBlock(source, Regex("""(?m)^\s*android\s*\{"""), "android").body(source)
    val signingConfigs = requireSingleBlock(android, Regex("""(?m)^\s*signingConfigs\s*\{"""), "signingConfigs")
    val release = requireSingleBlock(
        signingConfigs.body(android),
        Regex("""(?m)^\s*(?:create\(\s*["']release["']\s*\)|release)\s*\{"""),
        "release signingConfig"
    ).body(signingConfigs.body(android))
    val buildTypesBlock = requireSingleBlock(android, Regex("""(?m)^\s*buildTypes\s*\{"""), "buildTypes")
    val buildTypes = actualBuildTypes(buildTypesBlock.body(android))
    check(buildTypes.isNotEmpty()) { "buildTypes 未声明实际 build type" }
    val configureEach = requireSingleBlock(android, Regex("""(?m)^\s*buildTypes\.configureEach\s*\{"""), "buildTypes.configureEach")
    check(configureEach.headerStart > buildTypesBlock.end) { "buildTypes.configureEach 必须位于全部 build type 声明之后" }
    val sharedBinding = Regex("""signingConfig\s*=\s*signingConfigs\.getByName\(\s*["']([^"']+)["']\s*\)""")
    val bindings = sharedBinding.findAll(configureEach.body(android)).toList()
    check(bindings.size == 1) { "buildTypes.configureEach 缺少唯一共享 signingConfig" }
    check(!Regex("""\bsigningConfig\s*=""").containsMatchIn(android.substring(configureEach.end + 1))) {
        "共享 signingConfig 绑定之后存在覆盖"
    }
    val signingConfigName = bindings.single().groupValues[1]
    fun signingFlag(name: String): Boolean {
        val matches = signingFieldPatterns.getValue(name).findAll(release).toList()
        check(matches.size == 1) { "release signingConfig 字段缺失或重复：$name" }
        return matches.single().groupValues[1].toBoolean()
    }
    return GeneratedSigningConfig(
        buildTypes = buildTypes,
        effectiveSigningConfigByBuildType = buildTypes.associateWith { signingConfigName },
        v1Enabled = signingFlag("enableV1Signing"),
        v2Enabled = signingFlag("enableV2Signing"),
        v3Enabled = signingFlag("enableV3Signing")
    )
}

fun patchAndValidateSigningConfig(content: String, signingScheme: ApkSigningScheme): String {
    val expected = mapOf(
        "enableV1Signing" to signingScheme.v1,
        "enableV2Signing" to signingScheme.presetV2,
        "enableV3Signing" to signingScheme.presetV3
    )
    check(content.split("VDS_SIGNING_FLAGS_START").size == 2 && content.split("VDS_SIGNING_FLAGS_END").size == 2) {
        "签名模板缺少唯一 flags marker"
    }
    check(content.split("VDS_SIGNING_BINDING").size == 2) { "签名模板缺少唯一 binding marker" }
    val uncommented = stripGradleComments(content)
    val android = requireSingleBlock(uncommented, Regex("""(?m)^\s*android\s*\{"""), "android")
    val androidBody = android.body(uncommented)
    val signingConfigs = requireSingleBlock(androidBody, Regex("""(?m)^\s*signingConfigs\s*\{"""), "signingConfigs")
    val releaseSigning = requireSingleBlock(signingConfigs.body(androidBody), Regex("""(?m)^\s*(?:create\(\s*["']release["']\s*\)|release)\s*\{"""), "release signingConfig")
    val releaseSigningBody = releaseSigning.body(signingConfigs.body(androidBody))
    var patched = content
    val flagsStart = patched.indexOf("VDS_SIGNING_FLAGS_START")
    val flagsEnd = patched.indexOf("VDS_SIGNING_FLAGS_END")
    check(flagsStart < flagsEnd) { "签名 flags marker 顺序无效" }
    val flagsBody = patched.substring(flagsStart, flagsEnd)
    signingFieldPatterns.forEach { (field, pattern) ->
        check(pattern.findAll(releaseSigningBody).count() == 1) { "release signingConfig 字段缺失或重复：$field" }
        check(pattern.findAll(uncommented).count() == 1) { "签名模板字段位于 release 之外或重复：$field" }
        check(pattern.findAll(flagsBody).count() == 1) { "签名字段超出受控 marker：$field" }
        val replacement = "$field = ${expected.getValue(field)}"
        val match = pattern.find(patched, flagsStart) ?: error("签名字段不在受控 marker 内：$field")
        patched = patched.replaceRange(match.range, replacement)
    }
    expected.forEach { (field, value) ->
        check(Regex("""$field\s*=\s*$value""").findAll(patched).count() == 1) {
            "签名模板字段修补失败：$field"
        }
    }
    val inspected = inspectSigningConfig(patched)
    check(inspected.effectiveSigningConfigByBuildType.values.all { it == "release" }) {
        "存在未绑定 release signingConfig 的 build type"
    }
    check(inspected.v1Enabled == signingScheme.v1 && inspected.v2Enabled == signingScheme.presetV2 && inspected.v3Enabled == signingScheme.presetV3) {
        "签名方案修补结果与请求不一致"
    }
    return patched
}
