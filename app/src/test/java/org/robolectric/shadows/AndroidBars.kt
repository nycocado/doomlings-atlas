package org.robolectric.shadows

import android.util.TypedValue
import org.robolectric.RuntimeEnvironment

// Robolectric can draw Android's bars into every window's insets, dialogs and sheets included, but keeps the class that
// does it package-private: hence this file's package. Its own three-button bar is always below on a phone-sized window.
enum class NavigationBarSide(
    internal val side: SystemUi.SystemBar.Side,
) {
    Below(SystemUi.SystemBar.Side.BOTTOM),
    Left(SystemUi.SystemBar.Side.LEFT),
    Right(SystemUi.SystemBar.Side.RIGHT),
}

internal fun drawAndroidBars(navigation: NavigationBarSide) =
    SystemUi.systemUiForDefaultDisplay().setBehavior(
        SystemUi.STANDARD_STATUS_BAR,
        object : SystemUi.NavigationBarBehavior {
            override fun calculateSide(displayId: Int) = navigation.side

            override fun calculateSize(displayId: Int) =
                TypedValue
                    .applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP,
                        48f,
                        RuntimeEnvironment.getApplication().resources.displayMetrics,
                    ).toInt()
        },
    )

internal fun removeAndroidBars() =
    SystemUi.systemUiForDefaultDisplay().setBehavior(SystemUi.NO_STATUS_BAR, SystemUi.NO_NAVIGATION_BAR)
