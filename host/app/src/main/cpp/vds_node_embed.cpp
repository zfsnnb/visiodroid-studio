#include <jni.h>

#include <dlfcn.h>
#include <cerrno>
#include <cstdlib>
#include <cstring>
#include <fcntl.h>
#include <string>
#include <sys/ioctl.h>
#include <termios.h>
#include <thread>
#include <unistd.h>
#include <vector>

namespace {

using NodeStart = int (*)(int, char**);

std::string g_last_error;
int g_terminal_master = -1;

bool writeAll(int fd, const char* data, size_t size) {
    while (size > 0) {
        const ssize_t written = write(fd, data, size);
        if (written < 0) {
            if (errno == EINTR) continue;
            return false;
        }
        data += written;
        size -= static_cast<size_t>(written);
    }
    return true;
}

class StreamRedirect {
public:
    explicit StreamRedirect(int terminalSlave) {
        stdinBackup = dup(STDIN_FILENO);
        stdoutBackup = dup(STDOUT_FILENO);
        stderrBackup = dup(STDERR_FILENO);
        if (stdinBackup < 0 || stdoutBackup < 0 || stderrBackup < 0 ||
            dup2(terminalSlave, STDIN_FILENO) < 0 || dup2(terminalSlave, STDOUT_FILENO) < 0 ||
            dup2(terminalSlave, STDERR_FILENO) < 0) {
            g_last_error = std::string("dup2 standard streams failed: ") + std::strerror(errno);
            restore();
            valid = false;
        }
    }

    ~StreamRedirect() { restore(); }
    bool isValid() const { return valid; }

private:
    int stdinBackup = -1;
    int stdoutBackup = -1;
    int stderrBackup = -1;
    bool valid = true;

    void restore() {
        if (stdinBackup >= 0) { dup2(stdinBackup, STDIN_FILENO); close(stdinBackup); stdinBackup = -1; }
        if (stdoutBackup >= 0) { dup2(stdoutBackup, STDOUT_FILENO); close(stdoutBackup); stdoutBackup = -1; }
        if (stderrBackup >= 0) { dup2(stderrBackup, STDERR_FILENO); close(stderrBackup); stderrBackup = -1; }
    }
};

bool openTerminal(int* master, int* slave) {
    *master = posix_openpt(O_RDWR | O_NOCTTY);
    if (*master < 0 || grantpt(*master) != 0 || unlockpt(*master) != 0) return false;
    const char* slaveName = ptsname(*master);
    if (slaveName == nullptr) return false;
    *slave = open(slaveName, O_RDWR | O_NOCTTY);
    return *slave >= 0;
}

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
Java_com_zfsn_visiodroidstudio_ui_editor_node_EmbeddedNodeRuntime_startNode(
        JNIEnv* env,
        jobject,
        jstring libnodePath,
        jstring entryPath,
        jstring workDir,
        jstring port,
        jstring host,
        jstring nodeEnv,
        jint stdoutFd,
        jint stderrFd) {
    g_last_error.clear();
    const std::string libnode = jstringToString(env, libnodePath);
    void* handle = dlopen(libnode.c_str(), RTLD_NOW | RTLD_GLOBAL);
    if (handle == nullptr) {
        const char* firstError = dlerror();
        handle = dlopen("libnode.so", RTLD_NOW | RTLD_GLOBAL);
        if (handle == nullptr) {
            const char* secondError = dlerror();
            g_last_error = std::string("dlopen(") + libnode + ") failed: " + (firstError ? firstError : "unknown") +
                "; dlopen(libnode.so) failed: " + (secondError ? secondError : "unknown");
            return -2;
        }
    }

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
    const std::string envValue = jstringToString(env, nodeEnv);

    setenv("PORT", portValue.c_str(), 1);
    setenv("HOST", hostValue.c_str(), 1);
    setenv("NODE_ENV", envValue.empty() ? "development" : envValue.c_str(), 1);
    setenv("HOME", cwd.c_str(), 1);
    if (!cwd.empty()) chdir(cwd.c_str());

    int terminalSlave = -1;
    if (!openTerminal(&g_terminal_master, &terminalSlave)) {
        g_last_error = std::string("open PTY failed: ") + std::strerror(errno);
        return -4;
    }
    std::thread terminalOutput([stdoutFd]() {
        char buffer[8192];
        while (g_terminal_master >= 0) {
            const ssize_t count = read(g_terminal_master, buffer, sizeof(buffer));
            if (count > 0) writeAll(stdoutFd, buffer, static_cast<size_t>(count));
            else if (count < 0 && errno == EINTR) continue;
            else break;
        }
        close(stdoutFd);
    });

    StreamRedirect redirect(terminalSlave);
    close(terminalSlave);
    if (!redirect.isValid()) {
        close(g_terminal_master);
        g_terminal_master = -1;
        terminalOutput.join();
        return -5;
    }

    std::vector<std::string> args = {"node", entry, cwd, portValue, hostValue, envValue.empty() ? "development" : envValue};
    std::vector<char*> argv;
    argv.reserve(args.size() + 1);
    for (auto& arg : args) argv.push_back(const_cast<char*>(arg.c_str()));
    argv.push_back(nullptr);

    const int result = start(static_cast<int>(args.size()), argv.data());
    close(g_terminal_master);
    g_terminal_master = -1;
    terminalOutput.join();
    close(stderrFd);
    return result;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_zfsn_visiodroidstudio_ui_editor_node_EmbeddedNodeRuntime_lastNativeError(JNIEnv* env, jobject) {
    return env->NewStringUTF(g_last_error.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_zfsn_visiodroidstudio_ui_editor_node_EmbeddedNodeRuntime_loadNativeDependency(
        JNIEnv* env,
        jobject,
        jstring dependencyPath) {
    const std::string path = jstringToString(env, dependencyPath);
    void* handle = dlopen(path.c_str(), RTLD_NOW | RTLD_GLOBAL);
    if (handle != nullptr) return env->NewStringUTF("");
    const char* error = dlerror();
    return env->NewStringUTF(error ? error : "unknown");
}
