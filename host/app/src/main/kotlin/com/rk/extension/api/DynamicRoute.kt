package com.rk.extension.api

import androidx.compose.runtime.Composable
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController

data class DynamicRoute(
    val route: String,
    val content: @Composable (NavController, NavBackStackEntry) -> Unit,
)
