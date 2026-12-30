package dev.nycocado.atlas.carddetail

import android.annotation.SuppressLint
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.round
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import dev.nycocado.atlas.card.Age
import dev.nycocado.atlas.card.CARD_RATIO
import dev.nycocado.atlas.card.Card
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardFace
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.CardText
import dev.nycocado.atlas.card.CardTranslations
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.Effect
import dev.nycocado.atlas.card.EffectKind
import dev.nycocado.atlas.card.GenePool
import dev.nycocado.atlas.card.MeaningOfLife
import dev.nycocado.atlas.card.Merchant
import dev.nycocado.atlas.card.NamedCard
import dev.nycocado.atlas.card.Trait
import dev.nycocado.atlas.card.TraitIcon
import dev.nycocado.atlas.card.Treasure
import dev.nycocado.atlas.card.cardImage
import dev.nycocado.atlas.cardpane.CardStatusBarIcons
import dev.nycocado.atlas.cardpane.ListDetailLayout
import dev.nycocado.atlas.ui.component.BackButton
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.FocusPlaces
import dev.nycocado.atlas.ui.component.NameText
import dev.nycocado.atlas.ui.component.PagePlace
import dev.nycocado.atlas.ui.component.PageReading
import dev.nycocado.atlas.ui.component.PageTexts
import dev.nycocado.atlas.ui.component.ReadingArea
import dev.nycocado.atlas.ui.component.ReadingColumn
import dev.nycocado.atlas.ui.component.WideWindow
import dev.nycocado.atlas.ui.component.androidBars
import dev.nycocado.atlas.ui.component.pointsText
import dev.nycocado.atlas.ui.component.readInTurn
import dev.nycocado.atlas.ui.component.readsText
import dev.nycocado.atlas.ui.component.rememberPagePlace
import dev.nycocado.atlas.ui.component.rememberPageReading
import dev.nycocado.atlas.ui.component.scrolls
import dev.nycocado.atlas.ui.component.shownName
import dev.nycocado.atlas.ui.component.signed
import dev.nycocado.atlas.ui.component.spokenName
import dev.nycocado.atlas.ui.component.tagged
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
import dev.nycocado.atlas.ui.theme.Stroke
import dev.nycocado.atlas.ui.theme.focusInView
import dev.nycocado.atlas.ui.theme.inkOver
import dev.nycocado.atlas.ui.theme.screenStays
import dev.nycocado.atlas.ui.theme.sticker
import dev.nycocado.atlas.ui.theme.trait
import dev.nycocado.atlas.ui.theme.traitPaint
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

@Composable
fun CardDetailScreen(
    card: Card,
    // Changes each time a card opens, the same one included.
    opening: Int,
    translations: CardTranslations,
    chosen: CardLanguage,
    onLanguageChange: (CardLanguage) -> Unit,
    layout: ListDetailLayout,
    library: CardLibrary,
    onBack: () -> Unit,
    onCardClick: (String) -> Unit,
    // What the left arrow goes to.
    atLeft: FocusRequester? = null,
    // On top, and not under a card it cites, also while the back gesture shows it.
    inUse: Boolean = true,
    // Of the open cards, by their opening.
    places: FocusPlaces,
) {
    // A new angle each time the card opens, kept while it stays open, rotation included. Never within 1.5° of
    // straight, where the card stops looking like it lies on the table. The scroll starts at the top the same way. Both
    // under a key, as rememberSaveable gives back what another opening saved whatever its inputs.
    val (tilt, place) =
        key(opening) {
            val tilt =
                rememberSaveable {
                    if (Random.nextBoolean()) {
                        lerp(-3f, -1.5f, Random.nextFloat())
                    } else {
                        lerp(1.5f, 2.5f, Random.nextFloat())
                    }
                }
            tilt to rememberPagePlace()
        }
    val reading = key(opening) { rememberPageReading(place.scroll, inUse, atLeft, places, opening) }
    // A card without the chosen language shows its printed text; the choice itself stays.
    val languages = (card as? NamedCard)?.let { translations.languages(it) }.orEmpty()
    val language = chosen.takeIf { it in languages } ?: CardLanguage.English
    CardDetailContent(
        card = card,
        tilt = tilt,
        reading = reading,
        onBack = onBack,
        layout = layout,
        translations = translations,
        languages = languages,
        language = language,
        onLanguageChange = onLanguageChange,
        library = library,
        onCardClick = onCardClick,
        stays = screenStays(),
        place = place,
    )
}

// Ahead of the tap that opens one, as the list may not have read it.
@Composable
private fun ReadsCitedPictures(
    card: Card,
    library: CardLibrary,
    // Of the card they open as, which is this one's.
    cardWidth: Dp,
) {
    if (LocalInspectionMode.current) return
    val context = LocalContext.current
    val width = with(LocalDensity.current) { cardWidth.roundToPx() }
    LaunchedEffect(card, library, width) {
        (card as? NamedCard)
            ?.effects
            .orEmpty()
            .flatMap { library.citations(card, it.text) }
            .distinctBy { it.card.id }
            .forEach { cited ->
                SingletonImageLoader.get(context).enqueue(
                    ImageRequest
                        .Builder(context)
                        .data(cardImage(cited.card.image))
                        .size(width, (width / CARD_RATIO).roundToInt())
                        .precision(Precision.INEXACT)
                        .build(),
                )
            }
    }
}

