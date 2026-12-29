package dev.nycocado.atlas.scoring

import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import dev.nycocado.atlas.R
import dev.nycocado.atlas.ui.component.AddPlayerToken
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.PlayerToken
import dev.nycocado.atlas.ui.component.TokenSize
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.PlayerCard
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.Stroke
import dev.nycocado.atlas.ui.theme.evenInLargeText
import dev.nycocado.atlas.ui.theme.sticker
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle

// How far a seat is around the table, in turns clockwise from the bottom, and how much of its token shows.
@Stable
private class Seat(
    turn: Float,
    presence: Float,
) {
    val turn = Animatable(turn)
    val presence = Animatable(presence)

    // From 0, where a finger let go of the token, to 1, on the seat.
    val back = Animatable(1f)

    // Where the finger last had it.
    var letGoAt = Offset.Zero

    // By the shorter way around: the first and the last are beside each other.
    suspend fun moveTo(end: Float) = turn.animateTo(end + (turn.value - end).roundToInt(), Motion.spec())
}

// Someone at the table, or the free seat with no entry. The key is the player's id.
private data class Sitter(
    val key: Int,
    val entry: PlayerEntry?,
)

// What waits for a seat to be chosen.
internal const val FADED = 0.38f

// Ids start at 0.
private const val FREE_SEAT = -1

// Who sits at the table, and who just left and is still fading out where they sat: nothing in Compose keeps a child that
// left a custom layout.
private class Seating(
    private var sitters: List<Sitter>,
) {
    val leaving = mutableStateListOf<Sitter>()

    // Where an index sat before the last change: a player who arrives grows in where the free seat was.
    var seatsBefore = sitters.size
        private set

    fun isNew(sitter: Sitter) = sitter.key !in before

    private var before = sitters.map { it.key }

    fun seat(now: List<Sitter>) {
        val keys = now.map { it.key }
        before = sitters.map { it.key }
        if (keys != before) {
            seatsBefore = sitters.size
            leaving.removeAll { it.key in keys }
            leaving.addAll(sitters.filter { it.key !in keys })
        }
        sitters = now
    }
}

// Its least size, and the most it grows to on a wide window.
private val TableSize = 116.dp
private val GrownTableSize = 150.dp

// The room for words inside the table at its least size: its circle is that tall at that width.
private val WordsWidth = 86.dp
private val WordsHeight = 70.dp

// Between the table's edge and the tokens above and below it.
private val TableGap = 14.dp

// The farthest the seats spread to the sides, and the least room they keep to the screen's edge.
private val MaxSpread = 120.dp
private val EdgeRoom = TokenSize.match / 2

// The same around the table at its most.
private val GrownSpread = 160.dp
private val GrownEdgeRoom = 44.dp

// A token with its name, and how tall it gets at 100%, with the name on two lines.
private val TokenWidth = TokenSize.match + Space.s4
private val TallToken = 114.dp

// With its name on one line.
private val Token = 100.dp

// How much the table grows in this height, from 0 to 1. It is always what 6 players take, so that it doesn't change as they
// come and go. Large text leaves it as it is.
internal fun Density.tableGrowth(height: Int): Float {
    if (fontScale > 1f) return 0f
    val least = TableSize + (TableGap + Token) * 2
    return ((height.toDp() - least) / (GrownTableSize - TableSize)).coerceIn(0f, 1f)
}

// The players around the table seen from above, as they sit: the first at the bottom, by whoever holds the phone, and
// each next one to the left of the one before, clockwise. The free seat, which adds a player, always comes last.
@Composable
internal fun PlayerTable(
    players: List<PlayerEntry>,
    // The player whose sheet is open.
    editing: Int?,
    onPlayer: (id: Int) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    // From tableGrowth, read as the table is measured.
    growth: () -> Float = { 0f },
    seats: SeatChange = remember { SeatChange() },
    // Whether a player held by a finger may be lifted now.
    canLift: () -> Boolean = { true },
    onMove: (id: Int, seat: Int) -> Unit = { _, _ -> },
    // In whose overlay a held player goes, in front of all of the page. Without one, only in front of the other players.
    page: SharedTransitionScope? = null,
) {
    val words =
        stringResource(
            when {
                players.isEmpty() -> R.string.start_with_anyone
                seats.held != null -> R.string.drop_on_new_seat
                seats.choosing != null -> R.string.tap_new_seat
                else -> R.string.next_to_the_left
            },
        )
    // What else it may say with these players has a say in where the words go and in their room: nothing moves as they change.
    val others =
        if (seatsMatter(players.size)) {
            listOf(
                R.string.next_to_the_left,
                R.string.tap_new_seat,
                R.string.drop_on_new_seat,
            ).map { stringResource(it) }
        } else {
            emptyList()
        }
    val inside = (others + words).all { fitsInTheTable(it) }
    Column(modifier.fillMaxWidth()) {
        if (!inside) {
            Box(Modifier.fillMaxWidth().padding(bottom = Space.s3), Alignment.Center) {
                others.forEach { Words(it, Modifier.onlyItsRoom()) }
                Words(words, Modifier.fillMaxWidth())
            }
        }
        Seats(players, editing, onPlayer, onAdd, growth, seats, canLift, onMove, page) { count ->
            if (inside) {
                Words(
                    words,
                    Modifier.fillMaxWidth(WordsWidth / TableSize).semantics {
                        traversalIndex =
                            wordsOrder(count)
                    },
                )
            }
        }
    }
}

