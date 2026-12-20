package com.zfsn.visiodroidstudio.nativebridge

object NativeAbiSelection {
    fun resolve(
        nativeEnabled: Boolean,
        nativeAbis: List<String>,
        nodeEnabled: Boolean,
        nodeAbis: List<String>,
        phpEnabled: Boolean = false,
        phpAvailableAbis: List<String> = emptyList(),
        phpRequestedAbis: List<String> = emptyList(),
    ): List<String> {
        if (nodeEnabled) {
            require(nodeAbis.isNotEmpty()) { "Node 启用时至少需要一个有效 ABI" }
        }
        val selectedAbis = when {
            nativeEnabled && nodeEnabled -> {
                val intersection = NativeModuleConfig.normalizeAbis(nativeAbis).filter(nodeAbis.toSet()::contains)
                require(intersection.isNotEmpty()) {
                    "Node 与 Native 模块 ABI 没有交集，请调整 Node ABI 或 Native ABI 选择"
                }
                intersection
            }
            nativeEnabled -> NativeModuleConfig.normalizeAbis(nativeAbis)
            nodeEnabled -> nodeAbis.distinct()
            else -> emptyList()
        }
        if (!phpEnabled) return selectedAbis

        require(phpAvailableAbis.isNotEmpty()) { "当前设备没有可用的 PHP Runtime ABI" }
        val phpSet = phpAvailableAbis.toSet()
        val requestedPhpAbis = phpRequestedAbis.distinct().ifEmpty { phpAvailableAbis }
        val availablePhpAbis = requestedPhpAbis.filter(phpSet::contains)
        require(availablePhpAbis.isNotEmpty()) {
            "所选 ABI 不包含可用 PHP Runtime ABI：${phpAvailableAbis.joinToString()}"
        }
        if (selectedAbis.isEmpty()) return availablePhpAbis
        val intersection = selectedAbis.filter(availablePhpAbis.toSet()::contains)
        require(intersection.isNotEmpty()) {
            "所选 ABI 不包含可用 PHP Runtime ABI：${phpAvailableAbis.joinToString()}"
        }
        return intersection
    }
}
