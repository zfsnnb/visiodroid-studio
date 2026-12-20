package com.zfsn.visiodroidstudio.ui.motion

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween

object VdsMotion {
    val fadeEnter: EnterTransition = fadeIn(
        animationSpec = tween(
            durationMillis = 260,
            delayMillis = 45,
            easing = LinearOutSlowInEasing
        )
    ) + scaleIn(
        initialScale = 0.985f,
        animationSpec = tween(
            durationMillis = 260,
            easing = FastOutSlowInEasing
        )
    )

    val fadeExit: ExitTransition = fadeOut(
        animationSpec = tween(
            durationMillis = 110,
            easing = FastOutLinearInEasing
        )
    ) + scaleOut(
        targetScale = 0.995f,
        animationSpec = tween(
            durationMillis = 110,
            easing = FastOutLinearInEasing
        )
    )

    val fadeContent: ContentTransform = fadeEnter togetherWith fadeExit

    fun settingsRouteContent(forward: Boolean): ContentTransform {
        val direction = if (forward) 1 else -1
        val enter = fadeIn(
            animationSpec = tween(220, delayMillis = 40, easing = LinearOutSlowInEasing)
        ) + slideInHorizontally(
            initialOffsetX = { fullWidth -> fullWidth / 10 * direction },
            animationSpec = tween(260, easing = FastOutSlowInEasing)
        ) + scaleIn(
            initialScale = 0.992f,
            animationSpec = tween(260, easing = FastOutSlowInEasing)
        )
        val exit = fadeOut(
            animationSpec = tween(140, easing = FastOutLinearInEasing)
        ) + slideOutHorizontally(
            targetOffsetX = { fullWidth -> -fullWidth / 16 * direction },
            animationSpec = tween(140, easing = FastOutLinearInEasing)
        )
        return enter togetherWith exit
    }

    fun editorContent(enteringEditor: Boolean): ContentTransform {
        val enterEditor = fadeIn(
            animationSpec = tween(190, delayMillis = 25, easing = LinearOutSlowInEasing)
        ) + scaleIn(
            initialScale = 0.992f,
            animationSpec = tween(190, easing = FastOutSlowInEasing)
        )
        val fadeEnter = fadeIn(
            animationSpec = tween(190, delayMillis = 25, easing = LinearOutSlowInEasing)
        )
        val fadeExit = fadeOut(
            animationSpec = tween(120, easing = FastOutLinearInEasing)
        )
        val exitEditor = fadeExit + scaleOut(
            targetScale = 0.998f,
            animationSpec = tween(120, easing = FastOutLinearInEasing)
        )
        return if (enteringEditor) enterEditor togetherWith fadeExit else fadeEnter togetherWith exitEditor
    }
}
