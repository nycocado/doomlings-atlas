package dev.nycocado.atlas.update

import android.content.Context
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.R
import dev.nycocado.atlas.ui.component.describedButton
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.sticker
import kotlinx.coroutines.delay
import java.text.NumberFormat
import android.icu.text.NumberFormat as IcuNumberFormat

// From the border to the button that hides the sticker.
private val DismissEnd = 2.dp

// Enough for TalkBack to take the text, after what it was already saying.
private const val SAYING_MILLIS = 5_000L

// How far the error goes up into the row of the title, whose 48dp leave room under the text.
private val ErrorRise = 6.dp

// Above a title that shares its row with nothing.
private val LoneTitleTop = 6.dp

// The compendium's banner can be hidden; About's stays while the update is there.
@Composable
fun UpdateSticker(
    update: AppUpdate,
    state: UpdateState,
    onInstall: () -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
) {
    val theme = AtlasTheme.colors
    Box(modifier.fillMaxWidth().sticker(Radius.md, theme.surfaceSticker, theme.outline, shadow = Shadow.sticker)) {
        Column(
            Modifier.padding(
                start = Space.s4,
                end = Space.s4,
                top = Space.s1,
                bottom = Space.s3 + Shadow.sticker,
            ),
        ) {
            Heading(update, state, dismissible = onDismiss != null)
            InstallButton(update, state, onInstall)
        }
        if (onDismiss != null) {
            DismissButton(onDismiss, Modifier.align(Alignment.TopEnd).padding(top = Space.s1, end = DismissEnd))
        }
    }
}

