package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import dev.nycocado.atlas.R
import dev.nycocado.atlas.ui.theme.FocusRing

// What holding a control does, beside a tap. label says it to TalkBack, in its menu of actions too: a gesture isn't the only way.
class Hold(
    val label: String?,
    val act: () -> Unit,
) {
    companion object {
        // For one with nothing to show, among others that have: letting go isn't a tap there either.
        val None = Hold(null) {}
    }
}

// Holding a card where a tap already chooses it or adds it.
@Composable
internal fun holdForDetails(act: () -> Unit) = Hold(stringResource(R.string.card_details), act)

// A card or a round button as one button: the focus ring around the control (a card by default), and a description that replaces what is inside.
@Composable
fun Modifier.describedButton(
    // One with a name in another language is an AnnotatedString, said as a text: a contentDescription has no languages.
    description: CharSequence,
    interactions: MutableInteractionSource,
    onClickLabel: String? = null,
    ring: FocusRing = FocusRing.AroundCard,
    enabled: Boolean = true,
    // A key held down does it too, and it vibrates.
    hold: Hold? = null,
    // For one of a few to choose from; null for a button.
    selected: Boolean? = null,
    // null where a tap does nothing, and there is only the hold.
    onClick: (() -> Unit)?,
): Modifier {
    val click = onClick ?: {}
    val clickable =
        if (hold == null) {
            clickable(interactions, ring, enabled = enabled, onClickLabel = onClickLabel, onClick = click)
        } else {
            combinedClickable(
                interactions,
                ring,
                enabled = enabled,
                onClickLabel = onClickLabel,
                onLongClickLabel = hold.label,
                hapticFeedbackEnabled = hold != Hold.None,
                onLongClick = hold.act,
                onClick = click,
            )
        }
    return clickable.clearAndSetSemantics {
        if (description is AnnotatedString) text = description else contentDescription = description.toString()
        role = if (selected == null) Role.Button else Role.RadioButton
        if (selected != null) this.selected = selected
        if (!enabled) {
            disabled()
        } else if (onClick != null) {
            onClick(onClickLabel) { onClick().let { true } }
        }
        val holding = hold?.label
        if (enabled && holding != null) {
            customActions = listOf(CustomAccessibilityAction(holding) { hold.act().let { true } })
        }
    }
}
