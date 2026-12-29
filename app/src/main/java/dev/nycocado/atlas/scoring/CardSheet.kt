package dev.nycocado.atlas.scoring

import android.icu.text.ListFormatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.BlockContent
import dev.nycocado.atlas.card.CARD_RATIO
import dev.nycocado.atlas.card.CardFace
import dev.nycocado.atlas.card.CardName
import dev.nycocado.atlas.card.CardsInLanguage
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.Effect
import dev.nycocado.atlas.card.EffectKind
import dev.nycocado.atlas.card.NamedCard
import dev.nycocado.atlas.card.TextPart
import dev.nycocado.atlas.card.Trait
import dev.nycocado.atlas.card.cardImage
import dev.nycocado.atlas.card.face
import dev.nycocado.atlas.carddetail.EffectText
import dev.nycocado.atlas.carddetail.Symbol
import dev.nycocado.atlas.carddetail.actionColors
import dev.nycocado.atlas.carddetail.cardString
import dev.nycocado.atlas.ui.component.ActingSheet
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.NameText
import dev.nycocado.atlas.ui.component.PlayerDisc
import dev.nycocado.atlas.ui.component.SheetHandle
import dev.nycocado.atlas.ui.component.TraitGlyph
import dev.nycocado.atlas.ui.component.colorName
import dev.nycocado.atlas.ui.component.scrollFade
import dev.nycocado.atlas.ui.component.scrollsWithTheKeyboard
import dev.nycocado.atlas.ui.component.signed
import dev.nycocado.atlas.ui.component.tagged
import dev.nycocado.atlas.ui.component.takesFirstFocus
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.MdRadius
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.endsTogetherInLargeText
import dev.nycocado.atlas.ui.theme.sticker
import dev.nycocado.atlas.ui.theme.trait

// What a card's sheet shows of it, in the card language.
data class CardDetails(
    val card: NamedCard,
    val name: CardName,
    val face: CardFace,
)

internal fun CardsInLanguage.details(card: NamedCard) = CardDetails(card, name(card), face(card))

// The line that tells of holding a card.
@Composable
internal fun HoldLine(modifier: Modifier = Modifier) = InfoLine(stringResource(R.string.hold_for_details), modifier)

// What a card's sheet ends with. None where it is only to be read.
internal sealed interface SheetEnd {
    // It does what a tap on the card would.
    class Button(
        val label: String,
        // What comes of it, below the button.
        val note: String? = null,
        val takesAway: Boolean = false,
        val onClick: () -> Unit,
    ) : SheetEnd

    // In the button's place.
    class AlreadySo(
        val label: String,
    ) : SheetEnd

    class With(
        val player: PlayerEntry,
        val label: String,
    ) : SheetEnd
}

// The details of a card the game has or can have, over the screen that shows it. Its button closes the sheet before it acts.
@Composable
internal fun CardSheet(
    details: CardDetails,
    onDismiss: () -> Unit,
    end: SheetEnd? = null,
    // Of a catastrophe the game has.
    slot: Int? = null,
    // Below a catastrophe's World's End.
    note: String? = null,
) = ActingSheet(onDismiss, stringResource(R.string.close_details)) { close ->
    CardSheetContent(details, slot, note, end) { close(it) }
}

@Composable
internal fun ColumnScope.CardSheetContent(
    details: CardDetails,
    slot: Int? = null,
    note: String? = null,
    end: SheetEnd? = null,
    close: (then: () -> Unit) -> Unit = { it() },
) {
    val scroll = rememberScrollState()
    // The button stays in reach while the text scrolls.
    Column(
        Modifier
            .takesFirstFocus()
            .weight(1f, fill = false)
            .scrollsWithTheKeyboard(scroll, FocusRing.inside(MdRadius))
            .scrollFade(scroll)
            .verticalScroll(scroll)
            .padding(start = Space.s5, end = Space.s5, top = Space.s2, bottom = Space.s2),
    ) {
        Details(details, slot)
        if (note != null) InfoLine(note, Modifier.padding(top = Space.s4))
    }
    Column(Modifier.padding(start = Space.s5, end = Space.s5, bottom = Space.s6)) {
        when (end) {
            null -> {}

            is SheetEnd.Button -> {
                val act = { close(end.onClick) }
                val room = Modifier.padding(top = Space.s4)
                if (end.takesAway) {
                    QuietButton(end.label, act, room, AtlasTheme.colors.error)
                } else {
                    PrimaryButton(end.label, act, room)
                }
                if (end.note != null) InfoLine(end.note, Modifier.padding(top = 14.dp))
            }

            is SheetEnd.AlreadySo -> {
                EndLine(end.label, Arrangement.Center) {
                    Image(
                        painterResource(R.drawable.ic_check),
                        null,
                        Modifier.size(Sizes.icon),
                        colorFilter = ColorFilter.tint(AtlasTheme.colors.onSurface),
                    )
                }
            }

            is SheetEnd.With -> {
                EndLine(end.label, Arrangement.Start) {
                    PlayerDisc(end.player.player.genePool, end.player.genePool?.image, 40.dp)
                }
            }
        }
    }
}

