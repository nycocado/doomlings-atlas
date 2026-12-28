package org.robolectric.shadows

import android.util.TypedValue
import dev.nycocado.atlas.NavigationBarSide
import org.robolectric.RuntimeEnvironment

// Robolectric can draw Android's bars into the windows' insets, but keeps the class that does it package-private: hence
// this file's package. Its own three-button bar is always below on a phone-sized window.
internal fun drawAndroidBars(navigation: NavigationBarSide) =
    SystemUi.systemUiForDefaultDisplay().setBehavior(
        SystemUi.STANDARD_STATUS_BAR,
        object : SystemUi.NavigationBarBehavior {
            override fun calculateSide(displayId: Int) =
                when (navigation) {
                    NavigationBarSide.Below, NavigationBarSide.Gestures -> SystemUi.SystemBar.Side.BOTTOM
                    NavigationBarSide.Left -> SystemUi.SystemBar.Side.LEFT
                    NavigationBarSide.Right -> SystemUi.SystemBar.Side.RIGHT
                }

            override fun calculateSize(displayId: Int) =
                TypedValue
                    .applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP,
                        navigation.thickness,
                        RuntimeEnvironment.getApplication().resources.displayMetrics,
                    ).toInt()
        },
    )

internal fun removeAndroidBars() =
    SystemUi.systemUiForDefaultDisplay().setBehavior(SystemUi.NO_STATUS_BAR, SystemUi.NO_NAVIGATION_BAR)
