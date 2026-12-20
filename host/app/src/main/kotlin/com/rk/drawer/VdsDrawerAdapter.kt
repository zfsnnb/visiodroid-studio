package com.rk.drawer

import com.rk.icons.Icon

enum class AddProjectCategory { STORAGE, CREATE, OTHER }

data class AddProjectOption(
    val icon: Icon,
    val title: String,
    val description: String,
    val category: AddProjectCategory = AddProjectCategory.OTHER,
    val onClick: (() -> Unit) -> Unit,
)

object AddProjectRegistry {
    private val options = mutableListOf<AddProjectOption>()
    fun register(option: AddProjectOption) { options += option }
    fun unregister(option: AddProjectOption) { options -= option }
}
