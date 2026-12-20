package com.zfsn.visiodroidstudio.utils

import android.util.Log

/**
 * 日志工具类
 */
object Logger {
    
    private const val TAG = "VisioDroidStudio"
    private var isDebugMode = true
    
    /**
     * 设置调试模式
     * @param debug 是否为调试模式
     */
    fun setDebugMode(debug: Boolean) {
        isDebugMode = debug
    }
    
    /**
     * 输出调试日志
     * @param message 日志消息
     */
    fun d(message: String) {
        if (isDebugMode) {
            Log.d(TAG, message)
        }
    }
    
    /**
     * 输出信息日志
     * @param message 日志消息
     */
    fun i(message: String) {
        if (isDebugMode) {
            Log.i(TAG, message)
        }
    }
    
    /**
     * 输出警告日志
     * @param message 日志消息
     */
    fun w(message: String) {
        if (isDebugMode) {
            Log.w(TAG, message)
        }
    }
    
    /**
     * 输出错误日志
     * @param message 日志消息
     * @param throwable 异常对象
     */
    fun e(message: String, throwable: Throwable? = null) {
        if (isDebugMode) {
            if (throwable != null) {
                Log.e(TAG, message, throwable)
            } else {
                Log.e(TAG, message)
            }
        }
    }
    
    /**
     * 输出详细日志
     * @param tag 标签
     * @param message 日志消息
     */
    fun v(tag: String, message: String) {
        if (isDebugMode) {
            Log.v(tag, message)
        }
    }

    /**
     * 将 Throwable 的堆栈轨迹转换为字符串（最多 8 层），方便在 UI 日志中展示。
     */
    fun getStackTraceString(throwable: Throwable): String {
        return buildString {
            append(throwable.javaClass.simpleName)
            if (throwable.message != null) append(": ${throwable.message}")
            throwable.stackTrace.take(8).forEach { append("\n  at $it") }
            var cause = throwable.cause
            while (cause != null) {
                append("\nCaused by: ${cause.javaClass.simpleName}")
                if (cause.message != null) append(": ${cause.message}")
                cause.stackTrace.take(3).forEach { append("\n  at $it") }
                cause = cause.cause
            }
        }
    }
}