@Composable
fun CardDetailContent(
    card: Card,
    tilt: Float,
    onBack: () -> Unit,
    layout: ListDetailLayout = ListDetailLayout.Single,
    translations: CardTranslations = CardTranslations(),
    languages: List<CardLanguage> = listOf(CardLanguage.English),
    language: CardLanguage = CardLanguage.English,
    onLanguageChange: (CardLanguage) -> Unit = {},
    library: CardLibrary = CardLibrary.loading,
    onCardClick: (String) -> Unit = {},
    initialStoryExpanded: Boolean = false,
    reading: PageReading = rememberPageReading(),
    // Not on its way out, as when the back gesture shows the screen below.
    stays: Boolean = true,
    // Of the reading's scroll.
    place: PagePlace? = null,
) {
    val theme = AtlasTheme.colors
    val face = translations.face(card, language)
    // Only traits have a color: every other card's panel stays neutral, so it can't be read as a trait color.
    val colored = face.colors.isNotEmpty()
    val paint =
        PanelPaint(
            fills = if (colored) face.colors.map { theme.trait(it).fill } else listOf(theme.surfaceSunk),
            dots = if (colored) theme.inkOver(face.colors) else theme.outlineSoft,
            outline = theme.outline,
        )
    // In pixels down the texts, for the badge beside it.
    val nameLine = remember { mutableFloatStateOf(0f) }
    // The same ones as the window changes, with the story as it was left.
    val texts =
        rememberMovable {
            CardTexts(card, face, languages, language, onLanguageChange, library, onCardClick, initialStoryExpanded) {
                nameLine.floatValue = it
            }
        }
    BoxWithConstraints(Modifier.fillMaxSize().background(theme.surface)) {
        val beside = layout.cardOwnsStatusBar && maxWidth >= WideWindow
        reading.KeepsTheFocusIn(beside)
        if (beside) {
            CardStatusBarIcons(layout, darkIcons = false, stays)
            val picture =
                BesidePicture(
                    IntSize(constraints.maxWidth, constraints.maxHeight),
                    WindowInsets.androidBars,
                    LocalLayoutDirection.current,
                )
            with(LocalDensity.current) { ReadsCitedPictures(card, library, picture.width(this).toDp()) }
            TextBesideCard(
                reading,
                place,
                panel = { BesidePanel(card.image, tilt, picture, paint, onBack) },
                badge =
                    face.faceValue?.let { points ->
                        { modifier ->
                            PointsBadge(
                                points,
                                modifier.offset {
                                    val middle = picture.top(this) + nameLine.floatValue
                                    IntOffset(30.dp.roundToPx(), (middle - Sizes.pointsBadge.toPx() / 2).roundToInt())
                                },
                            )
                        }
                    },
                picture,
                texts,
            )
        } else {
            // Status bar icons take the color the design puts on the panel, then on the page once the panel has scrolled past.
            val onPanel = if (colored) paint.dots else theme.onSurface
            val scroll = reading.scroll
            val panelHeight = with(LocalDensity.current) { PanelHeight.roundToPx() }
            val panelPassed by remember(scroll, panelHeight) { derivedStateOf { scroll.value >= panelHeight } }
            CardStatusBarIcons(layout, (if (panelPassed) theme.onSurface else onPanel).luminance() < 0.5f, stays)
            ReadsCitedPictures(card, library, CardWidth)
            TextUnderCard(
                reading,
                place,
                layout,
                panel = { Panel(card.image, tilt, paint, onBack) },
                badge = face.faceValue?.let { points -> { modifier -> PointsBadge(points, modifier) } },
                texts,
            )
            if (layout.cardOwnsStatusBar) StatusBarStrip(scroll, paint.fills) { panelPassed }
        }
    }
}

// Goes on as it is when the window puts it in another place.
@Composable
private fun rememberMovable(content: @Composable () -> Unit): @Composable () -> Unit {
    val now by rememberUpdatedState(content)
    return remember { movableContentOf { now() } }
}

// The page as on a phone. What is below the panel is a column in the middle of a window wider than it.
@Composable
private fun TextUnderCard(
    reading: PageReading,
    place: PagePlace?,
    layout: ListDetailLayout,
    panel: @Composable () -> Unit,
    badge: (@Composable (Modifier) -> Unit)?,
    texts: @Composable () -> Unit,
) {
    val edge = statusBarEdge(layout)
    // Below the status bar's strip, when a keyboard goes back up the page, and above the navigation bar. In the sheet, a ring is
    // as far from the outline below it as from the ones at its sides.
    val above = with(LocalDensity.current) { edge.toDp() }
    val below =
        if (layout.cardOwnsStatusBar) WindowInsets.androidBars.asPaddingValues().calculateBottomPadding() else Space.s2
    CompositionLocalProvider(LocalBringIntoViewSpec provides focusInView(below, above)) {
        ReadingColumn(
            reading,
            // Under a short card too, or a tap there as it opens would go to the screen below.
            Modifier.endsUnderStatusBar(edge, reading.scroll).fillMaxSize(),
            (place?.run { Modifier.keepsPlace(PageTexts(beside = false, edge, reading::textBounds)) } ?: Modifier)
                .windowInsetsPadding(WindowInsets.androidBars.only(WindowInsetsSides.Bottom))
                .padding(bottom = Space.s5),
        ) {
            // Over the name, whose ring goes behind the badge.
            Box(Modifier.zIndex(1f)) {
                panel()
                badge?.invoke(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .inColumn()
                        .wrapContentWidth(Alignment.End)
                        .offset(x = (-64).dp, y = 30.dp),
                )
            }
            Box(Modifier.inColumn().padding(start = Space.s5, end = Space.s5, top = 22.dp)) { texts() }
        }
    }
}

