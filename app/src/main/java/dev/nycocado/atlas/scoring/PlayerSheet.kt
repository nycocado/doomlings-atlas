package dev.nycocado.atlas.scoring

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.offset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.GenePool
import dev.nycocado.atlas.ui.component.AtlasSheet
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.GenePoolChoice
import dev.nycocado.atlas.ui.component.SheetHandle
import dev.nycocado.atlas.ui.component.takesFirstFocus
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.PlayerCard
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.evenInLargeText
import dev.nycocado.atlas.ui.theme.sticker
import kotlinx.coroutines.launch

// A player's name and Gene Pool card, in a sheet styled as the compendium's set filter.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerSheet(
    // null for a new player.
    player: SavedPlayer?,
    genePools: List<GenePool>,
    // The other players' cards, card id to the player's name.
    taken: Map<String, String>,
    onSave: (name: String, genePool: String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
    // Saves too, and has the table ask for the player's new seat; null where seats don't matter.
    onChangeSeat: ((name: String, genePool: String) -> Unit)? = null,
) {
    val theme = AtlasTheme.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // The sheet slides away before it leaves, and its buttons still answer a keyboard or TalkBack meanwhile: only the
    // first press counts, and once, also when the sheet is dismissed meanwhile.
    var pressed by remember { mutableStateOf<(() -> Unit)?>(null) }
    var done by remember { mutableStateOf(false) }
    val finish = {
        if (!done) {
            done = true
            (pressed ?: onDismiss)()
        }
    }
    val close: (() -> Unit) -> Unit = { then ->
        if (pressed == null) {
            pressed = then
            scope.launch { state.hide() }.invokeOnCompletion { finish() }
        }
    }
    // Pressed right before Android stops the app: the sheet may not have started to move.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (pressed != null) finish() }
    AtlasSheet(finish, stringResource(R.string.cancel), state) {
        PlayerForm(
            player,
            genePools,
            taken,
            onSave = { name, pool -> close { onSave(name, pool) } },
            onRemove = { close(onRemove) },
            onChangeSeat = onChangeSeat?.let { { name, pool -> close { it(name, pool) } } },
            onHandle = { close(onDismiss) },
        )
    }
}

@Composable
internal fun PlayerForm(
    player: SavedPlayer?,
    genePools: List<GenePool>,
    taken: Map<String, String>,
    onSave: (name: String, genePool: String) -> Unit,
    onRemove: () -> Unit,
    onChangeSeat: ((name: String, genePool: String) -> Unit)? = null,
    // A tap on the end of the sheet's handle, where the page is over it.
    onHandle: () -> Unit = {},
) {
    val theme = AtlasTheme.colors
    val name = rememberTextFieldState(player?.name.orEmpty())
    var pool by rememberSaveable { mutableStateOf(player?.genePool) }
    val chosen = pool?.takeIf { it !in taken }
    val valid = name.text.isNotBlank() && chosen != null

    fun submit(save: (name: String, genePool: String) -> Unit) = chosen?.let { save(name.text.trim().toString(), it) }
    val reach = if (onChangeSeat != null) TitleLinkReach else 0.dp
    val handle by rememberUpdatedState(onHandle)
    Column(
        Modifier
            .overTheHandle(reach)
            .takesFirstFocus()
            .fillMaxWidth()
            .imePadding()
            // Outside the scroll, which would take the handle's end away with the page.
            .pointerInput(reach) { detectTapGestures { if (it.y < reach.toPx()) handle() } }
            .verticalScroll(rememberScrollState())
            .padding(start = Space.s5, end = Space.s5, top = reach, bottom = Space.s6),
    ) {
        SectionTitle(
            stringResource(if (player == null) R.string.new_player else R.string.edit_player),
            Modifier.padding(bottom = Space.s3),
            link = onChangeSeat?.let { { TitleLink(stringResource(R.string.change_seat), { submit(it) }, valid) } },
        )
        NameField(name, focus = player == null)
        SectionTitle(
            stringResource(R.string.type_gene_pool),
            Modifier.padding(top = Space.s6, bottom = Space.s4),
            hint = stringResource(R.string.gene_pool_hint),
            small = true,
        )
        genePools.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = Space.s3)) {
                row.forEach { card ->
                    val playerCard = PlayerCard.of(card.id) ?: return@forEach
                    val owner = taken[card.id]
                    val label = stringResource(playerCard.label)
                    Box(Modifier.weight(1f), Alignment.Center) {
                        GenePoolChoice(
                            card.id,
                            card.image,
                            stringResource(playerCard.shortName),
                            owner?.let { stringResource(R.string.gene_pool_taken, label, it) } ?: label,
                            pool == card.id,
                            { pool = card.id },
                            owner = owner,
                        )
                    }
                }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
        ForwardButton(
            stringResource(if (player == null) R.string.add else R.string.save),
            { submit(onSave) },
            Modifier.padding(top = Space.s2),
            icon = R.drawable.ic_check,
            enabled = valid,
        )
        if (player != null) {
            BasicText(
                stringResource(R.string.remove_player, player.name),
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(start = Space.s3, top = Space.s2, end = Space.s3)
                    .heightIn(min = Sizes.touchTarget)
                    .clickable(null, FocusRing.AroundText, role = Role.Button, onClick = onRemove)
                    .padding(vertical = Space.s3),
                style =
                    AtlasTypography.labelLg
                        .copy(
                            color = theme.error,
                            textAlign = TextAlign.Center,
                            textDecoration = TextDecoration.Underline,
                        ).evenInLargeText(),
            )
        }
    }
}