// Takes the room it would, with nothing there.
internal fun Modifier.onlyItsRoom() =
    clearAndSetSemantics {}.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {}
    }

private val WordsStyle = AtlasTypography.bodySm.copy(fontWeight = FontWeight.SemiBold, lineHeight = 17.sp)

@Composable
private fun Words(
    text: String,
    modifier: Modifier,
) = BasicText(
    text,
    modifier,
    style = WordsStyle.copy(color = AtlasTheme.colors.onSurface, textAlign = TextAlign.Center).evenInLargeText(),
)

// Large text doesn't: the words go above the table then.
@Composable
private fun fitsInTheTable(words: String): Boolean {
    val measurer = rememberTextMeasurer()
    return with(LocalDensity.current) {
        val width = WordsWidth.roundToPx()
        val measured = measurer.measure(words, WordsStyle, constraints = Constraints(maxWidth = width))
        measured.multiParagraph.minIntrinsicWidth <= width && measured.size.height <= WordsHeight.roundToPx()
    }
}

@Composable
private fun Seats(
    players: List<PlayerEntry>,
    editing: Int?,
    onPlayer: (id: Int) -> Unit,
    onAdd: () -> Unit,
    growth: () -> Float,
    seats: SeatChange,
    canLift: () -> Boolean,
    onMove: (id: Int, seat: Int) -> Unit,
    page: SharedTransitionScope?,
    // With how many seats are around them.
    words: @Composable (count: Int) -> Unit,
) {
    val sitters =
        players.map { Sitter(it.player.id, it) } +
            if (players.size < MAX_PLAYERS) listOf(Sitter(FREE_SEAT, null)) else emptyList()
    val count = sitters.size
    val seating = remember { Seating(sitters) }
    seating.seat(sitters)
    val everyone = sitters + seating.leaving
    val held = seats.held
    // Under a finger, the others already make room for the player it holds. The seats of the list don't change until it lets go.
    val from = players.indexOfFirst { it.player.id == held }
    val ids = players.map { it.player.id }
    val order = (seats.over?.let { ids.withSeatTaken(from, it) } ?: ids) + FREE_SEAT
    val places =
        everyone.mapIndexed { i, sitter ->
            key(sitter.key) {
                val here = i < count
                val place = order.indexOf(sitter.key)
                val seat =
                    remember {
                        if (seating.isNew(sitter)) {
                            Seat(i.toFloat() / seating.seatsBefore, 0f)
                        } else {
                            Seat(place.toFloat() / count, 1f)
                        }
                    }
                if (here) {
                    LaunchedEffect(place, count) {
                        val turn = place.toFloat() / count
                        // Out of sight, for the token to go straight there once the finger lets go.
                        if (seats.held == sitter.key) seat.turn.snapTo(turn) else seat.moveTo(turn)
                    }
                    val isHeld = held == sitter.key
                    LaunchedEffect(isHeld) {
                        if (isHeld) seat.back.snapTo(0f) else seat.back.animateTo(1f, Motion.spec())
                    }
                }
                LaunchedEffect(here) {
                    seat.presence.animateTo(if (here) 1f else 0f, Motion.spec())
                    if (!here) seating.leaving.removeAll { it.key == sitter.key }
                }
                seat
            }
        }
    // Between two counts while the seats move: the table goes straight from its shape for one to its shape for the other.
    val shape by animateFloatAsState(count.toFloat(), Motion.spec())
    val mayLift by rememberUpdatedState(canLift)
    val seated by rememberUpdatedState(players)
    val move by rememberUpdatedState(onMove)
    val haptics = LocalHapticFeedback.current
    val gesture =
        if (seatsMatter(players.size)) {
            Modifier.pointerInput(seats, haptics) {
                liftPlayers(
                    seats,
                    onLift = { seat, at ->
                        val player = seated.getOrNull(seat)?.player
                        val lifts = player != null && mayLift()
                        if (lifts) {
                            seats.lift(player.id, seat, at, viewConfiguration.touchSlop)
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        lifts
                    },
                    onDrop = {
                        val id = seats.held
                        val seat = seats.over
                        if (id != null && seat != null && seat in seated.indices) move(id, seat)
                    },
                )
            }
        } else {
            Modifier
        }
    Layout(
        {
            Table({ shape }) { words(count) }
            LandingSeat()
            everyone.forEachIndexed { i, sitter ->
                key(sitter.key) {
                    val here = i < count
                    val seat = places[i]
                    val isHeld = held == sitter.key
                    Box(
                        Modifier
                            // The held player, until they are in their seat.
                            .over(page) { if (isHeld) 1f else ((1 - seat.back.value) / LANDING).coerceAtMost(1f) }
                            .graphicsLayer {
                                alpha = seat.presence.value
                                val scale = if (here) lerp(0.6f, 1f, seat.presence.value) else 1f
                                scaleX = scale
                                scaleY = scale
                            }.then(if (here) Modifier else Modifier.clearAndSetSemantics {}),
                    ) {
                        val reading = Modifier.semantics { traversalIndex = readingOrder(i, count) }
                        val entry = sitter.entry
                        if (entry == null) {
                            AddPlayerToken(
                                stringResource(R.string.add_player_label),
                                stringResource(R.string.add_player),
                                onAdd.takeIf { here && held == null && seats.choosing == null },
                                reading.alpha(if (held != null || seats.choosing != null) FADED else 1f),
                            )
                        } else {
                            val next = if (here && players.size > 1) players[(i + 1) % players.size] else null
                            val chooser = players.find { it.player.id == seats.choosing }?.player
                            val isChooser = chooser?.id == sitter.key
                            val lift by animateFloatAsState(if (isHeld) 1f else 0f, Motion.spec())
                            PlayerToken(
                                entry.player.name,
                                entry.player.genePool,
                                entry.genePool?.image,
                                when {
                                    isChooser -> {
                                        "${entry.player.name}, ${stringResource(R.string.changing_seat)}"
                                    }

                                    chooser != null -> {
                                        entry.spoken()
                                    }

                                    else -> {
                                        entry.spoken(
                                            next?.let { stringResource(R.string.player_to_the_left, it.player.name) },
                                        )
                                    }
                                },
                                reading,
                                editing = editing == sitter.key || isChooser,
                                onClick = if (here) ({ onPlayer(sitter.key) }) else null,
                                onClickLabel =
                                    when {
                                        isChooser -> stringResource(R.string.cancel)
                                        chooser != null -> stringResource(R.string.seat_here, chooser.name)
                                        else -> stringResource(R.string.edit_player)
                                    },
                                lift = { lift },
                            )
                        }
                    }
                }
            }
        },
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { seats.tableAt(it.positionInRoot()) }
            .then(gesture)
            .semantics { isTraversalGroup = true },
    ) { measurables, constraints ->
        val grown = growth()
        val tableSize = lerp(TableSize, GrownTableSize, grown).roundToPx()
        val table = measurables.first().measure(Constraints.fixed(tableSize, tableSize))
        val landing = measurables[1].measure(Constraints())
        val tokens = measurables.drop(2).map { it.measure(Constraints()) }
        val token = tokens.maxOf { it.height }
        val centerX = constraints.maxWidth / 2f
        // An ellipse: as far to the sides as the screen lets it, and up and down as the tallest token needs,
        // so that names on two lines of large text stay clear of the token below and of the table.
        val across =
            minOf(
                lerp(MaxSpread, GrownSpread, grown).toPx(),
                centerX - lerp(EdgeRoom, GrownEdgeRoom, grown).toPx(),
            )
        val clear = table.width / 2f + Space.s1.toPx()

        fun shapeFor(count: Int): TableShape {
            val beside = table.height / 2f + TableGap.toPx() + token / 2f
            // With every seat taken, two tokens share each side, one above the other.
            val down = if (count == MAX_PLAYERS) maxOf(beside, token + TableGap.toPx()) else beside
            val angles = (0 until count).map { turn(it.toFloat() / count) }
            // Large text only. At 100% the table keeps its shape, though on the upper seats of a narrow phone a name as
            // wide as its token can end a little over the table's edge.
            val lift =
                if (token <= TallToken.toPx()) {
                    0f
                } else {
                    angles.maxOf { liftAt(it, across, TokenWidth.toPx() / 2, token, clear, down) }
                }
            val up = down + lift
            return TableShape(maxOf(table.height / 2f, up * angles.maxOf { -cos(it) } + token / 2f), up, down)
        }
        val before = shapeFor(floor(shape).toInt())
        val after = shapeFor(ceil(shape).toInt())
        val share = shape - floor(shape)
        val centerY = lerp(before.centerY, after.centerY, share)
        val up = lerp(before.up, after.up, share)
        val down = lerp(before.down, after.down, share)
        layout(constraints.maxWidth, (centerY + down + token / 2f).roundToInt()) {
            // Never mirrored: clockwise is clockwise in every language.
            table.place((centerX - table.width / 2f).roundToInt(), (centerY - table.height / 2f).roundToInt())

            // The top left corner of a token at an angle.
            fun corner(
                turn: Float,
                width: Int,
            ): Offset {
                val angle = turn(turn)
                val away = if (cos(angle) < 0) up else down
                return Offset(centerX - across * sin(angle) - width / 2f, centerY + away * cos(angle) - token / 2f)
            }
            seats.seats =
                players.indices.map { i ->
                    val width = tokens[i].width
                    Rect(corner(i.toFloat() / count, width), Size(width.toFloat(), token.toFloat()))
                }
            if (from >= 0) {
                val seat = corner((seats.over?.takeIf { it < players.size } ?: from).toFloat() / count, landing.width)
                landing.place(seat.round())
            }
            tokens.forEachIndexed { i, it ->
                val seat = places[i]
                // A seat on its way around can be higher than the height animating beside it: never over the title.
                val rest = corner(seat.turn.value, it.width).run { copy(y = y.coerceAtLeast(0f)) }
                val at =
                    if (i == from) {
                        // Read here, the table's place has the players placed again as it changes.
                        val table = coordinates?.positionInRoot()
                        (if (table != null) seats.heldAt(table) else seats.heldAt).also { seat.letGoAt = it }
                    } else {
                        lerp(seat.letGoAt, rest, seat.back.value)
                    }
                val inFront =
                    when {
                        i == from || seat.back.value < 1f -> 2f
                        everyone[i].key == seats.moved && seat.turn.isRunning -> 1f
                        else -> 0f
                    }
                it.place(at.round(), zIndex = inFront)
            }
        }
    }
}

// The last part of the way back, in which the button comes over a player whose seat is partly behind it.
private const val LANDING = 0.1f

// In front of all of the page at 1 and in place at 0. In between it is in both, and the one in front fades: only what covers
// the one in place, as the button does, is seen to change.
@Composable
private fun Modifier.over(
    page: SharedTransitionScope?,
    inFront: () -> Float,
): Modifier {
    if (page == null) return this
    val inPlace = rememberGraphicsLayer()
    val lands = { inFront() > 0f && inFront() < 1f }
    return drawWithContent {
        drawContent()
        if (lands()) drawLayer(inPlace)
    }.then(with(page) { Modifier.renderInSharedTransitionScopeOverlay(renderInOverlay = { inFront() > 0f }) })
        .graphicsLayer { alpha = if (lands()) inFront() else 1f }
        .drawWithContent {
            if (lands()) {
                inPlace.record { this@drawWithContent.drawContent() }
                drawLayer(inPlace)
            } else {
                drawContent()
            }
        }
}

// Where a player held by a finger would sit.
@Composable
private fun LandingSeat() {
    val theme = AtlasTheme.colors
    Box(Modifier.size(TokenSize.match).sticker(CircleShape, theme.highlight, theme.outline))
}

// Where the table's middle is, and how far from it a seat goes at the top and at the bottom.
private class TableShape(
    val centerY: Float,
    val up: Float,
    val down: Float,
)

// How much farther up than down the seats above the table go, for the name of one that rests at an angle from the bottom to
// end over the table's edge, clear of it.
internal fun liftAt(
    angle: Float,
    across: Float,
    halfName: Float,
    token: Int,
    clear: Float,
    down: Float,
): Float {
    val above = -cos(angle)
    if (above < BESIDE) return 0f
    val beyond = (across * abs(sin(angle)) - halfName).coerceIn(0f, clear)
    val height = token / 2f + sqrt(clear * clear - beyond * beyond)
    return (height / above - down).coerceAtLeast(0f)
}

// A seat this little above the table's middle is beside it: a quarter of the way around isn't exactly 0 in a Float.
private const val BESIDE = 0.01f

private fun turn(turns: Float) = turns * 2 * PI.toFloat()

// The table, with an arrowhead on its edge halfway between each seat and the next one, back to the first. Between two counts
// of seats they slide along the edge, and the last one comes or goes.
@Composable
private fun Table(
    seats: () -> Float,
    content: @Composable () -> Unit,
) {
    val theme = AtlasTheme.colors
    Box(
        Modifier.drawBehind {
            val stroke = Stroke.sticker.toPx()
            val radius = (size.minDimension - stroke) / 2
            drawCircle(theme.surfaceSunk, radius)
            drawCircle(theme.outline, radius, style = StrokeStyle(stroke))
            val count = seats()
            // A seat alone has no next one.
            repeat(ceil(count).toInt()) { i ->
                val color = theme.onSurface.copy(alpha = minOf(count - i, count - 1).coerceIn(0f, 1f))
                rotate((i + 0.5f) / count * 360) { arrowhead(center + Offset(0f, radius), color) }
            }
        },
        Alignment.Center,
    ) { content() }
}

// TalkBack reads the table from top to bottom, and from left to right at the same height: around it, those below the
// window would come before the ones in sight, and be skipped. A seat is as high as it is far from the first, at the
// bottom, by the shorter way around, and the seats of the first half are at the left.
private fun readingOrder(
    seat: Int,
    count: Int,
): Float {
    val height = minOf(seat, count - seat)
    val right = seat > count - seat
    return -height + if (right) 0.2f else 0f
}

// The words inside the table are at half the height of the seat across from the first, between those beside the table.
private fun wordsOrder(count: Int) = -count / 4f + 0.1f

// Pointing left, which is clockwise at the bottom of the table.
private fun DrawScope.arrowhead(
    at: Offset,
    color: Color,
) {
    val tip = at + Offset(-3.5.dp.toPx(), 0f)
    listOf(-7, 7).forEach {
        drawLine(color, at + Offset(4.5.dp.toPx(), it.dp.toPx()), tip, 3.5.dp.toPx(), StrokeCap.Round)
    }
}

@PreviewLightDark
@Composable
internal fun PlayerTablePreview() =
    AtlasTheme {
        BlankCardImages {
            Column(Modifier.background(AtlasTheme.colors.surface).padding(Space.s4)) {
                listOf(0, 6).forEach {
                    PlayerTable(SixPlayers.take(it), editing = 1, {}, {}, Modifier.padding(bottom = Space.s5))
                }
            }
        }
    }

// Whose seat is being chosen, and whom a finger holds over another's seat.
@PreviewLightDark
@Composable
internal fun PlayerTableChangingSeatPreview() =
    AtlasTheme {
        BlankCardImages {
            val held =
                with(LocalDensity.current) { SeatChange.holding(FIFTH, over = 1, Offset(12.dp.toPx(), 233.dp.toPx())) }
            Column(Modifier.background(AtlasTheme.colors.surface).padding(horizontal = Space.s5, vertical = Space.s4)) {
                listOf(SeatChange(FIFTH), held).forEach {
                    PlayerTable(
                        SixPlayers.take(5),
                        editing = null,
                        {},
                        {},
                        Modifier.padding(bottom = Space.s5),
                        seats = it,
                    )
                }
            }
        }
    }

// The id of the last of five in the samples.
internal const val FIFTH = 4

// A name on two lines, and one that only breaks with a hyphen, at every kind of seat.
@PreviewLightDark
@Composable
internal fun PlayerTableLongNamesPreview() =
    AtlasTheme {
        BlankCardImages {
            val long = SixPlayers.mapIndexed { i, it -> it.copy(player = it.player.copy(name = LongNames[i % 2])) }
            Column(Modifier.background(AtlasTheme.colors.surface).padding(horizontal = Space.s5, vertical = Space.s4)) {
                listOf(6, 4, 2).forEach {
                    PlayerTable(long.take(it), editing = null, {}, {}, Modifier.padding(bottom = Space.s5))
                }
            }
        }
    }

// The free seat and the first player's neighbor right beside the table.
@PreviewLightDark
@Composable
internal fun PlayerTableThreePlayersPreview() =
    AtlasTheme {
        BlankCardImages {
            Box(Modifier.background(AtlasTheme.colors.surface).padding(horizontal = Space.s5, vertical = Space.s4)) {
                PlayerTable(SixPlayers.take(3), editing = null, {}, {})
            }
        }
    }

private val LongNames = listOf("Maria Antonieta", "Maximilianenrique")

internal val SixPlayers =
    SamplePlayers +
        listOf("Davi" to PlayerCard.Black, "Fernanda" to PlayerCard.Rainbow).mapIndexed { i, (name, card) ->
            PlayerEntry(
                SavedPlayer(SamplePlayers.size + i, name, "classic/gene-pools/${card.key}"),
                sampleGenePool(card),
            )
        }
