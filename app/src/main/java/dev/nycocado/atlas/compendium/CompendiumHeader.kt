package dev.nycocado.atlas.compendium

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.R
import dev.nycocado.atlas.ui.component.HeaderBandGap
import dev.nycocado.atlas.ui.component.HeaderCollapse
import dev.nycocado.atlas.ui.component.HeaderSurface
import dev.nycocado.atlas.ui.component.OneRowHeader
import dev.nycocado.atlas.ui.component.RoundButton
import dev.nycocado.atlas.ui.component.RoundButtonStyle
import dev.nycocado.atlas.ui.component.androidBars
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.sticker

@Composable
internal fun Header(
    search: TextFieldState,
    collapse: HeaderCollapse,
    rail: Boolean,
    onAboutClick: () -> Unit,
    // When hidden, the search takes the button's place.
    showAbout: Boolean,
    bars: WindowInsets = WindowInsets.androidBars,
    onSearchFocusChange: (Boolean) -> Unit,
) {
    // The title row, the part of the box that collapses. Set by the layout, read in the same pass.
    var titleHeight by remember { mutableIntStateOf(0) }
    HeaderSurface(collapse, HeaderBandGap, bars) {
        Box(with(collapse) { Modifier.collapsingTitle { titleHeight } }) {
            HeaderParts(
                rail,
                { titleHeight = it },
                Modifier.fillMaxWidth(),
                title = { HeaderTitle() },
                search = { SearchField(search, onSearchFocusChange) },
                about = { InfoButton(showAbout, with(collapse) { Modifier.opensForFocus() }, onAboutClick) },
            )
        }
    }
}

@Composable
private fun HeaderTitle() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s3),
    ) {
        Image(painterResource(R.drawable.logo_mark_dark), null, Modifier.size(40.dp))
        BasicText(
            stringResource(R.string.app_name),
            Modifier.semantics { heading() },
            style = AtlasTypography.headline.copy(color = AtlasTheme.colors.onInverseSurface),
        )
    }
}

// Title and info button above the search, or all in one row with the search centered on the whole row.
// Handwritten: Row centers a child between its neighbors, not on the row.
@Composable
private fun HeaderParts(
    rail: Boolean,
    onTitleHeight: (Int) -> Unit,
    modifier: Modifier,
    title: @Composable () -> Unit,
    search: @Composable () -> Unit,
    about: @Composable () -> Unit,
) = Layout({
    // Each part is wrapped, so there are always three to measure, even while the info button is hidden.
    Box { title() }
    Box { search() }
    Box { about() }
}, modifier) { (titleSlot, searchSlot, aboutSlot), constraints ->
    val width = constraints.maxWidth
    val side = Space.s5.roundToPx()
    val loose = constraints.copy(minWidth = 0, minHeight = 0, maxWidth = (width - side * 2).coerceAtLeast(0))
    if (rail) {
        val top = OneRowHeader.top.roundToPx()
        val gap = Space.s4.roundToPx()
        val title = titleSlot.measure(loose)
        val about = aboutSlot.measure(loose)
        val from = side + title.width + gap
        val to = width - side - about.width - if (about.width > 0) gap else 0
        val searchWidth = minOf(MaxWidth.compact.roundToPx(), to - from).coerceAtLeast(0)
        val search = searchSlot.measure(loose.copy(minWidth = searchWidth, maxWidth = searchWidth))
        val row = maxOf(title.height, search.height, about.height)
        layout(width, top + row + OneRowHeader.bottom.roundToPx()) {
            title.placeRelative(side, top + (row - title.height) / 2)
            val x = ((width - search.width) / 2).coerceIn(from, (to - search.width).coerceAtLeast(from))
            search.placeRelative(x, top + (row - search.height) / 2)
            about.placeRelative(width - side - about.width, top + (row - about.height) / 2)
        }
    } else {
        val outer = minOf(width, MaxWidth.content.roundToPx())
        val start = Alignment.CenterHorizontally.align(outer, width, layoutDirection) + side
        val inner = loose.copy(maxWidth = (outer - side * 2).coerceAtLeast(0))
        val about = aboutSlot.measure(inner)
        val title = titleSlot.measure(inner.copy(maxWidth = (inner.maxWidth - about.width).coerceAtLeast(0)))
        val search = searchSlot.measure(inner.copy(minWidth = inner.maxWidth))
        val row = maxOf(title.height, about.height)
        val rowTop = Space.s2.roundToPx() + Space.s1.roundToPx()
        val titleRow = Space.s1.roundToPx() + row + Space.s4.roundToPx()
        onTitleHeight(titleRow)
        layout(width, Space.s2.roundToPx() + titleRow + search.height + Space.s3.roundToPx()) {
            title.placeRelative(start, rowTop + Alignment.CenterVertically.align(title.height, row))
            about.placeRelative(
                start + inner.maxWidth - about.width,
                rowTop + Alignment.CenterVertically.align(about.height, row),
            )
            search.placeRelative(start, Space.s2.roundToPx() + titleRow)
        }
    }
}