@Composable
private fun Modifier.inColumn() =
    clearOfSides()
        .fillMaxWidth()
        .wrapContentWidth()
        .widthIn(max = MaxWidth.content)
        .fillMaxWidth()

// The panel stays, and only the text beside it scrolls.
@Composable
private fun TextBesideCard(
    reading: PageReading,
    place: PagePlace?,
    panel: @Composable () -> Unit,
    badge: (@Composable (Modifier) -> Unit)?,
    picture: BesidePicture,
    texts: @Composable () -> Unit,
) {
    val bars = WindowInsets.androidBars
    val overscroll = rememberOverscrollEffect()
    CompositionLocalProvider(
        LocalBringIntoViewSpec provides focusInView(bars.asPaddingValues().calculateBottomPadding()),
    ) {
        ReadingArea(reading, Modifier.fillMaxSize().windowInsetsPadding(bars.only(WindowInsetsSides.Top))) {
            Row {
                // TalkBack reads each side by itself. Over the text, for the badge.
                Box(
                    Modifier
                        .zIndex(1f)
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics { isTraversalGroup = true }
                        .scrollable(
                            reading.scroll,
                            Orientation.Vertical,
                            overscrollEffect = overscroll,
                            reverseDirection = true,
                        ),
                ) {
                    panel()
                    badge?.invoke(Modifier.align(Alignment.TopEnd))
                }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics { isTraversalGroup = true }
                        .scrolls(reading, overscroll)
                        .then(
                            place?.run { Modifier.keepsPlace(PageTexts(beside = true, 0, reading::textBounds)) }
                                ?: Modifier,
                        ).windowInsetsPadding(bars.only(WindowInsetsSides.End + WindowInsetsSides.Bottom))
                        .wrapContentWidth(Alignment.Start)
                        .widthIn(max = MaxWidth.content)
                        .fillMaxWidth()
                        .startsLevelWith(picture)
                        .padding(start = 48.dp, end = Space.s5, bottom = Space.s5),
                ) { texts() }
            }
        }
    }
    Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(bars).background(AtlasTheme.colors.inverseSurface))
}

@Composable
private fun CardTexts(
    card: Card,
    face: CardFace,
    languages: List<CardLanguage>,
    language: CardLanguage,
    onLanguageChange: (CardLanguage) -> Unit,
    library: CardLibrary,
    onCardClick: (String) -> Unit,
    initialStoryExpanded: Boolean,
    onNameLine: (middle: Float) -> Unit,
) {
    // Keyed by the card, so opening another card starts the animations fresh instead of animating from the last.
    key(card.id) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Heading(card, face, language, library, onNameLine)
            val selector: (@Composable () -> Unit)? =
                if (languages.size > 1) {
                    { LanguageSelector(languages, language, onLanguageChange) }
                } else {
                    null
                }
            // Without a text bubble to hang on, the selector takes its own row where the bubble would be.
            if (face.blocks.isEmpty()) {
                selector?.let { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { it() } }
            }
            face.blocks.forEach { block ->
                BlockBubble(
                    block,
                    language,
                    card,
                    face.colors,
                    library,
                    onCardClick,
                    selector.takeIf { block.selector },
                    initialStoryExpanded,
                )
            }
        }
    }
}

// The name and what the card is, which a keyboard reads as one.
@Composable
private fun Heading(
    card: Card,
    face: CardFace,
    language: CardLanguage,
    library: CardLibrary,
    onNameLine: (middle: Float) -> Unit,
) = Box {
    val theme = AtlasTheme.colors
    Spacer(Modifier.matchParentSize().readsText(FocusRing.around(MdRadius)))
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column {
            val spokenName = card.spokenName()
            NameText(
                card.shownName().tagged(),
                AtlasTypography.display.copy(color = theme.onSurface),
                if (card is GenePool) {
                    Modifier.clearAndSetSemantics {
                        heading()
                        text = spokenName
                    }
                } else {
                    Modifier.semantics(mergeDescendants = true) { heading() }
                },
                onFirstLine = onNameLine,
            )
            AnimatedContent(
                face.name
                    .takeIf { language != CardLanguage.English && it != (card as? NamedCard)?.name }
                    ?.let { it to language },
                transitionSpec = LanguageChange,
                label = "translated name",
            ) { shown ->
                shown?.let { (name, shownLanguage) ->
                    NameText(
                        tagged(name, shownLanguage),
                        AtlasTypography.titleLg.copy(color = theme.onSurfaceVariant),
                    )
                }
            }
        }
        Pills(face, language, library.setName(card))
    }
}

