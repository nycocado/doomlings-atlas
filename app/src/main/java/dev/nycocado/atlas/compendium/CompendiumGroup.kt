package dev.nycocado.atlas.compendium

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.CARD_RATIO
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardName
import dev.nycocado.atlas.card.Trait
import dev.nycocado.atlas.card.face
import dev.nycocado.atlas.cardpane.ListDetailLayout
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.CardStack
import dev.nycocado.atlas.ui.component.Hold
import dev.nycocado.atlas.ui.component.NameText
import dev.nycocado.atlas.ui.component.RoundButton
import dev.nycocado.atlas.ui.component.printed
import dev.nycocado.atlas.ui.component.tagged
import dev.nycocado.atlas.ui.component.within
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.Space

// The first cell of an open card group, where its stack was: a round button that collapses it, with the group's name
// and count under it, centered in a cell the size of a card's art, so the variants after it keep the grid's columns.
@Composable
internal fun GroupCollapse(
    cell: GridCell.Collapse,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = AtlasTheme.colors
    val count = cell.count
    Column(
        modifier.fillMaxWidth().aspectRatio(CARD_RATIO),
        verticalArrangement = Arrangement.spacedBy(Space.s2, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RoundButton(
            R.drawable.ic_back,
            R.string.card_group_collapse,
            onCollapse,
            description =
                cell.shownName.tagged().within(
                    pluralStringResource(R.plurals.card_group_open, count, cell.shownName.text, count),
                ),
            onClickLabel = stringResource(R.string.card_group_collapse),
            // The back chevron turned to point up.
            iconRotation = 90f,
        )
        // The button already says all of this.
        NameText(
            groupTitle(cell.shownName, count),
            AtlasTypography.titleMd.copy(color = theme.onSurface, textAlign = TextAlign.Center),
            Modifier.clearAndSetSemantics {},
        )
    }
}

// The first variant's art and colors stand for the group.
@Composable
internal fun GroupStack(
    cell: GridCell.Stack,
    tilt: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    mark: CardMark? = null,
    hold: Hold? = null,
) = Box(modifier) {
    val first = cell.variants.first()
    val colors = first.face().colors
    val described =
        pluralStringResource(
            R.plurals.card_group_collapsed,
            cell.variants.size,
            cell.shownName.text,
            cell.variants.size,
        )
    CardStack(
        first.image,
        groupTitle(cell.shownName, cell.variants.size),
        colors,
        cell.shownName.tagged().within(mark?.described?.invoke(described) ?: described),
        tilt,
        onClick,
        stringResource(R.string.card_group_expand),
        hold = hold,
        dimmed = mark?.dimmed == true,
    )
    MarkOn(mark)
}

// Tagged whole: Android only hyphenates a word with the space after it under the same tag.
@Composable
private fun groupTitle(
    name: CardName,
    count: Int,
) = tagged(stringResource(R.string.card_group_title, name.text, count), name.language)

@PreviewLightDark
@Composable
internal fun CardGroupCollapsedPreview() = GroupSample(open = false)

@PreviewLightDark
@Composable
internal fun CardGroupOpenPreview() = GroupSample(open = true)

@PreviewLightDark
@Composable
internal fun CardGroupOpenWidePreview() = GroupSample(open = true, variants = 9)

// No group has a name this long yet: the name is a single card's.
@PreviewLightDark
@Composable
internal fun CardGroupLongNamePreview() =
    AtlasTheme {
        BlankCardImages {
            val name = CardName("Countershading", CardLanguage.English)
            Row(
                Modifier.background(AtlasTheme.colors.surface).padding(Space.s5),
                horizontalArrangement = Arrangement.spacedBy(Space.s5),
            ) {
                val colors = listOf(CardColor.Purple, CardColor.Red)
                CardStack("", groupTitle(name, 2), colors, printed(""), 0f, {}, "", Modifier.width(130.dp))
                Box(Modifier.width(130.dp)) { GroupCollapse(GridCell.Collapse(name.text, 2, name), {}) }
            }
        }
    }

@Composable
private fun GroupSample(
    open: Boolean,
    variants: Int = 3,
) = AtlasTheme {
    BlankCardImages {
        fun trait(
            id: String,
            name: String,
        ) = Trait(
            id,
            "classic",
            "",
            name,
            null,
            emptyList(),
            null,
            null,
            listOf(CardColor.Red),
            false,
            emptyList(),
            emptyList(),
        )
        val filter = CompendiumFilter(colors = setOf(CardColor.Red))
        CompendiumContent(
            filter,
            SearchResults(
                filter,
                listOf(
                    CompendiumEntry.Group("Kidney", (1..variants).map { trait("kidney-$it", "Kidney") }),
                    CompendiumEntry.Single(trait("impatience", "Impatience")),
                    CompendiumEntry.Single(trait("late", "Late")),
                ).toGridCells(if (open) setOf("Kidney") else emptySet()),
            ),
            {},
            {},
            {},
            {},
            ListDetailLayout.Single,
        )
    }
}
