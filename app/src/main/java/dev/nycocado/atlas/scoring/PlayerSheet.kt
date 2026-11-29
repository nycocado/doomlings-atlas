package dev.nycocado.atlas.scoring

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.GenePool
import dev.nycocado.atlas.ui.component.GenePoolChoice
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.PlayerCard
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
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
) {
    val theme = AtlasTheme.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // The sheet slides away before it leaves.
    val close: (() -> Unit) -> Unit = { then ->
        scope.launch { state.hide() }.invokeOnCompletion { then() }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        shape = Radius.lg.copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize),
        containerColor = theme.surface,
        contentColor = theme.onSurface,
        scrimColor = theme.inverseSurface.copy(alpha = 0.5f),
        dragHandle = { SheetHandle() },
    ) {
        PlayerForm(
            player,
            genePools,
            taken,
            onSave = { name, pool -> close { onSave(name, pool) } },
            onRemove = { close(onRemove) },
        )
    }
}

@Composable
private fun SheetHandle() {
    val label = stringResource(R.string.cancel)
    // The sheet makes its handle slot a clickable that dismisses, and takes its label from what the slot holds.
    Box(
        Modifier.fillMaxWidth().padding(vertical = Space.s3).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(width = 36.dp, height = 4.dp).background(AtlasTheme.colors.outline, CircleShape))
    }
}

@Composable
internal fun PlayerForm(
    player: SavedPlayer?,
    genePools: List<GenePool>,
    taken: Map<String, String>,
    onSave: (name: String, genePool: String) -> Unit,
    onRemove: () -> Unit,
) {
    val theme = AtlasTheme.colors
    var name by rememberSaveable { mutableStateOf(player?.name.orEmpty()) }
    var pool by rememberSaveable { mutableStateOf(player?.genePool) }
    Column(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = Space.s5, end = Space.s5, bottom = Space.s6),
    ) {
        SectionTitle(
            stringResource(if (player == null) R.string.new_player else R.string.edit_player),
            Modifier.padding(bottom = Space.s3),
        )
        NameField(name, { name = it }, focus = player == null)
        SectionTitle(
            stringResource(R.string.type_gene_pool),
            Modifier.padding(top = Space.s6, bottom = Space.s4),
            hint = stringResource(R.string.gene_pool_hint),
            small = true,
        )
        genePools.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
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
        val chosen = pool?.takeIf { it !in taken }
        ForwardButton(
            stringResource(if (player == null) R.string.add else R.string.save),
            { chosen?.let { onSave(name.trim(), it) } },
            Modifier.padding(top = Space.s2),
            icon = R.drawable.ic_check,
            enabled = name.isNotBlank() && chosen != null,
        )
        if (player != null) {
            BasicText(
                stringResource(R.string.remove_player, player.name),
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = Space.s2)
                    .heightIn(min = Sizes.touchTarget)
                    .clickable(role = Role.Button, onClick = onRemove)
                    .padding(horizontal = Space.s3, vertical = 14.dp),
                style = AtlasTypography.labelLg.copy(color = theme.error, textDecoration = TextDecoration.Underline),
            )
        }
    }
}

// The name, in a pill with its label inside, before the text.
@Composable
private fun NameField(
    name: String,
    onChange: (String) -> Unit,
    // A new player starts typing their name; editing one starts from what is there.
    focus: Boolean,
) {
    val theme = AtlasTheme.colors
    val label = stringResource(R.string.player_name)
    val focusRequester = remember { FocusRequester() }
    if (focus) LaunchedEffect(Unit) { focusRequester.requestFocus() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .sticker(CircleShape, theme.surfaceSticker, theme.outline)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s3),
    ) {
        BasicText(
            label.uppercase(),
            style = AtlasTypography.labelSm.copy(color = theme.onSurfaceVariant, letterSpacing = 0.08.em),
        )
        BasicTextField(
            name,
            onChange,
            Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .semantics { contentDescription = label },
            textStyle = AtlasTypography.bodyLg.copy(color = theme.onSurface),
            singleLine = true,
            keyboardOptions =
                KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            cursorBrush = SolidColor(theme.onSurface),
        )
    }
}

private val SheetPools = PlayerCard.entries.map(::sampleGenePool)

@PreviewLightDark
@Composable
internal fun PlayerFormEditPreview() =
    AtlasTheme {
        Column(Modifier.background(AtlasTheme.colors.surface)) {
            SheetHandle()
            PlayerForm(
                SavedPlayer("Bruno", "classic/gene-pools/orange"),
                SheetPools,
                mapOf("classic/gene-pools/blue" to "Ana", "classic/gene-pools/pink" to "Carla"),
                { _, _ -> },
                {},
            )
        }
    }

@PreviewLightDark
@Composable
internal fun PlayerFormNewPreview() =
    AtlasTheme {
        Column(Modifier.background(AtlasTheme.colors.surface)) {
            SheetHandle()
            PlayerForm(null, SheetPools, mapOf("classic/gene-pools/blue" to "Ana"), { _, _ -> }, {})
        }
    }
