package dev.nycocado.atlas.ui.component

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Space

// The app's bottom sheet: Material 3's, as tall as its content, in surface with the panel's radius and a short handle.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AtlasSheet(
    onDismiss: () -> Unit,
    // What the handle says it does: it closes the sheet.
    closeLabel: String,
    state: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    content: @Composable ColumnScope.() -> Unit,
) {
    val theme = AtlasTheme.colors
    val indication = LocalIndication.current
    val selection = LocalTextSelectionColors.current
    // AtlasTheme provides no MaterialTheme (ADR 0006), so everything the sheet would take from it is passed here. Its
    // motion has no parameter: only the theme gives it, and the theme brings Material's ripple and selection colors.
    MaterialTheme(motionScheme = SheetMotion) {
        CompositionLocalProvider(LocalIndication provides indication, LocalTextSelectionColors provides selection) {
            ModalBottomSheet(
                onDismissRequest = onDismiss,
                sheetState = state,
                shape = Radius.lg.copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize),
                containerColor = theme.surface,
                contentColor = theme.onSurface,
                scrimColor = theme.inverseSurface.copy(alpha = 0.5f),
                dragHandle = { SheetHandle(closeLabel) },
                content = content,
            )
        }
    }
}

private object SheetMotion : MotionScheme {
    // How the sheet settles when a drag is let go, and how it opens: a spring, as an easing would drop the finger's speed.
    // It counts as settled a pixel away. The default is a hundredth of one, and the sheet would take every tap for 300ms
    // after it is out of sight. The sheet asks for this spec only as a Float, in pixels.
    @Suppress("UNCHECKED_CAST")
    override fun <T> defaultSpatialSpec() =
        spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow, visibilityThreshold = 1f as T)

    override fun <T> fastSpatialSpec() = Motion.spec<T>()

    override fun <T> slowSpatialSpec() = Motion.spec<T>()

    override fun <T> defaultEffectsSpec() = Motion.spec<T>()

    override fun <T> fastEffectsSpec() = Motion.spec<T>()

    override fun <T> slowEffectsSpec() = Motion.spec<T>()
}

@Composable
fun SheetHandle(closeLabel: String) {
    // The sheet makes its handle slot a clickable that dismisses, and takes its label from what the slot holds.
    Box(
        Modifier.fillMaxWidth().padding(vertical = Space.s3).semantics { contentDescription = closeLabel },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(width = 36.dp, height = 4.dp).background(AtlasTheme.colors.outline, CircleShape))
    }
}
