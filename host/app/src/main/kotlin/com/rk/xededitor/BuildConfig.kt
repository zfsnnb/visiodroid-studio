package com.rk.xededitor

/**
 * Xed-Editor 侧 BuildConfig 的适配桩。
 *
 * 上游 core:main 模块的 namespace 是 `com.rk.xededitor`，因此其代码通过
 * `com.rk.xededitor.BuildConfig` 访问构建期常量。VDS 把这些代码并入 :app
 * 的 sourceSet，namespace 为 `com.zfsn.visiodroidstudio`，故在此提供同名桩，
 * 转发到 VDS 自身的 BuildConfig。
 */
object BuildConfig {
    val DEBUG = com.zfsn.visiodroidstudio.BuildConfig.DEBUG

    /**
     * 上游用于在 LSP 日志报告头部标注源码版本。VDS 构建不注入 git 提交哈希，
     * 因此返回固定占位值；调用方会取前 8 个字符，所以长度必须 >= 8。
     */
    const val GIT_COMMIT_HASH: String = "vdsbuild-local"
}
