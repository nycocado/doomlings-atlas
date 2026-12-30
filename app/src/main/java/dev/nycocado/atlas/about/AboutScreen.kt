package dev.nycocado.atlas.about

import android.view.accessibility.AccessibilityManager
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.core.content.getSystemService
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nycocado.atlas.R
import dev.nycocado.atlas.ui.component.ScreenFrame
import dev.nycocado.atlas.ui.component.UnofficialSticker
import dev.nycocado.atlas.ui.component.atTop
import dev.nycocado.atlas.ui.component.rememberHeaderCollapse
import dev.nycocado.atlas.ui.component.rememberListPlace
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.CardLgRadius
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.Stroke
import dev.nycocado.atlas.ui.theme.sticker
import dev.nycocado.atlas.update.AppUpdate
import dev.nycocado.atlas.update.SampleUpdate
import dev.nycocado.atlas.update.UpdateState
import dev.nycocado.atlas.update.UpdateSticker
import kotlinx.coroutines.launch

@Composable
fun AboutScreen(
    update: AppUpdate?,
    updateState: UpdateState,
    onInstallUpdate: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val licenses by hiltViewModel<AboutViewModel>().licenses.collectAsStateWithLifecycle()
    val version =
        context.packageManager
            .getPackageInfo(context.packageName, 0)
            .versionName
            .orEmpty()
    AboutContent(version, licenses, onBack, update, updateState, onInstallUpdate)
}

@Composable
fun AboutContent(
    version: String,
    licenses: Licenses?,
    onBack: () -> Unit,
    update: AppUpdate? = null,
    updateState: UpdateState = UpdateState.Idle,
    onInstallUpdate: () -> Unit = {},
    // Down at the licenses, under the closed header.
    scrolledAtStart: Boolean = false,
    openAtStart: String? = null,
) {
    val theme = AtlasTheme.colors
    var open by rememberSaveable { mutableStateOf(openAtStart) }
    val place = rememberListPlace(if (scrolledAtStart) 1 else 0)
    val list = place.list
    val collapse = rememberHeaderCollapse(list, loaded = licenses != null, if (scrolledAtStart) 1f else 0f)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val inputMode = LocalInputModeManager.current
    var closedFromText by remember { mutableStateOf<String?>(null) }
    val closedRow = remember { FocusRequester() }
    val items = remember(licenses, open) { licenses?.items(open).orEmpty() }
    // The list comes back to a place down the licenses. Without them it would be measured short and lose it.
    val restoredPlace = remember(list) { !list.atTop }
    ScreenFrame(stringResource(R.string.about), collapse, onBack = onBack) {
        if (licenses == null && restoredPlace) return@ScreenFrame
        val covered = with(LocalDensity.current) { below.roundToPx() }
        val toggle = { id: String, fromText: Boolean ->
            val wasAtTop = list.atTop
            val opened = open
            open = if (opened == id) null else id
            if (fromText) closedFromText = id
            licenses?.let { list.keepRowInPlace(id, before = items, after = it.items(open)) }
            scope.launch {
                // The list is measured with its new items by the end of the frame.
                withFrameNanos {}
                // Too little was left above the row to fill the room the closed header gave. It opens unless that would push
                // the row out below.
                if (!wasAtTop && list.atTop && list.showsAbove(id, collapse.given + covered)) collapse.expand()
                // The text TalkBack was on is gone, and it would go on from the top of the screen: it goes where the focus does,
                // which no button takes in touch mode.
                if (fromText && context.getSystemService<AccessibilityManager>()?.isTouchExplorationEnabled == true) {
                    inputMode.requestInputMode(InputMode.Keyboard)
                    closedRow.requestFocus()
                }
            }
        }
        LazyColumn(
            with(place) { Modifier.fillMaxSize().keepsPlace(collapse::closesAgain) },
            list,
            contentPadding = PaddingValues(bottom = Space.s6 + below),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(
                    Modifier.widthIn(max = MaxWidth.content).padding(horizontal = Space.s5, vertical = Space.s6),
                    verticalArrangement = Arrangement.spacedBy(Space.s3),
                ) {
                    UnofficialSticker()
                    BasicText(
                        stringResource(R.string.version, version),
                        Modifier.padding(top = Space.s2),
                        style = AtlasTypography.bodySm.copy(color = theme.onSurfaceVariant),
                    )
                    if (update != null) {
                        UpdateSticker(update, updateState, onInstallUpdate)
                    }
                }
            }
            items(items, key = { it.key }, contentType = { it::class }) { item ->
                val width =
                    Modifier
                        .animateItem(Motion.spec(), Motion.spec(), Motion.spec())
                        .widthIn(max = MaxWidth.content)
                        .fillMaxWidth()
                when (item) {
                    is AboutItem.Title -> {
                        SectionTitle(item.title, width)
                    }

                    is AboutItem.Row -> {
                        val id = item.entry.id
                        val row = if (id == closedFromText) width.focusRequester(closedRow) else width
                        LicenseRow(item, { toggle(id, false) }, row)
                    }

                    is AboutItem.Paragraph -> {
                        LicenseParagraph(item, { toggle(item.id, true) }, width)
                    }
                }
            }
        }
    }
}