// What a player reads or taps, while the panel and the page go on to the window's edges.
@Composable
private fun Modifier.clearOfSides() = windowInsetsPadding(WindowInsets.androidBars.only(WindowInsetsSides.Horizontal))

private val CardWidth = 228.dp

// Below the status bar.
private val PanelHeight = 420.dp
private val PanelShape = RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp)
private val BesidePanelShape = RoundedCornerShape(topEnd = 40.dp, bottomEnd = 40.dp)

private class PanelPaint(
    val fills: List<Color>,
    val dots: Color,
    val outline: Color,
)

// The card beside its text, always whole, however low the window: 12 clear above and below it and 8 for its tilt, and at its
// sides the back button's room. Asked for as it is laid out, as the bars can change without anything else.
private class BesidePicture(
    private val window: IntSize,
    private val bars: WindowInsets,
    private val direction: LayoutDirection,
) {
    fun width(density: Density): Int =
        with(density) {
            val aside =
                if (direction ==
                    LayoutDirection.Ltr
                ) {
                    bars.getLeft(this, direction)
                } else {
                    bars.getRight(this, direction)
                }
            minOf(
                320.dp.toPx(),
                (height(this) - 32.dp.toPx()) * CARD_RATIO,
                window.width / 2f - aside - 144.dp.toPx(),
            ).roundToInt().coerceAtLeast(0)
        }

    // Below the status bar.
    fun top(density: Density): Int = (height(density) - (width(density) / CARD_RATIO).roundToInt()) / 2

    private fun height(density: Density) = window.height - bars.getTop(density) - bars.getBottom(density)
}

private fun Modifier.sizeOf(picture: BesidePicture) =
    layout { measurable, _ ->
        val width = picture.width(this)
        val placeable = measurable.measure(Constraints.fixed(width, (width / CARD_RATIO).roundToInt()))
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

private fun Modifier.startsLevelWith(picture: BesidePicture) =
    layout { measurable, constraints ->
        val top = picture.top(this)
        val placeable = measurable.measure(constraints.offset(vertical = -top))
        layout(placeable.width, placeable.height + top) { placeable.place(0, top) }
    }

// Keeps what scrolls away from behind the status bar's icons: the top of the panel's own paint, without its dots, as if
// the panel's edge stayed in place, then the page's color. Not there before the first scroll.
@Composable
private fun StatusBarStrip(
    scroll: ScrollState,
    fills: List<Color>,
    panelPassed: () -> Boolean,
) {
    val page = AtlasTheme.colors.surface
    Spacer(
        Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.androidBars).drawBehind {
            if (scroll.value == 0) return@drawBehind
            if (panelPassed()) return@drawBehind drawRect(page)
            // The panel's size and place before any scroll, past the screen's sides and top.
            val bleed = Stroke.strong.toPx()
            val end = Offset(size.width + bleed * 2, size.height + PanelHeight.toPx() + bleed)
            translate(-bleed, -bleed) {
                drawRect(traitPaint(fills, end), size = Size(end.x, size.height + bleed))
            }
        },
    )
}

// How far down the page the status bar reaches. Beside the list, the page starts above the screen by the sheet's outline.
@Composable
private fun statusBarEdge(layout: ListDetailLayout): Int {
    val bars = WindowInsets.androidBars
    return with(LocalDensity.current) {
        bars.getTop(this) + if (layout.cardOwnsStatusBar) 0 else Stroke.sticker.roundToPx()
    }
}

// Where TalkBack stops as it goes back up the page: unlike a keyboard's focus, it doesn't ask the BringIntoViewSpec and scrolls
// to where the page is cut. The page goes on
// up to the screen's top, where the panel shows before any scroll, and is cut at the bar's edge once the strip is there.
private fun Modifier.endsUnderStatusBar(
    edge: Int,
    scroll: ScrollState,
) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.offset(vertical = -edge))
    layout(placeable.width, placeable.height + edge) { placeable.place(0, edge) }
}.graphicsLayer { clip = scroll.value > 0 }
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.offset(vertical = edge))
        layout(placeable.width, placeable.height - edge) { placeable.place(0, -edge) }
    }

@Composable
private fun Panel(
    image: String,
    tilt: Float,
    paint: PanelPaint,
    onBack: () -> Unit,
) = Box(
    Modifier
        .fillMaxWidth()
        .bleed(start = Stroke.strong, top = Stroke.strong, end = Stroke.strong)
        .panel(paint, PanelShape)
        .padding(top = Stroke.strong, start = Stroke.strong, end = Stroke.strong)
        .clearOfSides()
        .windowInsetsPadding(WindowInsets.androidBars.only(WindowInsetsSides.Top))
        .height(PanelHeight),
) {
    Picture(image, tilt, Modifier.align(Alignment.Center), Modifier.width(CardWidth).aspectRatio(CARD_RATIO))
    // After the card, so a card picked up and dragged passes under it.
    Back(onBack)
}

