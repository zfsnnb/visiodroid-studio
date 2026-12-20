package com.rk.feature

import android.app.Application

interface Feature {
    val toggle: FeatureToggle? get() = null
    fun init(application: Application)
    fun dispose(application: Application) = Unit
}

data class FeatureToggle(
    val nameRes: Int,
    val key: String,
    val default: Boolean,
    val iconRes: Int,
)

object FeatureRegistry {
    fun isEnabled(key: String): Boolean = key != "debug_mode"
}
