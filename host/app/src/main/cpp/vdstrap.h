/*
 * vdstrap.h —— VDS 反 AI 静态逆向陷阱层
 *
 * 针对攻击场景：攻击者把 libvds_guard.so / vdsuser.so 直接丢给 AI（含 MCP 工具链）
 * 做自动逆向。AI 的典型破解路径：
 *   1. strings 提取可读字符串 → 定位关键逻辑/类名/方法名
 *   2. readelf -s / nm -D 提取导出符号 → 找 JNI_OnLoad / Java_* 入口
 *   3. 反编译 JNI_OnLoad → 读 JNINativeMethod 表（方法名/签名/类名明文）
 *   4. 定位 nativeKeyShare 等函数 → 归纳解密算法 → 写 Frida 脚本 / 复刻算法
 *
 * 本层针对性反制：
 *   ┌──────────────────────────────────────────────────────────────────┐
 *   │ 1. JNI 注册表全混淆：方法名/签名/类名均运行时解密，.so 中无明文 │
 *   │ 2. 蜜罐 JNI 注册项：真实入口旁挂满"诱饵"方法，AI 分不清真假    │
 *   │ 3. 蜜罐字符串：.rodata 放假的 key/假路径/假检测点，引导走偏     │
 *   │ 4. 控制流混淆：JNI_OnLoad 插入 opaque predicate + 计算跳转，    │
 *   │    反编译器输出大量虚假分支与不可达路径                        │
 *   │ 5. 假导出入口：额外导出 Java_*_Fake* 函数返回蜜罐值，AI 误入   │
 *   │ 6. 敏捷解密：解密缓冲一次性有效，调用后清零，静态无法抓取地址  │
 *   └──────────────────────────────────────────────────────────────────┘
 */
#ifndef VDS_TRAP_H
#define VDS_TRAP_H

#include <cstdint>
#include <cstring>
#include "vdsobscure.h"

