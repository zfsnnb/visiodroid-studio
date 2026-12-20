#include <dirent.h>
#include <fcntl.h>
#include <jni.h>
#include <signal.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/wait.h>
#include <termios.h>
#include <unistd.h>

static int fail(JNIEnv *env, const char *message) {
    jclass type = (*env)->FindClass(env, "java/lang/RuntimeException");
    (*env)->ThrowNew(env, type, message);
    return -1;
}

static int spawn(JNIEnv *env, const char *cmd, const char *cwd, char *const argv[], char **envp,
                 int *pid_out, jint rows, jint cols, jint cell_width, jint cell_height) {
    int master = open("/dev/ptmx", O_RDWR | O_CLOEXEC);
    if (master < 0 || grantpt(master) || unlockpt(master)) return fail(env, "Unable to create terminal");
    char slave_name[64];
    if (ptsname_r(master, slave_name, sizeof(slave_name)) != 0) return fail(env, "Unable to resolve terminal");
    struct termios term;
    if (tcgetattr(master, &term) == 0) {
        term.c_iflag |= IUTF8;
        term.c_iflag &= ~(IXON | IXOFF);
        tcsetattr(master, TCSANOW, &term);
    }
    struct winsize size = { (unsigned short)rows, (unsigned short)cols,
                            (unsigned short)(cols * cell_width), (unsigned short)(rows * cell_height) };
    ioctl(master, TIOCSWINSZ, &size);
    pid_t pid = fork();
    if (pid < 0) return fail(env, "Unable to fork terminal process");
    if (pid > 0) { *pid_out = (int)pid; return master; }
    sigset_t signals;
    sigfillset(&signals);
    sigprocmask(SIG_UNBLOCK, &signals, 0);
    close(master);
    setsid();
    int slave = open(slave_name, O_RDWR);
    if (slave < 0) _exit(1);
    dup2(slave, 0); dup2(slave, 1); dup2(slave, 2);
    if (slave > 2) close(slave);
    DIR *fds = opendir("/proc/self/fd");
    if (fds) {
        int dirfd_value = dirfd(fds);
        struct dirent *entry;
        while ((entry = readdir(fds))) {
            int fd = atoi(entry->d_name);
            if (fd > 2 && fd != dirfd_value) close(fd);
        }
        closedir(fds);
    }
    clearenv();
    if (envp) while (*envp) putenv(*envp++);
    chdir(cwd);
    execvp(cmd, argv);
    _exit(127);
}

JNIEXPORT jint JNICALL Java_com_termux_terminal_JNI_createSubprocess(
        JNIEnv *env, jclass clazz, jstring command, jstring cwd, jobjectArray args,
        jobjectArray env_vars, jintArray process_id, jint rows, jint cols, jint cell_width, jint cell_height) {
    (void)clazz;
    // argv[0] 必须是可执行文件自身：Java 侧的 args 只包含「参数」，
    // 不含程序名（TerminalSession 把 mArgs 原样透传给 JNI）。
    // 若这里不补，argv 会整体左移一位，bash 收到的 argv[0] 变成 "-c"，
    // 于是把下一条参数当成脚本路径去打开，最终报
    //   -c: '<bash>' '<script>': No such file or directory  (exit 127)
    const char *cmd_text = (*env)->GetStringUTFChars(env, command, 0);
    jsize arg_count = args ? (*env)->GetArrayLength(env, args) : 0;
    char **argv = calloc((size_t)arg_count + 2, sizeof(char *));
    argv[0] = strdup(cmd_text ? cmd_text : "");
    for (jsize i = 0; i < arg_count; ++i) {
        jstring value = (jstring)(*env)->GetObjectArrayElement(env, args, i);
        const char *text = (*env)->GetStringUTFChars(env, value, 0);
        argv[i + 1] = strdup(text ? text : "");
        (*env)->ReleaseStringUTFChars(env, value, text);
    }
    jsize env_count = env_vars ? (*env)->GetArrayLength(env, env_vars) : 0;
    char **envp = calloc((size_t)env_count + 1, sizeof(char *));
    for (jsize i = 0; i < env_count; ++i) {
        jstring value = (jstring)(*env)->GetObjectArrayElement(env, env_vars, i);
        const char *text = (*env)->GetStringUTFChars(env, value, 0);
        envp[i] = strdup(text ? text : "");
        (*env)->ReleaseStringUTFChars(env, value, text);
    }
    const char *cwd_text = (*env)->GetStringUTFChars(env, cwd, 0);
    int pid = 0;
    int result = spawn(env, cmd_text, cwd_text, argv, envp, &pid, rows, cols, cell_width, cell_height);
    (*env)->ReleaseStringUTFChars(env, command, cmd_text);
    (*env)->ReleaseStringUTFChars(env, cwd, cwd_text);
    for (char **p = argv; p && *p; ++p) free(*p); free(argv);
    for (char **p = envp; p && *p; ++p) free(*p); free(envp);
    if (result < 0) return result;
    jint *out = (*env)->GetPrimitiveArrayCritical(env, process_id, 0);
    if (!out) return fail(env, "Unable to write process id");
    *out = pid;
    (*env)->ReleasePrimitiveArrayCritical(env, process_id, out, 0);
    return result;
}

JNIEXPORT void JNICALL Java_com_termux_terminal_JNI_setPtyWindowSize(JNIEnv *env, jclass clazz, jint fd, jint rows, jint cols, jint cell_width, jint cell_height) {
    (void)env; (void)clazz;
    struct winsize size = { (unsigned short)rows, (unsigned short)cols,
                            (unsigned short)(cols * cell_width), (unsigned short)(rows * cell_height) };
    ioctl(fd, TIOCSWINSZ, &size);
}

JNIEXPORT void JNICALL Java_com_termux_terminal_JNI_setPtyUTF8Mode(JNIEnv *env, jclass clazz, jint fd) {
    (void)env; (void)clazz;
    struct termios term;
    if (tcgetattr(fd, &term) == 0 && !(term.c_iflag & IUTF8)) {
        term.c_iflag |= IUTF8;
        tcsetattr(fd, TCSANOW, &term);
    }
}

JNIEXPORT jint JNICALL Java_com_termux_terminal_JNI_waitFor(JNIEnv *env, jclass clazz, jint pid) {
    (void)env; (void)clazz;
    int status;
    waitpid(pid, &status, 0);
    return WIFEXITED(status) ? WEXITSTATUS(status) : (WIFSIGNALED(status) ? -WTERMSIG(status) : 0);
}

JNIEXPORT void JNICALL Java_com_termux_terminal_JNI_close(JNIEnv *env, jclass clazz, jint fd) {
    (void)env; (void)clazz; close(fd);
}