// From under the status bar to the window's end.
@Composable
private fun BesidePanel(
    image: String,
    tilt: Float,
    picture: BesidePicture,
    paint: PanelPaint,
    onBack: () -> Unit,
) = Box(
    Modifier
        .fillMaxSize()
        .bleed(start = Stroke.strong, top = Stroke.strong, bottom = Stroke.strong)
        .panel(paint, BesidePanelShape)
        .padding(start = Stroke.strong, top = Stroke.strong, bottom = Stroke.strong)
        .windowInsetsPadding(WindowInsets.androidBars.only(WindowInsetsSides.Start)),
) {
    Picture(
        image,
        tilt,
        Modifier.align(Alignment.TopCenter).offset { IntOffset(0, picture.top(this)) },
        Modifier.sizeOf(picture),
    )
    Back(onBack, stays = true)
}

private fun Modifier.panel(
    paint: PanelPaint,
    shape: Shape,
) = // A dragged card can leave the panel, but only shows inside its frame.
    clip(shape)
        .drawBehind {
            val step = 18.dp.toPx()
            val radius = 1.6.dp.toPx()
            drawRect(traitPaint(paint.fills, Offset(size.width, size.height)))
            var y = step / 2
            while (y < size.height) {
                var x = step / 2
                while (x < size.width) {
                    drawCircle(paint.dots, radius, Offset(x, y))
                    x += step
                }
                y += step
            }
        }.border(Stroke.strong, paint.outline, shape)

@Composable
private fun Back(
    onBack: () -> Unit,
    stays: Boolean = false,
) = Box(Modifier.padding(start = Space.s4, top = Space.s5).readInTurn(stays)) { BackButton(onBack) }

@Composable
private fun Picture(
    image: String,
    tilt: Float,
    modifier: Modifier,
    size: Modifier,
) {
    val theme = AtlasTheme.colors
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val lift = remember { Animatable(0f) }
    val drop = {
        scope.launch { drag.animateTo(Offset.Zero, spring(Spring.DampingRatioMediumBouncy)) }
        scope.launch { lift.animateTo(0f, spring(Spring.DampingRatioMediumBouncy)) }
    }
    val context = LocalContext.current
    AsyncImage(
        model =
            remember(image, context) {
                // Until it is read at this size, the smaller one the list already has: Coil keeps both under the picture's address.
                val address = cardImage(image)
                ImageRequest
                    .Builder(context)
                    .data(address)
                    .placeholderMemoryCacheKey(address)
                    .build()
            },
        contentDescription = null,
        modifier =
            modifier
                // Easter egg: long press picks the card up off the table, drag moves it, release puts it back.
                .pointerInput(Unit) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            scope.launch {
                                lift.animateTo(
                                    1f,
                                    spring(Spring.DampingRatioMediumBouncy),
                                )
                            }
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            scope.launch { drag.snapTo(drag.value + amount) }
                        },
                        onDragEnd = { drop() },
                        onDragCancel = { drop() },
                    )
                }.offset { drag.value.round() }
                .graphicsLayer {
                    scaleX = 1f + 0.08f * lift.value
                    scaleY = 1f + 0.08f * lift.value
                    rotationZ = tilt * (1f - lift.value)
                }.then(size)
                .sticker(
                    Radius.cardLg,
                    theme.surfaceSticker,
                    theme.outline,
                    Stroke.strong,
                    Shadow.stickerLg + 6.dp * lift.value,
                ).clip(Radius.cardLg),
    )
}

// The panel's outline should only show at its rounded side, so the panel reaches past the window at the others.
private fun Modifier.bleed(
    start: Dp = 0.dp,
    top: Dp = 0.dp,
    end: Dp = 0.dp,
    bottom: Dp = 0.dp,
) = layout { measurable, constraints ->
    val across = start.roundToPx() + end.roundToPx()
    val down = top.roundToPx() + bottom.roundToPx()
    val placeable = measurable.measure(constraints.offset(across, down))
    layout(placeable.width - across, placeable.height - down) {
        placeable.placeRelative(-start.roundToPx(), -top.roundToPx())
    }
}

@Composable
private fun PointsBadge(
    points: Int,
    modifier: Modifier = Modifier,
) {
    val theme = AtlasTheme.colors
    val description = LocalResources.current.pointsText(points)
    val scope = rememberCoroutineScope()
    val spin = remember { Animatable(0f) }
    Box(
        modifier
            // Easter egg: a tap flips the badge around like a coin.
            .pointerInput(Unit) {
                detectTapGestures {
                    scope.launch {
                        spin.animateTo(
                            spin.targetValue + 360f,
                            spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow),
                        )
                    }
                }
            }
            // Before it turns, so that its place is the circle's.
            .clearAndSetSemantics { contentDescription = description }
            .graphicsLayer { rotationZ = 8f + spin.value }
            .size(Sizes.pointsBadge)
            .sticker(CircleShape, theme.highlight, theme.outline, Stroke.strong, Shadow.sticker),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(signed(points), style = AtlasTypography.numeralLg.copy(color = theme.onHighlight))
    }
}

