pluginManagement {
    repositories {
        // 本机网络实测：repo1.maven.org 可直连，而 mavenCentral() 默认的
        // repo.maven.apache.org DNS 解析失败，故显式使用 repo1。
        maven("https://repo1.maven.org/maven2")
        // dl.google.com 在本机不可达，阿里云 google 为同源代理。
        maven("https://maven.aliyun.com/repository/google")
        google()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        // 本机网络实测：repo1.maven.org 可直连，而 mavenCentral() 默认的
        // repo.maven.apache.org DNS 解析失败，故显式使用 repo1。
        maven("https://repo1.maven.org/maven2")
        // dl.google.com 在本机不可达，阿里云 google 为同源代理。
        maven("https://maven.aliyun.com/repository/google")
        google()
        // 新增 JitPack 仓库，用来拉取 compose-code-editor
        maven { url = uri("https://jitpack.io") }
        // Eclipse 仓库，用来拉取 LSP4J（editor-lsp 依赖）
        maven { url = uri("https://repo.eclipse.org/content/groups/releases/") }
    }
}

rootProject.name = "VisioDroidStudio"
include(":app")
include(":baselineprofile")
include(":core:resources")
include(":core:components")
include(":features:terminal:link2symlink")
include(":features:terminal:xed-cli")
// soraX：vendored 的 sora-editor fork，提供 editor-lsp 所需的
// pull-based provider API（上游 io.github.rosemoe:editor 产物中不存在）
include(":soraX:editor")
include(":soraX:editor-lsp")
include(":soraX:language-textmate")
include(":soraX:oniguruma-native")
