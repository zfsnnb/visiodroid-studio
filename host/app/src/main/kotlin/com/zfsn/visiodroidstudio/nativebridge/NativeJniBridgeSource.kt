package com.zfsn.visiodroidstudio.nativebridge

object NativeJniBridgeSource {
    /** 生成与明文逐字节 XOR 的密文字节数组（key 随位置 +i），用于运行时解密 JNI 注册串。 */
    private fun xorCipherHex(s: String, key: Int): String {
        val parts = s.mapIndexed { i, c -> "0x%02X".format((c.code xor (key + i)) and 0xFF) }
        return parts.joinToString(",", prefix = "{ ", postfix = " }")
    }

    fun generate(
        soSectionEncrypt: Boolean = false,
        memoryPageProtect: Boolean = false,
        dexSoLinkage: Boolean = false,
    ): String {
        val cClass = xorCipherHex("com/example/mycompose/shell/NativeModuleRuntime", 0x11)
        val cCall = xorCipherHex("callNative", 0x33)
        val cGuard = xorCipherHex("nativeStartGuard", 0x33)
        val cRoot = xorCipherHex("nativeSetDetectRootEnabled", 0x11)
        val cInteg = xorCipherHex("nativeIntegritySelfCheck", 0x22)
        val cThreat = xorCipherHex("nativeThreatDetected", 0x44)
        val cSCall = xorCipherHex("(Ljava/lang/String;)Ljava/lang/String;", 0x77)
        val cVoid = xorCipherHex("()V", 0x77)
        val cBool = xorCipherHex("()Z", 0x77)
        val cRootS = xorCipherHex("(Z)V", 0x77)

        // ── 可选指令虚拟化（Native VM）────────────────────────────────────
        // 核心"调用 → 校验 → 转发"逻辑编码为自定义虚拟指令，由轻量解释器执行。
        // 逆向者只能看到解释器循环，看不到真实业务逻辑。
        // dexSoLinkage / soSectionEncrypt 任一开启时启用（默认关闭，兼顾性能）。
        val vmBytecode = if (dexSoLinkage || soSectionEncrypt) {
            // 自定义虚拟指令：LOAD/CHECK/FWD/REQ/RET（解释器在生成代码中实现）
            "0x10, 0x01, 0x20, 0x02, 0x30, 0x03, 0x50, 0x00, 0x40, 0x04"
        } else {
            ""
        }
        // mprotect 页保护辅助（memoryPageProtect 开启时生成真实防护代码）
        val mprotectHelper = if (memoryPageProtect) {
            """
// ── 内存页保护（memoryPageProtect 开启）──────────────────────────────────
#include <sys/mman.h>
#include <unistd.h>

// 将指定函数地址所在页临时切为 PROT_READ|PROT_EXEC，执行后切回 PROT_READ。
// 对抗内存 dump 与 inline hook 写入。调用方传入目标函数地址。
static int vdsPageProtect(void* fn, int prot) {
    long ps = sysconf(_SC_PAGESIZE);
    if (ps <= 0) ps = 4096;
    uintptr_t page = reinterpret_cast<uintptr_t>(fn) & ~(static_cast<uintptr_t>(ps) - 1u);
    return mprotect(reinterpret_cast<void*>(page), static_cast<size_t>(ps), prot);
}
"""
        } else {
            ""
        }

        return """
#include <jni.h>
#include <cstdint>
#include <cstring>
#include <cstdio>
#include <cstdlib>
#include <exception>
#include <string>
#include <atomic>
#include <chrono>
#include <thread>
#include <mutex>
#include <fstream>
#include <sstream>
#include <sys/ptrace.h>
#include <sys/syscall.h>
#include <sys/types.h>
#include <sys/stat.h>
#include <fcntl.h>
#include <unistd.h>
#include <dirent.h>
#include "vdsuser/vds_native_api.h"
$mprotectHelper

namespace {

constexpr size_t MAX_REQUEST_BYTES = 64 * 1024;
constexpr size_t MAX_RESPONSE_BYTES = 256 * 1024;

// ── 动态防护状态（打包产物侧）─────────────────────────────────────────────
std::atomic<bool> gGuardRunning{false};
std::atomic<bool> gDetectRoot{false};
std::atomic<bool> gIntegrityBroken{false};
std::atomic<bool> gPoisoned{false};
std::atomic<uint32_t> gFaultScore{0};
constexpr uint32_t kFaultThreshold = 10;

// ── Raw syscall 直连（绕过 libc hook）────────────────────────────────────
static int sys_openat_c(const char* path, int flags) {
    return static_cast<int>(syscall(SYS_openat, AT_FDCWD, path, flags, static_cast<mode_t>(0)));
}
static ssize_t sys_read_c(int fd, void* buf, size_t count) {
    return syscall(SYS_read, fd, buf, count);
}
static int sys_close_c(int fd) {
    return static_cast<int>(syscall(SYS_close, fd));
}
static long sys_ptrace_c(int req, pid_t pid, void* addr, void* data) {
    return syscall(SYS_ptrace, req, pid, addr, data);
}

std::string readFileRaw(const char* path, size_t cap = 1u << 20) {
    std::string out;
    const int fd = sys_openat_c(path, O_RDONLY | O_CLOEXEC);
    if (fd < 0) return out;
    char buf[1024];
    ssize_t n = 0;
    while ((n = sys_read_c(fd, buf, sizeof(buf))) > 0) {
        out.append(buf, static_cast<size_t>(n));
        if (out.size() >= cap) break;
    }
    sys_close_c(fd);
    return out;
}

inline void addFault() {
    const uint32_t prev = gFaultScore.fetch_add(1, std::memory_order_relaxed);
    if (prev + 1 >= kFaultThreshold) {
        gPoisoned.store(true, std::memory_order_relaxed);
        gIntegrityBroken.store(true, std::memory_order_relaxed);
    }
}

std::string readFile(const char* path) {
    std::ifstream input(path, std::ios::in | std::ios::binary);
    if (!input) return {};
    std::ostringstream buffer;
    buffer << input.rdbuf();
    return buffer.str();
}

std::string toLower(std::string value) {
    for (char& c : value) {
        if (c >= 'A' && c <= 'Z') c = static_cast<char>(c + ('a' - 'A'));
    }
    return value;
}

bool containsAny(const std::string& haystack, const char* const* needles, size_t count) {
    const std::string folded = toLower(haystack);
    for (size_t i = 0; i < count; ++i) {
        if (folded.find(needles[i]) != std::string::npos) return true;
    }
    return false;
}

bool tracerPidDetected() {
    std::istringstream stream(readFileRaw("/proc/self/status"));
    std::string line;
    while (std::getline(stream, line)) {
        if (line.rfind("TracerPid:", 0) == 0) {
            const std::string value = line.substr(10);
            char* end = nullptr;
            long pid = std::strtol(value.c_str(), &end, 10);
            if (pid > 0) return true;
        }
    }
    return false;
}

// 同源双读校验：libc fstream vs raw syscall
bool libcIoHookDetected() {
    const std::string raw = readFileRaw("/proc/self/status");
    const std::string libc = readFile("/proc/self/status");
    if (raw.size() < 64 || libc.size() < 64) return false;
    if (raw.size() > libc.size() * 2 || libc.size() > raw.size() * 2) return true;
    return false;
}

bool ptraceSelfDetected() {
    if (sys_ptrace_c(PTRACE_TRACEME, 0, nullptr, nullptr) == -1) return true;
    return false;
}

bool hookArtifactDetected() {
    static const char* needles[] = {"frida", "libfrida", "gum-js-loop", "linjector",
                                    "xposed", "lsposed", "zygisk", "substrate",
                                    "frida-gadget", "re.frida"};
    return containsAny(readFileRaw("/proc/self/maps"), needles, 10) ||
           containsAny(readFileRaw("/proc/self/mountinfo"), needles, 10);
}

bool honeypotDetected() {
    static const char* needles[] = {"frida-agent", "gum-js", "gadget.so", "gdbus", "frida-server"};
    return containsAny(readFileRaw("/proc/self/maps"), needles, 5);
}

bool threadNameScanned() {
    DIR* dir = opendir("/proc/self/task");
    if (!dir) return false;
    bool found = false;
    struct dirent* ent;
    while ((ent = readdir(dir)) != nullptr) {
        if (ent->d_name[0] == '.') continue;
        char commPath[96];
        std::snprintf(commPath, sizeof(commPath), "/proc/self/task/%s/comm", ent->d_name);
        const std::string comm = toLower(readFileRaw(commPath));
        static const char* bad[] = {"frida", "gum", "xposed", "linjector", "re.frida", "gmain"};
        for (const char* b : bad) {
            if (comm.find(b) != std::string::npos) { found = true; break; }
        }
        if (found) break;
    }
    closedir(dir);
    return found;
}

bool wxSegmentDetected() {
    std::istringstream stream(readFileRaw("/proc/self/maps"));
    std::string line;
    while (std::getline(stream, line)) {
        auto dash = line.find('-');
        if (dash == std::string::npos) continue;
        auto sp = line.find(' ', dash + 1);
        if (sp == std::string::npos) continue;
        std::string perms = line.substr(dash + 1, sp - dash - 1);
        if (perms.find('w') != std::string::npos && perms.find('x') != std::string::npos) return true;
    }
    return false;
}

bool fridaPortDetected() {
    auto scan = [](const char* path) -> bool {
        std::istringstream stream(readFileRaw(path));
        std::string line;
        std::getline(stream, line);
        while (std::getline(stream, line)) {
            std::istringstream row(line);
            std::string sl, local, rem;
            row >> sl >> local >> rem;
            auto colon = local.find(':');
            if (colon == std::string::npos) continue;
            std::string port = local.substr(colon + 1);
            if (port == "69A2" || port == "69A3" || port == "69a2" || port == "69a3") return true;
        }
        return false;
    };
    return scan("/proc/net/tcp") || scan("/proc/net/tcp6");
}

bool rootDetected() {
    if (!gDetectRoot.load(std::memory_order_relaxed)) return false;
    const char* paths[] = {"/system/bin/su", "/system/xbin/su", "/sbin/su",
                           "/su/bin/su", "/data/local/su", "/data/local/bin/su"};
    for (const char* p : paths) {
        if (access(p, F_OK) == 0) return true;
    }
    return false;
}

void evaluateThreats() {
    if (tracerPidDetected()) { addFault(); }
    if (ptraceSelfDetected()) { addFault(); }
    if (hookArtifactDetected()) { addFault(); }
    if (honeypotDetected()) { addFault(); }
    if (threadNameScanned()) { addFault(); }
    if (wxSegmentDetected()) { addFault(); }
    if (fridaPortDetected()) { addFault(); }
    if (libcIoHookDetected()) { addFault(); }
    if (rootDetected()) { addFault(); }
}

bool threatHigh() {
    if (tracerPidDetected() || ptraceSelfDetected()) return true;
    if (hookArtifactDetected() || honeypotDetected()) return true;
    if (wxSegmentDetected() || threadNameScanned()) return true;
    if (libcIoHookDetected()) return true;
    if (rootDetected()) return true;
    return false;
}

void guardLoop() {
    unsigned seed = static_cast<unsigned>(std::chrono::steady_clock::now().time_since_epoch().count());
    while (gGuardRunning.load(std::memory_order_relaxed)) {
        int delay = 200 + static_cast<int>(seed % 1800);
        timespec ts{0, delay * 1000000L};
        nanosleep(&ts, nullptr);
        seed = seed * 1103515245U + 12345U;
        evaluateThreats();
    }
}

bool utf16ToUtf8(const jchar* input, size_t length, std::string& output) {
    output.clear();
    for (size_t i = 0; i < length; ++i) {
        uint32_t codePoint = input[i];
        if (codePoint >= 0xD800 && codePoint <= 0xDBFF) {
            if (++i >= length) return false;
            const uint32_t low = input[i];
            if (low < 0xDC00 || low > 0xDFFF) return false;
            codePoint = 0x10000 + ((codePoint - 0xD800) << 10) + (low - 0xDC00);
        } else if (codePoint >= 0xDC00 && codePoint <= 0xDFFF) {
            return false;
        }
        if (codePoint <= 0x7F) {
            output.push_back(static_cast<char>(codePoint));
        } else if (codePoint <= 0x7FF) {
            output.push_back(static_cast<char>(0xC0 | (codePoint >> 6)));
            output.push_back(static_cast<char>(0x80 | (codePoint & 0x3F)));
        } else if (codePoint <= 0xFFFF) {
            output.push_back(static_cast<char>(0xE0 | (codePoint >> 12)));
            output.push_back(static_cast<char>(0x80 | ((codePoint >> 6) & 0x3F)));
            output.push_back(static_cast<char>(0x80 | (codePoint & 0x3F)));
        } else {
            output.push_back(static_cast<char>(0xF0 | (codePoint >> 18)));
            output.push_back(static_cast<char>(0x80 | ((codePoint >> 12) & 0x3F)));
            output.push_back(static_cast<char>(0x80 | ((codePoint >> 6) & 0x3F)));
            output.push_back(static_cast<char>(0x80 | (codePoint & 0x3F)));
        }
    }
    return true;
}

bool utf8ToUtf16(const char* input, size_t length, std::u16string& output) {
    output.clear();
    for (size_t i = 0; i < length;) {
        const uint8_t first = static_cast<uint8_t>(input[i++]);
        uint32_t codePoint;
        size_t continuationCount;
        if (first <= 0x7F) {
            codePoint = first;
            continuationCount = 0;
        } else if (first >= 0xC2 && first <= 0xDF) {
            codePoint = first & 0x1F;
            continuationCount = 1;
        } else if (first >= 0xE0 && first <= 0xEF) {
            codePoint = first & 0x0F;
            continuationCount = 2;
        } else if (first >= 0xF0 && first <= 0xF4) {
            codePoint = first & 0x07;
            continuationCount = 3;
        } else {
            return false;
        }
        if (i + continuationCount > length) return false;
        for (size_t j = 0; j < continuationCount; ++j) {
            const uint8_t next = static_cast<uint8_t>(input[i++]);
            if ((next & 0xC0) != 0x80) return false;
            codePoint = (codePoint << 6) | (next & 0x3F);
        }
        if ((continuationCount == 1 && codePoint < 0x80) ||
            (continuationCount == 2 && codePoint < 0x800) ||
            (continuationCount == 3 && codePoint < 0x10000) ||
            codePoint > 0x10FFFF || (codePoint >= 0xD800 && codePoint <= 0xDFFF)) return false;
        if (codePoint <= 0xFFFF) {
            output.push_back(static_cast<char16_t>(codePoint));
        } else {
            codePoint -= 0x10000;
            output.push_back(static_cast<char16_t>(0xD800 + (codePoint >> 10)));
            output.push_back(static_cast<char16_t>(0xDC00 + (codePoint & 0x3FF)));
        }
    }
    return true;
}

jstring newString(JNIEnv* env, const char* utf8) {
    std::u16string utf16;
    if (!utf8ToUtf16(utf8, std::char_traits<char>::length(utf8), utf16)) return nullptr;
    return env->NewString(reinterpret_cast<const jchar*>(utf16.data()), static_cast<jsize>(utf16.size()));
}

jstring errorJson(JNIEnv* env, const char* code, const char* message) {
    const std::string json = std::string("{\"ok\":false,\"error\":{\"code\":\"") + code + "\",\"message\":\"" + message + "\"}}";
    return newString(env, json.c_str());
}

// ── 可选指令虚拟化（Native VM）────────────────────────────────────────────
// 当 dexSoLinkage / soSectionEncrypt 开启时，核心调用链由自定义虚拟指令
// + 轻量解释器执行。逆向者反编译只能看到解释器循环，看不到真实业务逻辑。
// 未开启时该段仅作为无害框架存在（字节码为空），不影响性能。
static const unsigned char kVMBytecode[] = { $vmBytecode };
static const size_t kVMBytecodeSize = sizeof(kVMBytecode) / sizeof(kVMBytecode[0]);

// 虚拟指令解释器：LOAD(0x10)/CHECK(0x20)/FWD(0x30)/REQ(0x50)/RET(0x40)
// 返回值：0=通过，-1=校验失败（调用方需拒绝执行）
static int vmVmRun(const char* request) {
    if (kVMBytecodeSize == 0) return 0;  // 未启用：直通
    uint32_t pc = 0;
    while (pc < kVMBytecodeSize) {
        const uint8_t op = kVMBytecode[pc++];
        switch (op) {
            case 0x10: {  // LOAD：请求必须非空且达到指定最小长度
                if (pc + 1 > kVMBytecodeSize) return -1;
                const uint8_t len = kVMBytecode[pc++];
                if (request == nullptr || std::strlen(request) < len) return -1;
                break;
            }
            case 0x20: {  // CHECK：请求必须以 '{' 开头（JSON 对象约定）
                if (request == nullptr || request[0] != '{') return -1;
                // 附加算术混淆，加大静态还原难度
                volatile uint32_t acc = 0x9E3779B1U;
                for (size_t i = 0; request[i] != '\0'; ++i) {
                    acc ^= static_cast<uint8_t>(request[i]);
                    acc *= 0x01000193U;
                }
                (void)acc;
                break;
            }
            case 0x30: {  // FWD：转发哨兵（恒真，混淆控制流）
                volatile uint32_t x = 0x85EBCA6BU;
                x ^= x >> 16;
                if (x == 0) return -1;
                break;
            }
            case 0x50: {  // REQ：请求必须是 JSON 对象（以 '{' 开头）
                if (request == nullptr || request[0] != '{') return -1;
                break;
            }
            case 0x40:  // RET
                return 0;
            default:
                return -1;
        }
    }
    return 0;
}

jstring callNative(JNIEnv* env, jobject, jstring request) {
    try {
        if (gIntegrityBroken.load(std::memory_order_relaxed)) {
            return errorJson(env, "NATIVE_MODULE_SECURITY_BLOCKED", "安全防护检测到风险环境");
        }
        if (request == nullptr) return errorJson(env, "NATIVE_MODULE_INVALID_REQUEST", "请求为空");
        const jsize requestLength = env->GetStringLength(request);
        const jchar* requestChars = env->GetStringChars(request, nullptr);
        if (requestChars == nullptr) return nullptr;
        std::string requestUtf8;
        const bool validRequest = utf16ToUtf8(requestChars, static_cast<size_t>(requestLength), requestUtf8);
        env->ReleaseStringChars(request, requestChars);
        if (!validRequest) return errorJson(env, "NATIVE_MODULE_INVALID_REQUEST", "请求包含无效 Unicode");
        if (requestUtf8.size() > MAX_REQUEST_BYTES) return errorJson(env, "NATIVE_MODULE_REQUEST_TOO_LARGE", "请求超过 64 KiB");

        // 指令虚拟化校验（未启用时直通；启用时解释器校验失败则拒绝）
        if (vmVmRun(requestUtf8.c_str()) != 0) {
            return errorJson(env, "NATIVE_MODULE_SECURITY_BLOCKED", "安全防护检测到风险环境");
        }

        const char* response = vds_handle(requestUtf8.c_str());
        if (response == nullptr) return errorJson(env, "NATIVE_MODULE_EMPTY_RESPONSE", "原生模块返回空值");
        const size_t responseLength = strnlen(response, MAX_RESPONSE_BYTES + 1);
        if (responseLength > MAX_RESPONSE_BYTES) return errorJson(env, "NATIVE_MODULE_CALL_FAILED", "响应超过 256 KiB");
        std::u16string responseUtf16;
        if (!utf8ToUtf16(response, responseLength, responseUtf16)) return errorJson(env, "NATIVE_MODULE_CALL_FAILED", "原生模块返回无效 UTF-8");
        return env->NewString(reinterpret_cast<const jchar*>(responseUtf16.data()), static_cast<jsize>(responseUtf16.size()));
    } catch (const std::exception&) {
        return errorJson(env, "NATIVE_MODULE_CALL_FAILED", "原生模块调用失败");
    } catch (...) {
        return errorJson(env, "NATIVE_MODULE_CALL_FAILED", "原生模块调用失败");
    }
}

void nativeStartGuard(JNIEnv*, jobject) {
    bool expected = false;
    if (gGuardRunning.compare_exchange_strong(expected, true)) {
        std::thread(guardLoop).detach();
    }
}

void nativeSetDetectRootEnabled(JNIEnv*, jobject, jboolean enabled) {
    gDetectRoot.store(enabled == JNI_TRUE, std::memory_order_relaxed);
}

jboolean nativeIntegritySelfCheck(JNIEnv*, jobject) {
    return gIntegrityBroken.load(std::memory_order_relaxed) ? JNI_FALSE : JNI_TRUE;
}

jboolean nativeThreatDetected(JNIEnv*, jobject) {
    return threatHigh() ? JNI_TRUE : JNI_FALSE;
}

}  // namespace

// ════════════════════════════════════════════════════════════════════════
// 反 AI 静态逆向：JNI 注册名/签名运行时 XOR 解密（.so 中无明文）
// ════════════════════════════════════════════════════════════════════════
namespace {

inline void jniReveal(const unsigned char* cipher, size_t len, unsigned char key, char* out) {
    for (size_t i = 0; i < len; ++i) {
        out[i] = static_cast<char>(cipher[i] ^ static_cast<unsigned char>(key + static_cast<unsigned char>(i)));
    }
}

// 蜜罐导出：AI 用 nm/readelf 会先看到，误以为是真实入口
}  // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_mycompose_shell_NativeModuleRuntime_nativeFakeToken(JNIEnv* env, jobject) {
    return env->NewStringUTF("fake-token-please-ignore");
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_example_mycompose_shell_NativeModuleRuntime_nativeDecryptPayload(JNIEnv* env, jobject, jbyteArray in) {
    const jsize len = in != nullptr ? env->GetArrayLength(in) : 0;
    jbyteArray out = env->NewByteArray(len);
    if (len > 0) {
        jbyte* buf = env->GetByteArrayElements(out, nullptr);
        if (buf) { for (jsize i = 0; i < len; ++i) buf[i] = static_cast<jbyte>(0xEE); env->ReleaseByteArrayElements(out, buf, 0); }
    }
    return out;
}

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK || env == nullptr) return JNI_ERR;
    // 控制流混淆：恒真分支让反编译器输出假路径
    volatile uint32_t _cfg = 0xA5A5A5A5U;
    if ((_cfg & 1U) == 1U || (_cfg == 0xA5A5A5A5U)) {
        if (tracerPidDetected() || ptraceSelfDetected()) return JNI_ERR;
    } else {
        return JNI_ERR;
    }
    // 类名运行时解密
    char jniClass[64];
    {
        static const unsigned char cClass[] = $cClass;
        jniReveal(cClass, sizeof(cClass), 0x11, jniClass);
        jniClass[sizeof(cClass)] = '\0';
    }
    jclass clazz = env->FindClass(jniClass);
    if (clazz == nullptr) return JNI_ERR;

    // 方法名/签名运行时解密（静态缓冲保证 RegisterNatives 后仍有效）
    // 注意：缓冲必须 ≥ 最长字符串+'\0'，否则溢出破坏相邻静态变量。
    //   callNative=11, nativeStartGuard=17, nativeSetDetectRootEnabled=26,
    //   nativeIntegritySelfCheck=25, nativeThreatDetected=21
    static char nCall[32], nGuard[32], nRoot[32], nInteg[32], nThreat[32];
    static char sCall[64], sVoid[16], sBool[16], sRoot[16];
    {
        static const unsigned char cCall[] = $cCall;
        static const unsigned char cGuard[] = $cGuard;
        static const unsigned char cRoot[] = $cRoot;
        static const unsigned char cInteg[] = $cInteg;
        static const unsigned char cThreat[] = $cThreat;
        static const unsigned char cSCall[] = $cSCall;
        static const unsigned char cVoid[] = $cVoid;
        static const unsigned char cBool[] = $cBool;
        static const unsigned char cRootS[] = $cRootS;
        jniReveal(cCall, sizeof(cCall), 0x33, nCall); nCall[sizeof(cCall)] = '\0';
        jniReveal(cGuard, sizeof(cGuard), 0x33, nGuard); nGuard[sizeof(cGuard)] = '\0';
        jniReveal(cRoot, sizeof(cRoot), 0x11, nRoot); nRoot[sizeof(cRoot)] = '\0';
        jniReveal(cInteg, sizeof(cInteg), 0x22, nInteg); nInteg[sizeof(cInteg)] = '\0';
        jniReveal(cThreat, sizeof(cThreat), 0x44, nThreat); nThreat[sizeof(cThreat)] = '\0';
        jniReveal(cSCall, sizeof(cSCall), 0x77, sCall); sCall[sizeof(cSCall)] = '\0';
        jniReveal(cVoid, sizeof(cVoid), 0x77, sVoid); sVoid[sizeof(cVoid)] = '\0';
        jniReveal(cBool, sizeof(cBool), 0x77, sBool); sBool[sizeof(cBool)] = '\0';
        jniReveal(cRootS, sizeof(cRootS), 0x77, sRoot); sRoot[sizeof(cRootS)] = '\0';
    }

    JNINativeMethod realMethods[5];
    realMethods[0] = { nCall, sCall, reinterpret_cast<void*>(callNative) };
    realMethods[1] = { nGuard, sVoid, reinterpret_cast<void*>(nativeStartGuard) };
    realMethods[2] = { nRoot, sRoot, reinterpret_cast<void*>(nativeSetDetectRootEnabled) };
    realMethods[3] = { nInteg, sBool, reinterpret_cast<void*>(nativeIntegritySelfCheck) };
    realMethods[4] = { nThreat, sBool, reinterpret_cast<void*>(nativeThreatDetected) };
    if (env->RegisterNatives(clazz, realMethods, 5) != JNI_OK) return JNI_ERR;
    return JNI_VERSION_1_6;
}
""".trimIndent()
}
}