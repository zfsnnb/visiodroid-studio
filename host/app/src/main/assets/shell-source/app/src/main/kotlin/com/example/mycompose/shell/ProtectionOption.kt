package com.example.mycompose.shell

/**
 * 打包保护 - 保护层枚举（壳端本地真实定义）
 *
 * 说明：
 * 1. 壳端与打包端共享同一套 option 名称，确保保护链路可编译、可落地。
 * 2. 旧包名 com.zfsn.visiodroidstudio 通过 typealias 进行桥接，避免旧代码失效。
 */
enum class ProtectionOption(
    val displayName: String,
    val description: String
) {
    AES_256_GCM(
        "AES-256-GCM 加密",
        "认证加密（AEAD），256 位密钥，内置完整性校验，防篡改"
    ),
    AES_256_CBC_HMAC(
        "AES-256-CBC + HMAC 加密",
        "对称加密 + 消息认证码，兼容性好，双重保障"
    ),
    CHACHA20_POLY1305(
        "ChaCha20-Poly1305 加密",
        "流式认证加密，移动端低功耗，API 28+ 原生支持"
    ),
    KEY_DERIVATION(
        "PBKDF2 动态密钥派生",
        "随机盐 + 包名 PBKDF2 派生，防止密钥跨包复用"
    ),
    MEMORY_ONLY(
        "内存直读不落地",
        "解密结果仅存内存，不写入存储介质，防 dump"
    ),
    ANTI_DEBUG(
        "JS 反调试注入",
        "入口 JS 注入反调试检测，触发后清空内容"
    ),
    FILENAME_HASH(
        "文件名与后缀混淆",
        "将加密资源写入随机文件名和随机后缀，运行时通过加密配置映射回原始路径"
    ),
    JUNK_INJECTION(
        "垃圾数据注入",
        "加密数据中随机插入无效块，干扰暴力破解"
    ),
    CONFIG_OBFUSCATE(
        "配置文件混淆",
        "配置文件使用随机文件名与随机后缀，并通过 AES-256-GCM + PBKDF2 加密"
    ),
    JS_OBFUSCATE(
        "JS 代码混淆",
        "字符串 Unicode 转义 + 十六进制编码，提高静态分析难度"
    ),
    INTEGRITY_CHECK(
        "资源完整性校验",
        "打包时生成 SHA-256 清单，启动时验证所有资源防篡改"
    ),
    SIGNATURE_VERIFY(
        "APK 签名校验",
        "启动时校验签名指纹，防二次打包重签名发布"
    ),
    ROOT_DETECT(
        "Root 环境检测",
        "检测 su/Magisk/SuperSU，Root 设备拒绝加载资源"
    ),
    EMULATOR_DETECT(
        "模拟器检测",
        "检测 QEMU/AVD/Genymotion，模拟器环境拒绝启动"
    ),
    HOOK_DETECT(
        "Hook 框架检测",
        "检测 Frida/Xposed/LSPosed，发现注入立即终止"
    ),
    SCREENSHOT_PROTECT(
        "截屏录屏防护",
        "FLAG_SECURE 系统级阻止截图录屏，防止内容泄露"
    ),
    VPN_PROXY_DETECT(
        "VPN/代理检测",
        "检测 VPN 隧道及 HTTP 代理配置，防流量劫持分析"
    ),
    CLONE_APP_DETECT(
        "多开/克隆检测",
        "检测平行空间/VirtualApp/双开助手，防止应用克隆运行"
    ),
    ADB_DEBUG_DETECT(
        "ADB/开发者模式检测",
        "检测开发者选项与 ADB 调试开启状态，降低动态调试风险"
    ),
    DEBUGGER_DETECT(
        "调试器附着检测",
        "检测 Debugger 附着、tracerpid 和调试状态，阻断动态调试"
    ),
    INSTALLER_VERIFY(
        "安装源校验",
        "校验安装来源，降低非官方渠道重打包分发风险"
    )
}