// Switching the card language is the player's own action, so it animates. Compose scales it to zero when Android's
// animations are removed.
internal val LanguageChange: AnimatedContentTransitionScope<*>.() -> ContentTransform = {
    fadeIn(Motion.spec()) togetherWith fadeOut(Motion.spec()) using
        SizeTransform(clip = false) { _, _ -> Motion.spec() }
}

// A string in the card language, not the interface's: the labels follow the card they sit beside. AppCompatDelegate and
// LocaleManager would change the whole app's locale, which the card language must not. It only reads a resource, so the
// lint rule is for bundles with language splits, and the app ships as an APK.
@SuppressLint("AppBundleLocaleChanges")
@Composable
internal fun cardString(
    @StringRes id: Int,
    language: CardLanguage,
    vararg args: Any,
): String {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    // A preview renders in the locale its @Preview names and ignores any other, so it shows that locale's label.
    if (LocalInspectionMode.current) return stringResource(id, *args)
    return remember(context, configuration, language, args.toList()) {
        context
            .createConfigurationContext(
                Configuration(configuration).apply { setLocale(Locale.forLanguageTag(language.code)) },
            ).getString(id, *args)
    }
}

@PreviewLightDark
@Composable
internal fun CardDetailPreview() = AtlasTheme { CardDetailSample() }

@Composable
internal fun CardDetailSample(
    layout: ListDetailLayout = ListDetailLayout.Single,
    card: Card = SampleTrait,
    initialStoryExpanded: Boolean = false,
    scrolledBy: Dp = 0.dp,
) = BlankCardImages {
    CardDetailContent(
        card,
        tilt = -3f,
        onBack = {},
        layout = layout,
        initialStoryExpanded = initialStoryExpanded,
        reading = rememberPageReading(rememberScrollState(with(LocalDensity.current) { scrolledBy.roundToPx() })),
    )
}

private val SampleTrait =
    Trait(
        "blue",
        "classic",
        "",
        "Blue trait",
        "Flavor text goes here.",
        listOf(Effect(text = "Effect text goes here.")),
        null,
        -1,
        listOf(CardColor.Blue),
        true,
        emptyList(),
        listOf(TraitIcon.Action, TraitIcon.DropOfLife, TraitIcon.PlayWhen, TraitIcon.WorldsEnd),
    )

// The longest Classic card name in assets/doomlings/classic/cards.json, verbatim.
internal val LongNameTrait =
    Trait(
        "classic/traits/random-fertilization",
        "classic",
        "",
        "Random Fertilization",
        "Pick a number between 1 and 64 trillion.",
        listOf(Effect(text = "Value is equal to the size of your Gene Pool.")),
        null,
        null,
        listOf(CardColor.Green),
        false,
        emptyList(),
        listOf(TraitIcon.DropOfLife),
    )

@PreviewLightDark
@Composable
internal fun CardDetailScrolledPreview() = AtlasTheme { CardDetailSample(scrolledBy = 120.dp) }

@PreviewLightDark
@Composable
internal fun CardDetailLongNamePreview() = AtlasTheme { CardDetailSample(card = LongNameTrait) }

private const val WIDE = "spec:width=1280dp,height=800dp,dpi=240"

@Preview(name = "Light", device = WIDE)
@Preview(name = "Dark", device = WIDE, uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL)
private annotation class WidePreviewLightDark

// Regenerative Tissue as in assets/doomlings/classic/cards.json: a long name beside a badge.
private val RegenerativeTissue =
    Trait(
        "classic/traits/regenerative-tissue",
        "classic",
        "",
        "Regenerative Tissue",
        "How many fingers am I holding up? Wait, hold on, they're still growing back",
        listOf(
            Effect(
                text =
                    "Anytime you discard a trait from your trait pile,\n[small](including this one),[/small]\n" +
                        "draw 1. Play it immediately.\n[small](Unless restricted.)[/small]\n" +
                        "[small]Ignore actions ({action}).[/small]",
            ),
        ),
        null,
        0,
        listOf(CardColor.Blue),
        false,
        emptyList(),
        emptyList(),
    )

@WidePreviewLightDark
@Composable
internal fun LongNameWithPointsPreview() = AtlasTheme { CardDetailSample(card = RegenerativeTissue) }

private val Both = listOf(CardLanguage.English, CardLanguage.Portuguese)

@Composable
internal fun TranslatedTraitSample() =
    BlankCardImages {
        CardDetailContent(
            LongNameTrait,
            tilt = -3f,
            onBack = {},
            translations =
                CardTranslations(
                    mapOf(
                        CardLanguage.Portuguese to
                            mapOf(
                                LongNameTrait.id to
                                    CardText(
                                        "Fertilização Aleatória",
                                        listOf("O valor é igual ao tamanho do seu Gene Pool."),
                                        "Escolha um número entre 1 e 64 trilhões.",
                                    ),
                            ),
                    ),
                ),
            languages = Both,
            language = CardLanguage.Portuguese,
        )
    }

