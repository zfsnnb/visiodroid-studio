package com.zfsn.visiodroidstudio

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.rk.icons.Icon as XedResourceIcon
import com.rk.icons.XedIcon
import com.rk.resources.drawables

/** Shared Xed file-tree icon mapping used by creation, configuration and project lists. */
@Composable
internal fun ProjectTypeResourceIcon(
    type: ProjectType,
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val resource = when (type) {
        ProjectType.APK -> drawables.apk_document
        ProjectType.WEB -> drawables.html
        ProjectType.PHP -> drawables.php
        ProjectType.NODEJS -> drawables.javascript
    }
    XedIcon(
        icon = XedResourceIcon.ResourceIcon(resource),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier,
    )
}
