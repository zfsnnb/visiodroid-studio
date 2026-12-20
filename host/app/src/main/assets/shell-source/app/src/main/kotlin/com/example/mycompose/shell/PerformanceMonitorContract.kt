package com.example.mycompose.shell

/** Standalone shell contract: host owns sampling and reuses the floating window APIs. */
object PerformanceMonitorContract {
    const val FPS_CAPSULE = "FPS --"
    const val RESUME_PERMISSION_RECHECK = "ON_RESUME"
    const val WINDOW_API = "FloatingWebWindowManager"
    const val KEEP_ALIVE_API = "OverlayKeepAliveService"
}