// The title and the link in one row where both fit, the link below the title where they don't, and the error under them. A
// FlowRow doesn't say which of the two it did, and the room above the title and above the error depends on it.
@Composable
private fun Heading(
    update: AppUpdate,
    state: UpdateState,
    dismissible: Boolean,
) {
    val theme = AtlasTheme.colors
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val error = errorText(state)
    Layout(
        {
            BasicText(
                stringResource(R.string.update_available, update.version),
                style = AtlasTypography.titleMd.copy(color = theme.onSurface),
            )
            BasicText(
                stringResource(R.string.release_notes),
                Modifier
                    .clickable { uriHandler.openReleasePage(context, update.releaseUrl) }
                    .heightIn(min = Sizes.touchTarget)
                    .wrapContentHeight(),
                style =
                    AtlasTypography.bodyMd.copy(
                        color = theme.onSurfaceVariant,
                        textDecoration = TextDecoration.Underline,
                    ),
            )
            if (error != null) {
                BasicText(
                    error,
                    Modifier.padding(bottom = Space.s2),
                    style = AtlasTypography.bodySm.copy(color = theme.error),
                )
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val dismissRoom = if (dismissible) DismissEnd + Sizes.touchTarget + DismissEnd - Space.s4 else 0.dp
        val beside = loose.copy(maxWidth = (constraints.maxWidth - dismissRoom.roundToPx()).coerceAtLeast(0))
        val title = measurables[0].measure(beside)
        val link = measurables[1].measure(beside)
        val message = measurables.getOrNull(2)?.measure(loose)
        val oneRow = title.width + Space.s3.roundToPx() + link.width <= beside.maxWidth
        val titleTop = if (oneRow) (link.height - title.height) / 2 else LoneTitleTop.roundToPx()
        val linkTop = if (oneRow) 0 else titleTop + title.height
        val bottom = linkTop + link.height
        val messageTop = if (oneRow) (bottom - ErrorRise.roundToPx()).coerceAtLeast(0) else bottom
        layout(constraints.maxWidth, if (message == null) bottom else messageTop + message.height) {
            title.placeRelative(0, titleTop)
            link.placeRelative(if (oneRow) beside.maxWidth - link.width else 0, linkTop)
            message?.placeRelative(0, messageTop)
        }
    }
}

// Like the one that clears the search: the icon alone.
@Composable
private fun DismissButton(
    onDismiss: () -> Unit,
    modifier: Modifier,
) {
    Box(
        modifier
            .size(Sizes.touchTarget)
            .describedButton(
                stringResource(R.string.update_dismiss),
                remember { MutableInteractionSource() },
                shape = CircleShape,
                onClick = onDismiss,
            ),
        Alignment.Center,
    ) {
        Image(
            painterResource(R.drawable.ic_clear),
            null,
            Modifier.size(20.dp),
            colorFilter = ColorFilter.tint(AtlasTheme.colors.onSurface),
        )
    }
}

// While the update downloads or is checked, the button is the progress bar, of the same size.
@Composable
private fun InstallButton(
    update: AppUpdate,
    state: UpdateState,
    onInstall: () -> Unit,
) {
    val theme = AtlasTheme.colors
    val context = LocalContext.current
    val install =
        update.size?.let { stringResource(R.string.update_install_size, sizeText(context, it)) }
            ?: stringResource(R.string.update_install)
    val progress =
        when (state) {
            UpdateState.Checking -> stringResource(R.string.update_checking)
            is UpdateState.Downloading -> progressText(context, state)
            else -> null
        }
    Box(
        Modifier
            .fillMaxWidth()
            .sticker(
                CircleShape,
                if (progress == null) theme.primary else theme.surfaceSunk,
                theme.outline,
                shadow = if (progress == null) Shadow.sticker else 0.dp,
            )
            // A clickable that isn't enabled would lose the focus of a keyboard as the download starts.
            .semantics { if (progress != null) disabled() }
            .clickable(role = Role.Button) { if (progress == null) onInstall() },
        Alignment.Center,
    ) {
        if (progress == null) {
            ButtonLabel(install, theme.onPrimary)
        } else {
            // Only for its height.
            ButtonLabel(install, Color.Transparent, Modifier.clearAndSetSemantics {})
            ButtonLabel(progress, theme.onSurface)
            // The same text again in the full part's own color, cut at its edge, which can fall inside a letter.
            Box(
                Modifier
                    .matchParentSize()
                    .clip(CircleShape)
                    .fill((state as? UpdateState.Downloading)?.fraction ?: 1f, theme.highlight)
                    .clearAndSetSemantics {},
                Alignment.Center,
            ) { ButtonLabel(progress, theme.onHighlight) }
        }
    }
}

@Composable
private fun ButtonLabel(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) = BasicText(
    text,
    modifier.fillMaxWidth().padding(horizontal = Space.s5, vertical = 14.dp),
    style = AtlasTypography.labelLg.copy(color = color, textAlign = TextAlign.Center),
)

private val UpdateState.Downloading.fraction
    get() = total?.let { (downloaded.toFloat() / it).coerceIn(0f, 1f) } ?: 0f

private fun Modifier.fill(
    fraction: Float,
    color: Color,
) = drawWithContent {
    clipRect(right = size.width * fraction) {
        drawRect(color)
        this@drawWithContent.drawContent()
    }
}

@Composable
private fun errorText(state: UpdateState): String? =
    when (state) {
        UpdateState.Failed -> stringResource(R.string.update_failed)
        UpdateState.Corrupt -> stringResource(R.string.update_corrupt)
        UpdateState.NoRoom -> stringResource(R.string.update_no_room)
        UpdateState.Unsupported -> stringResource(R.string.update_unsupported)
        else -> null
    }

// What TalkBack reads out as it changes, with no step of the progress: those are only in the button. It is on every screen,
// always: TalkBack only hears a change in a node that was there before, and the sticker scrolls away or is hidden.
@Composable
fun UpdateAnnouncement(state: UpdateState) {
    val text =
        when (state) {
            UpdateState.Checking -> {
                stringResource(R.string.update_checking)
            }

            is UpdateState.Downloading -> {
                waitingText(state) ?: stringResource(R.string.update_downloading)
            }

            else -> {
                errorText(state)
            }
        }
    // Said once, then taken away: TalkBack would find it on every screen. What was said is saved, so that a turned phone doesn't
    // say it again.
    var said by rememberSaveable { mutableStateOf<String?>(null) }
    var saying by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(text) {
        if (text != said) {
            said = text
            saying = text
            delay(SAYING_MILLIS)
        }
        saying = null
    }
    // Android leaves a node with no size out of what TalkBack knows.
    Box(
        Modifier.safeDrawingPadding().size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            saying?.let { contentDescription = it }
        },
    )
}

@Composable
private fun waitingText(download: UpdateState.Downloading): String? =
    when (download.waiting) {
        UpdateState.Waiting.Network -> stringResource(R.string.update_waiting)
        UpdateState.Waiting.Retry -> stringResource(R.string.update_retrying)
        null -> null
    }

@Composable
private fun progressText(
    context: Context,
    download: UpdateState.Downloading,
): String {
    val total = download.total
    waitingText(download)?.let { return it }
    return when {
        total == null -> {
            stringResource(R.string.update_downloading)
        }

        else -> {
            val locale = context.resources.configuration.locales[0]
            val megabytes = NumberFormat.getIntegerInstance(locale).format(download.downloaded / 1_000_000.0)
            stringResource(R.string.update_progress, megabytes, sizeText(context, total))
        }
    }
}

// As the language writes it ("47 MB"), its number and unit never on two lines. Not with Android's Formatter, which takes
// the digits from the process's default locale on Android 8.0 and 9 to 13.
private fun sizeText(
    context: Context,
    bytes: Long,
): String {
    val locale = context.resources.configuration.locales[0]
    return MeasureFormat
        .getInstance(locale, MeasureFormat.FormatWidth.SHORT, IcuNumberFormat.getIntegerInstance(locale))
        .format(Measure(bytes / 1_000_000.0, MeasureUnit.MEGABYTE))
        .replace(' ', '\u00A0')
}

internal val SampleUpdate =
    AppUpdate(
        "1.2.0",
        "https://github.com/nycocado/doomlings-atlas/releases/download/v1.2.0/doomlings-atlas-v1.2.0.apk",
        "ab".repeat(32),
        "https://github.com/nycocado/doomlings-atlas/releases/tag/v1.2.0",
        size = 47_213_828,
    )

internal val SampleDownload = UpdateState.Downloading(23_100_000, 47_213_828)

@PreviewLightDark
@Composable
internal fun UpdateStickerPreview() =
    AtlasTheme {
        Column(
            Modifier.background(AtlasTheme.colors.surface).padding(horizontal = Space.s5, vertical = Space.s4),
            verticalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            listOf(
                UpdateState.Idle,
                UpdateState.Checking,
                SampleDownload,
                SampleDownload.copy(waiting = UpdateState.Waiting.Network),
                SampleDownload.copy(waiting = UpdateState.Waiting.Retry),
                UpdateState.Failed,
                UpdateState.Corrupt,
                UpdateState.NoRoom,
                UpdateState.Unsupported,
            ).forEach { UpdateSticker(SampleUpdate, it, {}, onDismiss = {}) }
            UpdateSticker(SampleUpdate, UpdateState.Idle, {})
        }
    }