@Composable
private fun InfoButton(
    show: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    if (!show) return
    // The header clips while collapsing, so it leaves room for the button's shadow.
    RoundButton(
        R.drawable.ic_info,
        R.string.about,
        onClick,
        modifier.padding(end = Shadow.sticker, bottom = Shadow.sticker),
        style = RoundButtonStyle.QuietOnHeader,
    )
}

@Composable
internal fun SearchField(
    search: TextFieldState,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.search_label),
    placeholder: String = stringResource(R.string.search_placeholder),
) {
    val theme = AtlasTheme.colors
    val focusManager = LocalFocusManager.current
    BasicTextField(
        state = search,
        modifier =
            modifier
                // Its clear button's focus is the search's too.
                .onFocusChanged { onFocusChange(it.hasFocus) }
                .fillMaxWidth()
                .semantics { contentDescription = label },
        lineLimits = TextFieldLineLimits.SingleLine,
        // Results already update while typing: the search key only closes the keyboard.
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { focusManager.clearFocus() },
        textStyle = AtlasTypography.bodyMd.copy(color = theme.onSurface),
        cursorBrush = SolidColor(theme.onSurface),
        // The pill and its magnifier are the field's own, so a tap anywhere on them starts typing.
        decorator = { field ->
            Row(
                Modifier
                    .heightIn(min = Sizes.searchField)
                    .sticker(CircleShape, theme.surfaceSticker, theme.outline)
                    .padding(horizontal = Space.s4),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painterResource(R.drawable.ic_search),
                    null,
                    Modifier.size(Sizes.icon),
                    colorFilter = ColorFilter.tint(theme.onSurface),
                )
                Box(Modifier.weight(1f), Alignment.CenterStart) {
                    if (search.text.isEmpty()) {
                        BasicText(
                            placeholder,
                            style = AtlasTypography.bodyMd.copy(color = theme.onSurfaceVariant),
                            overflow = TextOverflow.Ellipsis,
                            maxLines = 1,
                            autoSize =
                                TextAutoSize.StepBased(
                                    minFontSize = minLabelSize,
                                    maxFontSize = AtlasTypography.bodyMd.fontSize,
                                ),
                        )
                    }
                    field()
                }
                ClearButton(search)
            }
        },
    )
}

@Composable
private fun RowScope.ClearButton(search: TextFieldState) {
    val clear = stringResource(R.string.clear_search)
    AnimatedVisibility(search.text.isNotEmpty(), enter = fadeIn(Motion.spec()), exit = fadeOut(Motion.spec())) {
        Box(
            Modifier
                .size(Sizes.touchTarget)
                .clickable(null, FocusRing.inside(), role = Role.Button) { search.clearText() }
                .semantics { contentDescription = clear },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(R.drawable.ic_clear),
                null,
                Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(AtlasTheme.colors.onSurface),
            )
        }
    }
}

@PreviewLightDark
@Composable
internal fun HeaderPreview() = HeaderSample("", rail = false)

@PreviewLightDark
@Composable
internal fun HeaderHalfCollapsedPreview() = HeaderSample("", rail = false, collapsed = 0.5f)

@PreviewLightDark
@Composable
internal fun HeaderRailPreview() = HeaderSample("Adorable", rail = true)

@PreviewLightDark
@Composable
internal fun SearchFieldPreview() = AtlasTheme { Frame { SearchField(rememberTextFieldState(), {}) } }

@PreviewLightDark
@Composable
internal fun SearchFieldTypedPreview() = AtlasTheme { Frame { SearchField(rememberTextFieldState("Adorable"), {}) } }

@Composable
private fun Frame(content: @Composable () -> Unit) =
    Box(Modifier.background(AtlasTheme.colors.surface).padding(Space.s4)) { content() }

@Composable
private fun HeaderSample(
    query: String,
    rail: Boolean,
    collapsed: Float = 0f,
) = AtlasTheme {
    val collapse = remember { HeaderCollapse(initial = collapsed, rail = rail) }
    Box(Modifier.background(AtlasTheme.colors.surface)) {
        Header(rememberTextFieldState(query), collapse, rail, {}, showAbout = true) {}
    }
}
