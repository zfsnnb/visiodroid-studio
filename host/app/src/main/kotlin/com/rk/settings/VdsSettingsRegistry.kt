package com.rk.settings

import com.rk.extension.api.DynamicRoute

data class SettingsCategory(val labelRes: Int, val descriptionRes: Int, val iconRes: Int, val route: String)

object SettingsRegistry {
    private val categories = mutableListOf<SettingsCategory>()
    private val routes = mutableListOf<DynamicRoute>()
    fun registerCategory(category: SettingsCategory) { categories += category }
    fun unregisterCategory(category: SettingsCategory) { categories -= category }
    fun registerRoute(route: DynamicRoute) { routes += route }
    fun unregisterRoute(route: DynamicRoute) { routes -= route }
}
