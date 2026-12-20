package com.rk.animations

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith

object NavigationAnimationTransitions {
    val enterTransition = fadeIn()
    val exitTransition = fadeOut()
    val popEnterTransition = fadeIn()
    val popExitTransition = fadeOut()
    val contentTransform = fadeIn() togetherWith fadeOut()
}
