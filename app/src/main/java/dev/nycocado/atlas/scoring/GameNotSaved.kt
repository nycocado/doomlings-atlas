package dev.nycocado.atlas.scoring

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.nycocado.atlas.R
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.sticker

// Tells the player that the game isn't being saved. Only the screen in front does, and it counts as told once the message
// has had its time: one cut short, as by going back, is told by the screen that comes next.
@Composable
internal fun GameNotSaved(viewModel: GameViewModel) {
    val untold by viewModel.saveFailureUntold.collectAsStateWithLifecycle()
    val host = remember { SnackbarHostState() }
    val message = stringResource(R.string.game_not_saved)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (untold) {
        LaunchedEffect(lifecycle, message) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                // The long one: these two sentences take longer to read than the short one's 4 seconds.
                host.showSnackbar(message, duration = SnackbarDuration.Long)
                viewModel.saveFailureTold()
            }
        }
    }
    SnackbarHost(host) { data ->
        val below = remember { Animatable(1f) }
        LaunchedEffect(Unit) { below.animateTo(0f, Motion.spec()) }
        MessageSticker(data.visuals.message, Modifier.graphicsLayer { translationY = below.value * size.height })
    }
}

// A short message over the screen, in the main action's colors so that it stands out from the screen's stickers.
@Composable
internal fun MessageSticker(
    text: String,
    modifier: Modifier = Modifier,
) {
    val theme = AtlasTheme.colors
    Box(modifier.fillMaxWidth().padding(horizontal = Space.s5), Alignment.Center) {
        Row(
            Modifier
                .widthIn(max = MaxWidth.compact)
                .fillMaxWidth()
                .sticker(Radius.md, theme.primary, theme.outline, shadow = Shadow.sticker)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s3),
        ) {
            Image(
                painterResource(R.drawable.ic_info_circle),
                null,
                Modifier.size(Sizes.icon),
                colorFilter = ColorFilter.tint(theme.onPrimary),
            )
            BasicText(text, style = AtlasTypography.labelLg.copy(color = theme.onPrimary))
        }
    }
}

@PreviewLightDark
@Composable
internal fun MessageStickerPreview() =
    AtlasTheme {
        Box(Modifier.background(AtlasTheme.colors.surface).padding(vertical = Space.s4)) {
            MessageSticker(stringResource(R.string.game_not_saved))
        }
    }
