package com.zfsn.visiodroidstudio

/**
 * 打包保护 - 保护层枚举
 *
 * 设计原则：
 *  - 每项对应一个独立的安全增强手段，可多选叠加
 *  - 所有加密均基于标准库（javax.crypto / BouncyCastle），确保前后端对齐可解密
 *  - 运行时保护（签名校验、Root检测等）在壳端 onCreate 时执行，检测到异常立即终止
 */
enum class ProtectionOption(
    val displayName: String,
    val description: String
) {
    // ══════════════════════════════════════════════════════════════
    //  资源加密（打包阶段执行）
    // ══════════════════════════════════════════════════════════════

    AES_256_GCM(
        "AES-256-GCM 加密",
        "认证加密（AEAD），256 位密钥，内置完整性校验，防篡改"
    ),

    AES_256_CBC_HMAC(
        "旧版 CBC/HMAC（兼容）",
        "兼容旧配置读取，构建时统一使用 AES-256-GCM"
    ),

    CHACHA20_POLY1305(
        "旧版 ChaCha20（兼容）",
        "兼容旧配置读取，构建时统一使用 AES-256-GCM"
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
        "旧版反调试（兼容）",
        "兼容旧配置读取，构建时使用 AES 资源保护"
    ),

    FILENAME_HASH(
        "文件名与后缀混淆",
        "将加密资源写入随机文件名和随机后缀，运行时通过加密配置映射回原始路径"
    ),

    JUNK_INJECTION(
        "旧版垃圾注入（兼容）",
        "兼容旧配置读取，构建时使用 AES-GCM 认证加密"
    ),

    CONFIG_OBFUSCATE(
        "旧版配置混淆（兼容）",
        "兼容旧配置读取，构建时使用 AES-GCM 资源保护"
    ),

    JS_OBFUSCATE(
        "旧版 JS 混淆（兼容）",
        "兼容旧配置读取，构建时重点保护 HTML、CSS 与 PHP 资源"
    ),

    INTEGRITY_CHECK(
        "资源清单校验",
        "AES-GCM 认证加密外额外生成 SHA-256 清单，便于启动校验与诊断"
    ),

    // ══════════════════════════════════════════════════════════════
    //  运行时保护（壳端 onCreate 时执行）
    // ══════════════════════════════════════════════════════════════

    SIGNATURE_VERIFY(
        "APK 签名校验（基础）",
        "启动时用 PackageManager 比对签名指纹，防二次打包重签名发布"
    ),

    SIGNATURE_NATIVE_VERIFY(
        "Native 完整验签",
        "SO 内重算 APK 内容摘要并用证书公钥验证 v2/v3 签名，拦截改包、签名块嫁接与重签名"
    ),

    SIGNATURE_KEY_BINDING(
        "密钥绑定证书",
        "资源解密密钥绑定实际证书指纹，即使校验被 patch，重签名包也无法解密"
    ),

    SIGNATURE_ANTI_HOOK(
        "JNI/反 Hook 校验",
        "校验 JNI 函数表归属、类身份、libc 文件 API 与注入框架特征"
    ),

    SIGNATURE_HW_BINDING(
        "硬件认证绑包",
        "用 KeyStore 硬件密钥的认证证书（TEE/StrongBox）携带安装包签名摘要，改包或重签后认证链失效"
    ),

    ANTI_DEBUG_RUNTIME(
        "反调试检测",
        "检测 ptrace 附加、可写可执行段与调试器特征"
    ),

    ENV_INTEGRITY(
        "环境完整性检测",
        "Bootloader/验证启动、内核版本一致性、SELinux 状态、模拟器节点与可疑工具文件"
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

    /**
     * 【新增】截屏/录屏防护
     * 对 Activity 窗口设置 FLAG_SECURE，系统级别阻止截图、录屏，
     * 以及在最近任务列表中隐藏应用内容缩略图。
     */
    SCREENSHOT_PROTECT(
        "截屏录屏防护",
        "FLAG_SECURE 系统级阻止截图录屏，防止内容泄露"
    ),

    /**
     * 【新增】VPN / 代理检测
     * 检测系统是否开启了 VPN 网络接口（tun0/ppp0 等）或配置了全局 HTTP 代理，
     * 防止中间人攻击分析网络流量和资源内容。
     */
    VPN_PROXY_DETECT(
        "VPN/代理检测",
        "检测 VPN 隧道及 HTTP 代理配置，防流量劫持分析"
    ),

    /**
     * 【新增】应用多开/克隆检测
     * 检测平行空间（Parallel Space）、双开助手（Dual Space）、
     * VirtualApp 等常见多开框架包名及 APK 路径特征。
     */
    CLONE_APP_DETECT(
        "多开/克隆检测",
        "检测平行空间/VirtualApp/双开助手，防止应用克隆运行"
    ),

    // ══════════════════════════════════════════════════════════════
    //  进阶动态/静态防护（默认全部关闭，用户按需勾选）
    //  注意：开启会带来额外 CPU/内存开销，低端设备可能卡顿，
    //  请根据目标用户设备性能决定是否启用。
    // ══════════════════════════════════════════════════════════════

    /**
     * 【新增】SO 代码段分段加密（按需解密）
     * 磁盘上的 .text 分段加密，dlopen 后由 _init 解密当前执行段，
     * 执行完覆盖擦除。显著提升静态分析难度（IDA/Ghidra/AI 无法直接还原）。
     * 开启后 CPU 开销上升（每次调用走解密），低端设备慎用。
     */
    SO_SECTION_ENCRYPT(
        "SO 分段加密（高开销）",
        "SO .text 分段加密按需解密，显著提升静态分析难度，CPU 开销上升"
    ),

    /**
     * 【新增】内存页动态权限保护
     * 代码页默认不可执行，调用前 mprotect 临时切 READ+EXEC，
     * 调用完切回只读，对抗内存 dump 与注入。
     */
    MEMORY_PAGE_PROTECT(
        "内存页权限保护",
        "mprotect 动态切换代码页权限，对抗内存 dump"
    ),

    /**
     * 【新增】Dex-SO 双向联动校验
     * Java 调用 JNI 携带动态 token，SO 校验 token 合法性；
     * 同时 SO 校验 Dex 完整性，Dex 反向校验 SO 内存镜像。
     * 单一层被篡改另一层立即感知，防"静动打通线路"。
     */
    DEX_SO_LINKAGE(
        "Dex-SO 双向联动",
        "JNI 动态 token + 跨层完整性互验，防静动联破"
    ),

    /**
     * 【新增】ELF 段擦除（构建后处理）
     * 编译产物后抹掉 .symtab/.strtab 符号表与调试符号，
     * 提高 IDA/Ghidra 函数识别难度。
     */
    ELF_SECTION_STRIP(
        "ELF 段擦除",
        "抹除 .symtab/.strtab 与调试符号，提高静态识别难度"
    ),

    /**
     * 【新增】导入表混淆 + 导出表隐藏
     * 抹除导出符号、伪造虚假导入表，拦截 dlopen/dlsym 对自身符号的查询。
     */
    IMPORT_EXPORT_OBFUSCATE(
        "导入导出表混淆",
        "隐藏导出符号 + 伪造导入表，拦截符号查询"
    );

    companion object {
        /** 壳端启动时执行、与资源加密无关的检测项。 */
        val RUNTIME_DETECTION_OPTIONS: Set<ProtectionOption> = setOf(
            SIGNATURE_VERIFY,
            ROOT_DETECT,
            EMULATOR_DETECT,
            HOOK_DETECT,
            SCREENSHOT_PROTECT,
            VPN_PROXY_DETECT,
            CLONE_APP_DETECT
        )

        /** DEX/SO 资源模式下保留用户选择的运行时检测项。 */
        fun runtimeDetectionOptions(options: Set<ProtectionOption>): Set<ProtectionOption> =
            options.filterTo(linkedSetOf()) { it in RUNTIME_DETECTION_OPTIONS }
    }
}