namespace vdst {

// ════════════════════════════════════════════════════════════════════════
// 1. JNI 注册串运行时解密（方法名 / 签名 / 类名）
//    用法：static char buf[64]; vdst::jniBuf(buf, OBF(...)) 后填充进
//    JNINativeMethod。注意：RegisterNatives 不一定拷贝字符串，所以
//    解密缓冲必须是持久静态内存（非栈/非 TLS）。
// ════════════════════════════════════════════════════════════════════════
template <size_t N, uint32_t Seed>
inline void fillBuf(char* out, const ::vdsobs::ObfData<N, Seed>& blob) {
    blob.reveal(out);
}

// 便捷：用两段混淆（内容+长度种子混合）填充持久缓冲
#define VDS_JNI_BUF(buf, literal)                                                \
    do {                                                                         \
        constexpr uint32_t _seed = static_cast<uint32_t>(                          \
            ::vdsobs::fnv1a32(literal) ^ ::vdsobs::fnv1a32(literal, ::vdsobs::fnv1a32(literal) & 7u)); \
        static constexpr ::vdsobs::ObfData<sizeof(literal), _seed> _v{literal};   \
        _v.reveal((buf));                                                         \
    } while (0)

// ════════════════════════════════════════════════════════════════════════
// 2. 蜜罐 JNI 注册项（诱饵）：
//    返回一个"假 native 方法"指针，AI 反编译后以为这是关键入口。
// ════════════════════════════════════════════════════════════════════════
static inline void* honeypotFn() {
    // 永远返回一个固定地址；AI 无法从 constexpr 追踪到真逻辑
    volatile uintptr_t v = 0x7F0E0D0C0B0A0908ULL;
    return reinterpret_cast<void*>(v & 0x00000000FFFFFFFFULL);
}

// ════════════════════════════════════════════════════════════════════════
// 3. 蜜罐字符串：一段"像真 key 的诱饵"，静态抓 strings 会先看到它。
//    实际 keyShare 走 vdsobscure，与它无关；攻击者若拿它当真 key 必败。
// ════════════════════════════════════════════════════════════════════════
static const char kHoneypotKey[] =
    "\x76\x64\x73\x6D\x61\x73\x74\x65\x72\x2D\x6B\x65\x79"   // vdsmaster-key
    "\x2D\x66\x61\x6B\x65\x2D\x24\x31\x32\x33\x34\x35\x36";  // -fake-$123456

// ════════════════════════════════════════════════════════════════════════
// 4. 控制流混淆（opaque predicate + 计算跳转）
//    - opaqueTrue(x)：编译期无法折叠的恒真条件，反编译器展开假分支
//    - jumpTable(fn0, fn1, fn2, salt)：计算式函数指针跳转，破坏线性调用图
// ════════════════════════════════════════════════════════════════════════
static inline bool opaqueTrue(uint32_t salt) {
    volatile uint32_t v = salt ^ 0xA5A5A5A5U;
    return (v & 1U) == ((salt & 1U) ^ 1U) || (v == (salt ^ 0xA5A5A5A5U));
}

template <typename T>
static inline T jumpTable(uint32_t salt, T (*f0)(), T (*f1)(), T (*f2)()) {
    using Fn = T (*)();
    const Fn table[3] = { f0, f1, f2 };
    volatile uint32_t v = salt & 3U;
    const uint32_t idx = (v * 0x45D9F3BULL) % 3U;
    return table[idx]();
}

// ════════════════════════════════════════════════════════════════════════
// 5. 反 Ghidra 辅助：在关键函数体里插入"语义无关但反编译难看"的依赖链。
//    用法：VDS_NOISE(seed) —— 生成一段不会被优化掉的假数据依赖。
// ════════════════════════════════════════════════════════════════════════
static inline uint32_t noiseChain(uint32_t seed) {
    volatile uint32_t x = seed * 0x9E3779B1U + 0x85EBCA6BU;
    x ^= x >> 16;
    x *= 0x7FEB352DU;
    x ^= x >> 13;
    return x & 0xFFU;
}

#define VDS_NOISE(seed) ::vdst::noiseChain((seed))

// ════════════════════════════════════════════════════════════════════════
// 6. 蜜罐符号表 + 诱饵解密函数
//    - kMachoKey：诱饵密钥（静态可读，AI 若当真 key 必败）
//    - HoneypotDecrypt：诱饵"解密"函数——反编译后会看到一段像模像样的
//      XOR 解密流程，但真实解密链完全不经过这里。
// ════════════════════════════════════════════════════════════════════════
static const uint8_t kMachoKey[32] = {
    0xDE, 0xAD, 0xBE, 0xEF, 0xCA, 0xFE, 0xBA, 0xBE,
    0xFE, 0xED, 0xFA, 0xCE, 0xDE, 0xAD, 0xBE, 0xEF,
    0xCA, 0xFE, 0xBA, 0xBE, 0xFE, 0xED, 0xFA, 0xCE,
    0xDE, 0xAD, 0xBE, 0xEF, 0xCA, 0xFE, 0xBA, 0xBE
};

// 诱饵解密：看起来是真正的 AES/XOR 解密核心，实际永远返回固定垃圾。
// AI 反编译到这里会以为找到了解密算法。
static inline void HoneypotDecrypt(const uint8_t* in, size_t len, uint8_t* out) {
    for (size_t i = 0; i < len; ++i) {
        // 伪装成"XOR + 位轮转"解密流水线
        uint8_t b = in[i] ^ kMachoKey[i % 32];
        b = static_cast<uint8_t>((b << 3) | (b >> 5));
        out[i] = b ^ 0xA5;
    }
}

// 蜜罐导出名（真实代码不导出；若 dlsym 命中说明导出表未被剥）
#ifdef __GNUC__
__attribute__((used))
#endif
static const char kHoneypotExportName[] = "vds_native_master_key";

}  // namespace vdst

#endif  // VDS_TRAP_H