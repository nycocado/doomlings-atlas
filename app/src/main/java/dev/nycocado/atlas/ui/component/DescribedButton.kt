package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import dev.nycocado.atlas.ui.theme.CardSmRadius
import dev.nycocado.atlas.ui.theme.FocusRing

// A card or a round button as one button: the focus ring around the control (a card by default), and a description that replaces what is inside.
@Composable
fun Modifier.describedButton(
    description: String,
    interactions: MutableInteractionSource,
    onClickLabel: String? = null,
    ring: FocusRing = FocusRing.around(CardSmRadius),
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier =
    clickable(
        interactions,
        ring,
        enabled = enabled,
        onClickLabel = onClickLabel,
        onClick = onClick,
    ).clearAndSetSemantics {
        contentDescription = description
        role = Role.Button
        if (enabled) onClick(onClickLabel) { onClick().let { true } } else disabled()
    }
