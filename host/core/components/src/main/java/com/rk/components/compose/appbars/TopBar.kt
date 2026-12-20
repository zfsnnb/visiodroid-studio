package com.rk.components.compose.appbars

/*
 * Copyright 2021, Lawnchair.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopBar(
    backArrowVisible: Boolean,
    label: String,
    isExpandedScreen: Boolean,
    modifier: Modifier = Modifier,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    // VDS uses one compact top bar for every settings page. Keeping the same
    // bar for the Xed-derived preference screens prevents LSP/terminal pages
    // from switching to the old large-title layout on phone screens.
    TopAppBar(
        modifier = modifier,
        title = {
            Text(
                text = label,
                style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        actions = actions,
        navigationIcon = {
            if (backArrowVisible) {
                IconButton(
                    onClick = { backDispatcher?.onBackPressed() },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            // The VDS settings host draws one surfaceContainerLowest background
            // behind both status bar and app bar. Keep this bar transparent so
            // Xed-derived LSP pages have the exact same colour at rest and after
            // scrolling instead of acquiring Material's lavender surface tint.
            // Keep the app bar opaque so content never bleeds through while
            // scrolling (especially on the LSP root/detail pages).
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLowest,
            scrolledContainerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLowest,
            titleContentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
        ),
        scrollBehavior = scrollBehavior,
    )
}