// Starts this much higher, over the empty end of the sheet's handle: the page's scroll cuts off what is above it, for a finger
// too, and the link on the title's line reaches there.
private fun Modifier.overTheHandle(by: Dp) =
    layout { measurable, constraints ->
        val over = by.roundToPx()
        val placeable = measurable.measure(constraints.offset(vertical = over))
        layout(placeable.width, placeable.height - over) { placeable.place(0, -over) }
    }

// The name, in a pill with its label inside, before the text.
@Composable
private fun NameField(
    name: TextFieldState,
    // A new player starts typing their name; editing one starts from what is there.
    focus: Boolean,
) {
    val theme = AtlasTheme.colors
    val label = stringResource(R.string.player_name)
    val focusRequester = remember { FocusRequester() }
    // Once, when the sheet opens: a rotation keeps the text and the cursor, and closes the keyboard.
    var focused by rememberSaveable { mutableStateOf(!focus) }
    LaunchedEffect(Unit) {
        if (!focused) focusRequester.requestFocus()
        focused = true
    }
    BasicTextField(
        name,
        Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .semantics { contentDescription = label },
        textStyle = AtlasTypography.bodyLg.copy(color = theme.onSurface),
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions =
            KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        cursorBrush = SolidColor(theme.onSurface),
        // The pill and its label are the field's own, so a tap anywhere on them starts typing.
        decorator = { field ->
            Row(
                Modifier
                    .heightIn(min = 56.dp)
                    .sticker(CircleShape, theme.surfaceSticker, theme.outline)
                    .padding(horizontal = Space.s5),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s3),
            ) {
                BasicText(
                    label.uppercase(),
                    // The field's description already says it.
                    Modifier.clearAndSetSemantics {},
                    style = AtlasTypography.labelSm.copy(color = theme.onSurfaceVariant, letterSpacing = 0.08.em),
                )
                Box(Modifier.weight(1f)) { field() }
            }
        },
    )
}

private val SheetPools = PlayerCard.entries.map(::sampleGenePool)

@PreviewLightDark
@Composable
internal fun PlayerFormEditPreview() = PlayerFormEditSample("Bruno")

@PreviewLightDark
@Composable
internal fun PlayerFormLongNamePreview() = PlayerFormEditSample("Maximiliana Fernandes")

@Composable
private fun PlayerFormEditSample(name: String) =
    AtlasTheme {
        BlankCardImages {
            Column(Modifier.background(AtlasTheme.colors.surface)) {
                SheetHandle(stringResource(R.string.cancel))
                PlayerForm(
                    SavedPlayer(1, name, "classic/gene-pools/orange"),
                    SheetPools,
                    mapOf("classic/gene-pools/blue" to "Ana", "classic/gene-pools/pink" to "Carla"),
                    { _, _ -> },
                    {},
                    { _, _ -> },
                )
            }
        }
    }

@PreviewLightDark
@Composable
internal fun PlayerFormNewPreview() =
    AtlasTheme {
        BlankCardImages {
            Column(Modifier.background(AtlasTheme.colors.surface)) {
                SheetHandle(stringResource(R.string.cancel))
                PlayerForm(null, SheetPools, mapOf("classic/gene-pools/blue" to "Ana"), { _, _ -> }, {})
            }
        }
    }