@PreviewLightDark
@Composable
internal fun TranslatedTraitDetailPreview() = AtlasTheme { TranslatedTraitSample() }

// AI Takeover as in assets/doomlings/classic/cards.json, with its Gene Pool and World's End.
private val AiTakeover =
    Catastrophe(
        "classic/catastrophes/ai-takeover",
        "classic",
        "",
        "AI Takeover",
        listOf(
            Effect(text = "Discard all but 1 card from your hand."),
            Effect(
                EffectKind.WorldsEnd,
                "Each colorless trait is now worth 2. Ignore all colorless trait effects.\n(Excluding dominants.)",
            ),
        ),
        -1,
    )

@PreviewLightDark
@Composable
internal fun TranslatedCatastropheDetailPreview() =
    AtlasTheme {
        val catastrophe = AiTakeover
        BlankCardImages {
            CardDetailContent(
                catastrophe,
                tilt = -3f,
                onBack = {},
                translations =
                    CardTranslations(
                        mapOf(
                            CardLanguage.Portuguese to
                                mapOf(
                                    catastrophe.id to
                                        CardText(
                                            "Domínio da IA",
                                            listOf(
                                                "Descarte todas as cartas da sua mão, menos 1.",
                                                "Cada trait incolor agora vale 2. " +
                                                    "Ignore todos os efeitos de traits incolores.\n(Exceto dominantes.)",
                                            ),
                                        ),
                                ),
                        ),
                    ),
                languages = Both,
                language = CardLanguage.Portuguese,
            )
        }
    }

@PreviewLightDark
@Composable
internal fun CatastropheDetailPreview() =
    AtlasTheme {
        BlankCardImages {
            CardDetailContent(
                AiTakeover,
                tilt = -3f,
                onBack = {},
            )
        }
    }

// Age of Dracula and Vampirism as in assets/doomlings/classic/cards.json, so Age of Dracula cites Vampirism.
@PreviewLightDark
@Composable
internal fun CitedCardDetailPreview() =
    AtlasTheme {
        BlankCardImages {
            CardDetailContent(
                Age(
                    "classic/ages/age-of-dracula",
                    "classic",
                    "",
                    "Age of Dracula",
                    listOf(
                        Effect(text = "Discard 1 random card from your hand."),
                        Effect(
                            text = "If Vampirism is in your trait pile, steal 1 random card from an opponent's hand.",
                        ),
                    ),
                ),
                tilt = -3f,
                onBack = {},
                library =
                    CardLibrary.decode(
                        """[{"id": "classic/traits/vampirism", "type": "trait", "set": "classic", "name": "Vampirism",
                        "flavor": null, "effects": [], "genePool": null, "points": 3, "colors": ["purple"], "dominant": true,
                        "subspecies": [], "icons": [], "image": ""}]""",
                    ),
            )
        }
    }

// Magic Beans as in assets/doomlings/imaginary-ends/cards.json: an Action with a small-type line holding a token.
private val MagicBeans =
    Trait(
        "imaginary-ends/traits/magic-beans",
        "imaginary-ends",
        "",
        "Magic Beans",
        "Who knows what these could grow into?",
        listOf(
            Effect(
                EffectKind.Action,
                "Draw 1. If its face value is 1, play it and repeat.\n[small]Ignore actions ({action}).[/small]",
            ),
        ),
        null,
        1,
        listOf(CardColor.Green),
        false,
        listOf("Glitterling"),
        listOf(TraitIcon.Action),
    )

@PreviewLightDark
@Composable
internal fun ActionSmallTokenDetailPreview() = AtlasTheme { CardDetailSample(card = MagicBeans) }

// Carnivore as in assets/doomlings/legends-of-enderas/cards.json, with its Dinoling token.
private val Carnivore =
    Trait(
        "legends-of-enderas/traits/carnivore",
        "legends-of-enderas",
        "",
        "Carnivore",
        "A healthy, balanced meal includes meat with two sides of meat.",
        listOf(
            Effect(
                EffectKind.Action,
                "Discard all Dinolings ({dinoling}) from your trait pile.\n[small](Excluding this one.)[/small]",
            ),
        ),
        null,
        6,
        listOf(CardColor.Green),
        false,
        listOf("Dinoling"),
        listOf(TraitIcon.Action),
    )

@PreviewLightDark
@Composable
internal fun SubspeciesTokenDetailPreview() = AtlasTheme { CardDetailSample(card = Carnivore) }

// Fish Collector as in assets/doomlings/castle-glass/cards.json: blue and purple, whose on-colors differ.
internal val FishCollector =
    Trait(
        "castle-glass/traits/fish-collector",
        "castle-glass",
        "",
        "Fish Collector",
        "I hope I can find the other boot.",
        listOf(Effect(EffectKind.Action, "Steal a face value 1 from up to two trait piles.")),
        null,
        0,
        listOf(CardColor.Blue, CardColor.Purple),
        false,
        emptyList(),
        listOf(TraitIcon.Action),
    )

@PreviewLightDark
@Composable
internal fun DualColorDetailPreview() = AtlasTheme { CardDetailSample(card = FishCollector) }

