package dev.nycocado.atlas.scoring

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import dev.nycocado.atlas.R
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.MdRadius
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.evenInLargeText
import dev.nycocado.atlas.ui.theme.sticker
import kotlinx.coroutines.delay

// How long the message stays: Material's long snackbar, as these two sentences take more than the short one's 4 seconds.
private const val MESSAGE_MILLIS = 10_000L

// Tells the player that the game isn't being saved. Only the screen in front does, with nothing open over it, and it
// counts as told once the message has had its time or the player closes it: one cut short, as by going back or opening a
// sheet, is told again from the start when it can be seen.
// Handwritten, as Material's snackbar host adds a fade and a scale of its own to whatever it shows.
@Composable
internal fun GameNotSaved(
    viewModel: GameViewModel,
    // Under a sheet or a question.
    covered: Boolean,
    short: Boolean,
    modifier: Modifier = Modifier,
) {
    val untold by viewModel.saveFailureUntold.collectAsStateWithLifecycle()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val showing = untold && !covered && lifecycle == Lifecycle.State.RESUMED
    val accessibility = LocalAccessibilityManager.current
    if (showing) {
        LaunchedEffect(Unit) {
            // Longer for a player who asked Android for more time to read.
            val wanted =
                accessibility?.calculateRecommendedTimeoutMillis(
                    MESSAGE_MILLIS,
                    containsIcons = true,
                    containsText = true,
                )
            delay(wanted ?: MESSAGE_MILLIS)
            viewModel.saveFailureTold()
        }
    }
    // From hidden, so that it rises also on a screen that opens with it.
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = showing
    // Only through the room between the message and what is below it, so that it never passes over the button or the dock.
    val slide = with(LocalDensity.current) { Space.s2.roundToPx() }
    AnimatedVisibility(
        visible,
        // The fade cuts off what is outside the message's bounds, so they take in its shadow, without moving it.
        Modifier.offset(y = Shadow.sticker),
        enter = slideInVertically(Motion.spec()) { slide } + fadeIn(Motion.spec()),
        exit = slideOutVertically(Motion.spec()) { slide } + fadeOut(Motion.spec()),
    ) {
        MessageSticker(
            stringResource(R.string.game_not_saved),
            viewModel::saveFailureTold,
            short,
            modifier.padding(bottom = Shadow.sticker),
        )
    }
}

// A short message over the screen, in the main action's colors so that it stands out from the screen's stickers. A tap
// closes it.
@Composable
internal fun MessageSticker(
    text: String,
    onClose: () -> Unit,
    // In a window that leaves little height, where it covers less of the screen.
    short: Boolean,
    // It fills the width this leaves it: acrossThePage or inItsColumn.
    modifier: Modifier = Modifier,
) {
    val theme = AtlasTheme.colors
    val interactions = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .sticker(Radius.md, theme.primary, theme.outline, shadow = Shadow.sticker)
            .clickable(
                interactions,
                FocusRing.around(MdRadius),
                onClickLabel = stringResource(R.string.close_message),
                onClick = onClose,
            )
<<<<<<< HEAD
            // TalkBack reads it as it comes in.
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 18.dp, vertical = if (short) Space.s2 else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s3),
    ) {
        Image(
            painterResource(R.drawable.ic_info_circle),
            null,
            Modifier.size(Sizes.icon),
            colorFilter = ColorFilter.tint(theme.onPrimary),
        )
        BasicText(text, style = AtlasTypography.labelLg.copy(color = theme.onPrimary).evenInLargeText())
=======
            BasicText(text, style = AtlasTypography.labelLg.copy(color = theme.onPrimary).evenInLargeText())
        }
>>>>>>> origin/fix/closing-screens-finish-their-move
    }
}

// The message in the middle of the page: wider in a short window, to cover less of its height.
internal fun Modifier.acrossThePage(short: Boolean) =
    padding(horizontal = Space.s5).widthIn(max = if (short) MaxWidth.content else MaxWidth.compact)

// The message as wide as the column it is over, with room for its shadow, which its fade would cut off.
internal fun Modifier.inItsColumn() = padding(end = Shadow.sticker)

@PreviewLightDark
@Composable
internal fun MessageStickerPreview() =
    AtlasTheme {
        Box(Modifier.background(AtlasTheme.colors.surface).padding(vertical = Space.s4)) {
            MessageSticker(
                stringResource(R.string.game_not_saved),
                {},
                short = false,
                Modifier.acrossThePage(short = false),
            )
        }
    }
