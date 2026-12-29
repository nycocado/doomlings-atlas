package dev.nycocado.atlas.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween

// docs/design.md's motion: 350ms with FastOutSlowInEasing.
object Motion {
    internal const val MILLIS = 350

    fun <T> spec(): FiniteAnimationSpec<T> = tween(MILLIS, easing = FastOutSlowInEasing)

    // For what the finger drives, which spec() would leave behind it: it goes as far as the finger does.
    fun <T> underFinger(): FiniteAnimationSpec<T> = tween(MILLIS, easing = LinearEasing)
}
