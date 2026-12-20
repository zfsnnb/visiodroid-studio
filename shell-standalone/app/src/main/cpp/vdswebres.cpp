#include <jni.h>

// 模板占位实现：未启用 DEX/SO 资源保护时使用。
// 生成的保护工程会由 ShellSourceProjectGenerator 用真实实现覆盖本文件。
// 注意：这里的 JNI 方法与 NativeWebResources.kt 的 external 声明必须一一对应，
// 否则会出现 UnsatisfiedLinkError（例如缺少 enabled()）。

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_example_mycompose_shell_NativeWebResources_decrypt(JNIEnv*, jobject, jstring) {
    return nullptr;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_mycompose_shell_NativeWebResources_entries(JNIEnv* env, jobject) {
    return env->NewStringUTF("[]");
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_mycompose_shell_NativeWebResources_enabled(JNIEnv*, jobject) {
    return JNI_FALSE;
}