// The licenses as the list shows them. Each paragraph of the open one is an item of its own, so the list's place in a
// long text survives its lines wrapping anew, and TalkBack reads it by paragraph.
private sealed interface AboutItem {
    val key: String

    data class Title(
        @StringRes val title: Int,
    ) : AboutItem {
        override val key get() = "title $title"
    }

    data class Row(
        val entry: LicenseEntry,
        val expanded: Boolean,
    ) : AboutItem {
        override val key get() = entry.id
    }

    data class Paragraph(
        val id: String,
        val index: Int,
        val text: String,
        val last: Boolean,
    ) : AboutItem {
        override val key get() = "$id $index"
    }
}

private fun Licenses.items(open: String?): List<AboutItem> =
    listOf(
        R.string.licenses_app to listOf(app),
        R.string.licenses_fonts to fonts,
        R.string.licenses_libraries to libraries,
    ).flatMap { (title, entries) ->
        listOf(AboutItem.Title(title)) +
            entries.flatMap { entry ->
                val paragraphs = if (entry.id == open) entry.paragraphs else emptyList()
                listOf(AboutItem.Row(entry, expanded = paragraphs.isNotEmpty())) +
                    paragraphs.mapIndexed { index, text ->
                        AboutItem.Paragraph(entry.id, index, text, last = index == paragraphs.lastIndex)
                    }
            }
    }

// The list holds its place by its first visible item, which goes away with the text it belongs to: when that would move
// the tapped row, or when the row is above the screen, the place is held by the row instead.
private fun LazyListState.keepRowInPlace(
    id: String,
    before: List<AboutItem>,
    after: List<AboutItem>,
) {
    val row = layoutInfo.visibleItemsInfo.find { it.key == id }
    val closesAbove = before.indexOfFirst { it is AboutItem.Paragraph } in 0..before.indexOfFirst { it.key == id }
    if (row != null && row.offset >= 0 && !closesAbove) return
    // After what is above the licenses.
    requestScrollToItem(1 + after.indexOfFirst { it.key == id }, -(row?.offset ?: 0).coerceAtLeast(0))
}

// Whether the whole row would still show with that much less room at the bottom.
private fun LazyListState.showsAbove(
    id: String,
    lost: Int,
): Boolean {
    val row = layoutInfo.visibleItemsInfo.find { it.key == id } ?: return false
    return row.offset + row.size <= layoutInfo.viewportEndOffset - lost
}

@Composable
private fun SectionTitle(
    @StringRes title: Int,
    modifier: Modifier = Modifier,
) = BasicText(
    stringResource(title).uppercase(),
    modifier
        .padding(start = Space.s5, end = Space.s5, top = Space.s4, bottom = Space.s2)
        .semantics { heading() },
    style = AtlasTypography.labelSm.copy(color = AtlasTheme.colors.onSurfaceVariant),
)

@Composable
private fun LicenseRow(
    item: AboutItem.Row,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = AtlasTheme.colors
    val (entry, expanded) = item
    val state = stringResource(if (expanded) R.string.state_expanded else R.string.state_collapsed)
    val button =
        if (entry.text == null) {
            Modifier
        } else {
            Modifier
                .clickable(
                    null,
                    FocusRing.inside(CardLgRadius, Stroke.sticker),
                    onClickLabel = stringResource(if (expanded) R.string.hide_license else R.string.show_license),
                    role = Role.Button,
                    onClick = onClick,
                ).semantics { stateDescription = state }
        }
    StickerSlice(top = true, bottom = !expanded, modifier) {
        Row(
            button
                .fillMaxWidth()
                .heightIn(min = Sizes.touchTarget)
                .padding(horizontal = Space.s4, vertical = Space.s3),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s3),
        ) {
            BasicText(
                entry.name,
                Modifier.weight(1f),
                style = AtlasTypography.labelLg.copy(color = theme.onSurface),
            )
            BasicText(entry.license, style = AtlasTypography.bodySm.copy(color = theme.onSurfaceVariant))
        }
    }
}

