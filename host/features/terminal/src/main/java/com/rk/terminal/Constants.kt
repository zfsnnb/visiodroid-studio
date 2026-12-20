package com.rk.terminal

private val ROOTFS_BASES =
    listOf(
        "https://mirrors.ustc.edu.cn/ubuntu-cdimage/ubuntu-base/releases/24.04.3/release",
        "https://mirrors.huaweicloud.com/ubuntu-cdimage/ubuntu-base/releases/24.04.3/release",
        "https://mirrors.aliyun.com/ubuntu-cdimage/ubuntu-base/releases/24.04.3/release",
        "https://github.com/Xed-Editor/Karbon-PackagesX/releases/download/ubuntu",
    )

private fun rootfsUrls(fileName: String): List<String> = ROOTFS_BASES.map { "$it/$fileName" }

val ROOTFS_ARM = rootfsUrls("ubuntu-base-24.04.3-base-armhf.tar.gz")
val ROOTFS_ARM64 = rootfsUrls("ubuntu-base-24.04.3-base-arm64.tar.gz")
val ROOTFS_X64 = rootfsUrls("ubuntu-base-24.04.3-base-amd64.tar.gz")