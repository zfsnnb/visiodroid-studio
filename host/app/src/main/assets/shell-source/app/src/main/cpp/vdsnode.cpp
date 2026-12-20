#include <jni.h>

#include <dlfcn.h>
#include <cerrno>
#include <cstdlib>
#include <cstring>
#include <unistd.h>
#include <string>
#include <vector>

namespace {

using NodeStart = int (*)(int, char**);

std::string g_last_error;

class StreamRedirect {
public:
    StreamRedirect(int stdoutFd, int stderrFd) : ownedStdout(stdoutFd), ownedStderr(stderrFd) {
        stdoutBackup = dup(STDOUT_FILENO);
        stderrBackup = dup(STDERR_FILENO);
        if (stdoutBackup < 0 || stderrBackup < 0 || dup2(stdoutFd, STDOUT_FILENO) < 0 || dup2(stderrFd, STDERR_FILENO) < 0) {
            g_last_error = std::string("dup2 standard streams failed: ") + std::strerror(errno);
            restore();
            valid = false;
        }
    }
    ~StreamRedirect() { restore(); }
    bool isValid() const { return valid; }
private:
    int stdoutBackup = -1;
    int stderrBackup = -1;
    int ownedStdout = -1;
    int ownedStderr = -1;
    bool valid = true;
    void restore() {
        if (stdoutBackup >= 0) { dup2(stdoutBackup, STDOUT_FILENO); close(stdoutBackup); stdoutBackup = -1; }
        if (stderrBackup >= 0) { dup2(stderrBackup, STDERR_FILENO); close(stderrBackup); stderrBackup = -1; }
        if (ownedStdout >= 0) { close(ownedStdout); ownedStdout = -1; }
        if (ownedStderr >= 0) { close(ownedStderr); ownedStderr = -1; }
    }
};

std::string jstringToString(JNIEnv* env, jstring value) {
    if (value == nullptr) return std::string();
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return std::string();
    std::string out(chars);
    env->ReleaseStringUTFChars(value, chars);
    return out;
}

}  // namespace

extern "C" JNIEXPORT jint JNICALL
Java_com_example_mycompose_shell_EmbeddedNodeRuntime_startNode(
        JNIEnv* env,
        jobject,
        jstring libnodePath,
        jstring entryPath,
        jstring workDir,
        jstring port,
        jstring host,
        jint stdoutFd,
        jint stderrFd) {
    g_last_error.clear();
    const std::string libnode = jstringToString(env, libnodePath);
    void* handle = dlopen(libnode.empty() ? "libnode.so" : libnode.c_str(), RTLD_NOW | RTLD_GLOBAL);
    if (handle == nullptr) {
        const char* firstError = dlerror();
        const std::string firstErrorText = firstError ? firstError : "unknown";
        handle = dlopen("libnode.so", RTLD_NOW | RTLD_GLOBAL);
        if (handle == nullptr) {
            const char* secondError = dlerror();
            g_last_error = std::string("dlopen(") + (libnode.empty() ? "libnode.so" : libnode) + ") failed: " + firstErrorText +
                "; dlopen(libnode.so) failed: " + (secondError ? secondError : "unknown");
            return -2;
        }
    }

    dlerror();
    auto start = reinterpret_cast<NodeStart>(dlsym(handle, "_ZN4node5StartEiPPc"));
    if (start == nullptr) {
        const char* symbolError = dlerror();
        g_last_error = std::string("dlsym(node::Start) failed: ") + (symbolError ? symbolError : "unknown");
        return -3;
    }

    const std::string entry = jstringToString(env, entryPath);
    const std::string cwd = jstringToString(env, workDir);
    const std::string portValue = jstringToString(env, port);
    const std::string hostValue = jstringToString(env, host);

    setenv("PORT", portValue.c_str(), 1);
    setenv("HOST", hostValue.c_str(), 1);
    setenv("NODE_ENV", "production", 1);
    setenv("HOME", cwd.c_str(), 1);
    if (!cwd.empty()) chdir(cwd.c_str());

    StreamRedirect redirect(stdoutFd, stderrFd);
    if (!redirect.isValid()) return -4;

    std::vector<std::string> args = {"node", entry};
    std::vector<char*> argv;
    argv.reserve(args.size() + 1);
    for (auto& arg : args) argv.push_back(const_cast<char*>(arg.c_str()));
    argv.push_back(nullptr);

    return start(static_cast<int>(args.size()), argv.data());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_mycompose_shell_EmbeddedNodeRuntime_lastNativeError(JNIEnv* env, jobject) {
    return env->NewStringUTF(g_last_error.c_str());
}