// In the button's place, as tall.
@Composable
private fun EndLine(
    label: String,
    arrangement: Arrangement.Horizontal,
    before: @Composable () -> Unit,
) = Row(
    Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 54.dp),
    arrangement,
    Alignment.CenterVertically,
) {
    before()
    BasicText(
        label,
        Modifier.padding(start = 14.dp).weight(1f, fill = false),
        style = AtlasTypography.labelLg.copy(color = AtlasTheme.colors.onSurface),
    )
}

// In large text what the card does goes below its picture, for its lines to have the whole width.
@Composable
private fun Details(
    details: CardDetails,
    slot: Int?,
) {
    val large = LocalDensity.current.fontScale >= LARGE_TEXT
    val language = details.name.language
    val effects = details.face.blocks.mapNotNull { it.content as? BlockContent.Effect }
    // Of a trait it is as any other of its effects.
    val worldsEnd = effects.find { it.kind == EffectKind.WorldsEnd && details.card is Catastrophe }
    val rest: @Composable () -> Unit = {
        // What a catastrophe did as it came up is over.
        val color = AtlasTheme.colors.run { if (details.card is Catastrophe) onSurfaceVariant else onSurface }
        effects.filter { it != worldsEnd }.forEach {
            EffectText(
                it.text.inOneInk(),
                language,
                details.card,
                AtlasTheme.colors.actionColors(details.face.colors),
                style = AtlasTypography.bodyMd,
                color = color,
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(if (large) Space.s4 else Space.s5)) {
        AsyncImage(
            cardImage(details.card.image),
            null,
            Modifier
                .width(if (large) 114.dp else 128.dp)
                .aspectRatio(CARD_RATIO)
                .rotate(-2f)
                .sticker(
                    SheetCardShape,
                    AtlasTheme.colors.surfaceSticker,
                    AtlasTheme.colors.outline,
                    shadow = Shadow.stickerLg,
                ).clip(SheetCardShape),
        )
        Column(Modifier.weight(1f)) {
            NameText(
                details.name.tagged(),
                AtlasTypography.titleLg.copy(color = AtlasTheme.colors.onSurface),
                Modifier.semantics { heading() },
            )
            Facts(details, slot, Modifier.padding(top = Space.s1, bottom = 10.dp))
            if (!large) rest()
        }
    }
    if (large) {
        Spacer(Modifier.height(Space.s5))
        rest()
    }
    if (worldsEnd != null) WorldsEnd(details, worldsEnd)
}

private val SheetCardShape = RoundedCornerShape(12.dp)

// From here the parts of the Piles step and of its sheets that have no room side by side go one below the other.
internal const val LARGE_TEXT = 1.5f

// The words of the sheet are in the text's own color: the inks of a card tell its colors, which the line above already says.
private fun List<TextPart>.inOneInk() = map { if (it is TextPart.Words) it.copy(ink = null) else it }

// A trait's colors and face value, or which catastrophe of the game it is.
@Composable
private fun Facts(
    details: CardDetails,
    slot: Int?,
    modifier: Modifier,
) {
    val theme = AtlasTheme.colors
    val style = AtlasTypography.bodySm.copy(color = theme.onSurfaceVariant)
    val colors = details.face.colors
    if (details.card is Trait) {
        Row(modifier, Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
            colors.forEach { TraitGlyph(it, theme.trait(it).ink, 16.dp) }
            BasicText(
                listOfNotNull(
                    listed(colors.map { stringResource(colorName(it)) }),
                    details.face.faceValue?.let {
                        stringResource(R.string.face_value_of, signed(it)).endsTogetherInLargeText()
                    },
                ).joinToString("\u00A0· "),
                style = style,
            )
        }
    } else if (slot != null) {
        BasicText(stringResource(R.string.nth_of_the_game, ordinal(slot)), modifier, style)
    } else {
        Spacer(modifier)
    }
}

@Composable
private fun WorldsEnd(
    details: CardDetails,
    effect: BlockContent.Effect,
) {
    val theme = AtlasTheme.colors
    val language = details.name.language
    Column(
        Modifier
            .padding(top = Space.s6)
            .fillMaxWidth()
            .sticker(Radius.md, theme.surfaceSticker, theme.outline, shadow = Shadow.stickerLg)
            .padding(horizontal = Space.s4, vertical = 14.dp),
        Arrangement.spacedBy(Space.s2),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
            // As tall as in a text.
            Symbol(
                R.drawable.ic_symbol_worlds_end,
                Modifier.height(with(LocalDensity.current) { 16.sp.toDp() }),
            )
            BasicText(
                tagged(cardString(R.string.worlds_end, language).uppercase(), language),
                style = AtlasTypography.labelSm.copy(color = theme.yellowInk),
            )
        }
        EffectText(effect.text.inOneInk(), language, details.card, emptyList(), color = theme.yellowInk)
    }
}

// "Blue and Red", as the player's language joins them.
@Composable
internal fun listed(names: List<String>): String =
    ListFormatter.getInstance(LocalResources.current.configuration.locales[0]).format(names)

// Over the page: what the sheet has in it, as its window isn't drawn in a preview.
@Composable
private fun SheetSample(content: @Composable ColumnScope.() -> Unit) =
    AtlasTheme {
        BlankCardImages {
            Column(Modifier.background(AtlasTheme.colors.surface)) {
                SheetHandle(stringResource(R.string.close_details))
                content()
            }
        }
    }

// A trait that can be added, one of this pile and one another player has.
@PreviewLightDark
@Composable
internal fun CardSheetTraitsPreview() =
    SheetSample {
        CardSheetContent(
            sampleDetails(sampleTrait("fortunate")),
            end = SheetEnd.Button(stringResource(R.string.add_to_pile)) {},
        )
        val sentience = sampleDetails(sampleTrait("sentience"))
        CardSheetContent(
            sentience,
            end =
                SheetEnd.Button(
                    stringResource(R.string.remove_from_pile),
                    stringResource(R.string.color_question_leaves, sentience.name.text),
                    takesAway = true,
                ) {},
        )
        CardSheetContent(
            sampleDetails(sampleTrait("mindful")),
            end = SheetEnd.With(SamplePlayers[1], stringResource(R.string.in_pile_of, SamplePlayers[1].player.name)),
        )
    }

// One to choose, one already chosen and one only to be read.
@PreviewLightDark
@Composable
internal fun CardSheetCatastrophesPreview() =
    SheetSample {
        val counts = stringResource(R.string.only_worlds_end_counts)
        CardSheetContent(
            sampleDetails(sampleCatastrophe("the-big-one")),
            2,
            counts,
            SheetEnd.Button(stringResource(R.string.choose)) {},
        )
        CardSheetContent(
            sampleDetails(sampleCatastrophe("ice-age")),
            0,
            counts,
            SheetEnd.AlreadySo(stringResource(R.string.already_chosen)),
        )
        CardSheetContent(
            sampleDetails(sampleCatastrophe("deus-ex-machina")),
            2,
            stringResource(R.string.this_worlds_end_counts),
        )
    }

// The longest text of the Classic traits.
@PreviewLightDark
@Composable
internal fun CardSheetLongTextPreview() =
    SheetSample {
        CardSheetContent(
            sampleDetails(sampleTrait("regenerative-tissue")),
            end = SheetEnd.Button(stringResource(R.string.add_to_pile)) {},
        )
    }

// The longest of a catastrophe, in a window where it scrolls under its button.
@PreviewLightDark
@Composable
internal fun CardSheetScrollsPreview() =
    SheetSample {
        CardSheetContent(
            sampleDetails(sampleCatastrophe("ai-takeover")),
            1,
            stringResource(R.string.only_worlds_end_counts),
            SheetEnd.Button(stringResource(R.string.choose)) {},
        )
    }
