package dev.nycocado.atlas.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween

// docs/design.md's motion: 350ms with FastOutSlowInEasing.
object Motion {
    private const val MILLIS = 350

    fun <T> spec(): FiniteAnimationSpec<T> = tween(MILLIS, easing = FastOutSlowInEasing)
}