@Composable
private fun LicenseParagraph(
    item: AboutItem.Paragraph,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tapped by rememberUpdatedState(onTap)
    val style = AtlasTypography.bodySm.copy(color = AtlasTheme.colors.onSurfaceVariant)
    val blankLine = with(LocalDensity.current) { style.lineHeight.toDp() }
    StickerSlice(top = false, bottom = item.last, modifier) {
        BasicText(
            item.text,
            // A tap closes the license without the way back up to its row. Not clickable, which would make each paragraph one
            // more button for TalkBack and the keyboard. A finger that rests on the text isn't a tap.
            Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = {}) { tapped() } }.fillMaxWidth().padding(
                start = Space.s4,
                end = Space.s4,
                bottom = if (item.last) Space.s3 else blankLine,
            ),
            style = style,
        )
    }
}

// A license's sticker, or its part behind one item of the list: a side that isn't an end of it is cut flat, for the next
// item to go on from.
@Composable
private fun StickerSlice(
    top: Boolean,
    bottom: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val theme = AtlasTheme.colors
    Box(
        modifier
            .padding(horizontal = Space.s5)
            .padding(top = if (top) StickerGap else 0.dp, bottom = if (bottom) StickerGap else 0.dp),
    ) {
        Spacer(
            Modifier
                .matchParentSize()
                .drawWithContent {
                    // The outline's outer edge runs a little past the sides.
                    val past = Stroke.sticker.toPx()
                    clipRect(
                        left = -past,
                        top = if (top) -past else 0f,
                        right = size.width + past,
                        bottom = if (bottom) size.height + past else size.height,
                    ) { this@drawWithContent.drawContent() }
                }.layout { measurable, constraints ->
                    // Far enough past a cut side to leave the corners and the outline out of sight.
                    val cut = CutBleed.roundToPx()
                    val above = if (top) 0 else cut
                    val below = if (bottom) 0 else cut
                    val placeable = measurable.measure(constraints.offset(vertical = above + below))
                    layout(placeable.width, placeable.height - above - below) { placeable.place(0, -above) }
                }.sticker(Radius.cardLg, theme.surfaceSticker, theme.outline),
        )
        content()
    }
}

private val StickerGap = 6.dp
private val CutBleed = 32.dp

@PreviewLightDark
@Composable
internal fun AboutPreview() =
    AtlasTheme {
        AboutContent(
            "1.0.0",
            Licenses(
                LicenseEntry("app", "Doomlings Atlas", "GPL-3.0", "License text."),
                listOf(LicenseEntry("font", "A font", "OFL-1.1", "License text.")),
                listOf(LicenseEntry("lib", "A library", "Apache-2.0", null)),
            ),
            onBack = {},
        )
    }

@PreviewLightDark
@Composable
internal fun AboutOpenLicensePreview() =
    AtlasTheme {
        val text = "A first paragraph of the license, long enough to take a second line.\n\nA second one.\n\nThe last."
        AboutContent(
            "1.0.0",
            Licenses(
                LicenseEntry("app", "Doomlings Atlas", "GPL-3.0", text),
                listOf(LicenseEntry("font", "A font", "OFL-1.1", text)),
                listOf(LicenseEntry("lib", "A library", "Apache-2.0", text)),
            ),
            onBack = {},
            openAtStart = "font",
        )
    }

@PreviewLightDark
@Composable
internal fun AboutScrolledPreview() =
    AtlasTheme {
        AboutContent(
            "1.0.0",
            Licenses(
                LicenseEntry("app", "Doomlings Atlas", "GPL-3.0", "License text."),
                listOf(LicenseEntry("font", "A font", "OFL-1.1", "License text.")),
                (1..20).map { LicenseEntry("lib $it", "Library $it", "Apache-2.0", "License text.") },
            ),
            onBack = {},
            scrolledAtStart = true,
        )
    }

@PreviewLightDark
@Composable
internal fun AboutUpdatePreview() =
    AtlasTheme {
        AboutContent("1.0.0", null, onBack = {}, update = SampleUpdate)
    }
