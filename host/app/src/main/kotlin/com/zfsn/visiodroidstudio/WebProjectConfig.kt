package com.zfsn.visiodroidstudio

// Web 项目无额外配置面板。
// 项目创建后将自动生成标准 HTML/CSS/JS 模板。
// 所有功能通过编辑器直接编辑 index.html 实现。

// 保留数据类供编译兼容
data class WebProjectConfigData(
    val placeholder: Boolean = true
)

enum class CacheStrategy(val displayName: String, val description: String) {
    NETWORK_FIRST("网络优先", "优先从网络获取，失败时使用缓存"),
    CACHE_FIRST("缓存优先", "优先使用缓存，失败时从网络获取"),
    NETWORK_ONLY("仅网络", "仅从网络获取，不使用缓存"),
    CACHE_ONLY("仅缓存", "仅使用缓存，不请求网络"),
    STALE_WHILE_REVALIDATE("后台更新", "使用缓存，同时在后台更新")
}