// Awesome! as in assets/doomlings/imaginary-ends/cards.json, one of the traits of all four colors.
private val Awesome =
    Trait(
        "imaginary-ends/traits/awesome",
        "imaginary-ends",
        "",
        "Awesome!",
        "Fear me! Tehee!",
        listOf(
            Effect(EffectKind.WorldsEnd, "Stabilize to 2."),
            Effect(text = "Add 2 face values in your hand to your score.\n(Max +17)"),
        ),
        null,
        1,
        listOf(CardColor.Blue, CardColor.Green, CardColor.Purple, CardColor.Red),
        true,
        listOf("Glitterling"),
        listOf(TraitIcon.DropOfLife, TraitIcon.WorldsEnd),
    )

@PreviewLightDark
@Composable
internal fun FourColorDetailPreview() = AtlasTheme { CardDetailSample(card = Awesome) }

@PreviewLightDark
@Composable
internal fun FourColorScrolledPreview() = AtlasTheme { CardDetailSample(card = Awesome, scrolledBy = 120.dp) }

// Eloquence as in assets/doomlings/classic/cards.json: a trait prints its World's End in the normal text color.
private val Eloquence =
    Trait(
        "classic/traits/eloquence",
        "classic",
        "",
        "Eloquence",
        "Say the right thing, then stop talking.",
        listOf(Effect(EffectKind.WorldsEnd, "Play another trait. Ignore its action ({action}).")),
        null,
        1,
        emptyList(),
        false,
        emptyList(),
        listOf(TraitIcon.WorldsEnd),
    )

@PreviewLightDark
@Composable
internal fun TraitWorldsEndDetailPreview() = AtlasTheme { CardDetailSample(card = Eloquence) }

// The cards below are as in assets/doomlings/<set>/cards.json.
private val BlueGenePool = GenePool("classic/gene-pools/blue", "classic", "")

private val ArmoredMelon =
    MeaningOfLife(
        "upgrade/meaning-of-life/the-armored-melon",
        "upgrade",
        "",
        "The Armored Melon",
        listOf(Effect(text = "+3 if you have 3-5 cards in hand.\n+6 if you have 6 or more.")),
        null,
    )

// Ardent Grip as in assets/doomlings/legends-of-enderas/cards.json.
internal val ArdentGrip =
    Treasure(
        "legends-of-enderas/treasures/ardent-grip",
        "legends-of-enderas",
        "",
        "Ardent Grip",
        listOf(Effect(EffectKind.Rush, "Set your Gene Pool to 5."), Effect(EffectKind.Rush, "Draw 1.")),
        listOf(
            "My palm was sweating before the glove was even on. I tested its power, conjuring gems & bricks " +
                "of gold. With every jewel summoned, the glove got hotter, but I ignored the pain in pursuit of " +
                "fortune.",
            "\"I'll be rich and they'll look like fools!\" I thought.",
            "When I could summon no more, I removed the glove. A mound of black soot poured out from inside." +
                " I was mortified to discover there was nothing past my wrist.",
            "I paused, considered my options, then placed the glove over my other hand.",
        ),
    )

private val Bon =
    Merchant(
        "imaginary-ends/merchants/bon",
        "imaginary-ends",
        "",
        "Bon",
        listOf(Effect(EffectKind.Bargain, "Trash 1 trinket, then gain 1 trinket.\nYou may repeat once.")),
        "Along this desert road you've seen many mounds of dirt. Bon sits with her wares next to a freshly dug hole. " +
            "Smiling, she says, \"I've got an offer for you.\"",
    )

@PreviewLightDark
@Composable
internal fun BirthOfLifeDetailPreview() = AtlasTheme { CardDetailSample(card = TheBirthOfLife) }

@PreviewLightDark
@Composable
internal fun GenePoolDetailPreview() = AtlasTheme { CardDetailSample(card = BlueGenePool) }

@PreviewLightDark
@Composable
internal fun MeaningOfLifeDetailPreview() = AtlasTheme { CardDetailSample(card = ArmoredMelon) }

@PreviewLightDark
@Composable
internal fun TreasureDetailPreview() = AtlasTheme { CardDetailSample(card = ArdentGrip) }

@PreviewLightDark
@Composable
internal fun TreasureStoryExpandedDetailPreview() =
    AtlasTheme { CardDetailSample(card = ArdentGrip, initialStoryExpanded = true) }

// Scrolled as far as it goes, in a window it doesn't fit.
@PreviewLightDark
@Composable
internal fun CardDetailEndPreview() = AtlasTheme { CardDetailSample(card = LongNameTrait, scrolledBy = 4000.dp) }

// Past its panel, which only a long card scrolls.
@PreviewLightDark
@Composable
internal fun CardDetailPastPanelPreview() =
    AtlasTheme { CardDetailSample(card = ArdentGrip, initialStoryExpanded = true, scrolledBy = 440.dp) }

@PreviewLightDark
@Composable
internal fun TrinketDetailPreview() = AtlasTheme { CardDetailSample(card = AnxietyElixir) }

@PreviewLightDark
@Composable
internal fun MerchantDetailPreview() = AtlasTheme { CardDetailSample(card = Bon) }
