package dev.nycocado.atlas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.navigation3.runtime.NavKey
import dev.nycocado.atlas.card.CardLookup
import dev.nycocado.atlas.card.CardsInLanguage
import dev.nycocado.atlas.cardpane.CardKey
import dev.nycocado.atlas.cardpane.isCardOfList
import dev.nycocado.atlas.scoring.pickerTitle
import dev.nycocado.atlas.scoring.traitPickerTitle
import dev.nycocado.atlas.ui.component.Announcement
import dev.nycocado.atlas.ui.component.SAYING_MILLIS
import dev.nycocado.atlas.ui.component.SILENCE_MILLIS
import dev.nycocado.atlas.ui.component.spokenName
import kotlinx.coroutines.delay

// Says what opens once, by what is on top of the back stack: a card by its name, a screen by its title, also when back returns to
// it. In one place rather than a paneTitle on each screen, which can't say the language of a name, and which two screens have at
// once while one gives way to the other.
@Composable
internal fun ScreenAnnouncement(
    top: NavKey,
    // The list stays on screen beside a card, so closing the card opens nothing.
    listBesideCard: Boolean,
    cards: CardsInLanguage,
) {
    val title = titleOf(top, cards)
    val opened = top.toString()
    // Saved, so that a turned phone doesn't say it again. What the app starts with is Android's to say, with the app's name.
    var said by rememberSaveable { mutableStateOf(opened) }
    var saidCardOfList by rememberSaveable { mutableStateOf(top.isCardOfList) }
    var saying by remember { mutableStateOf<AnnotatedString?>(null) }
    // A card has no name until the cards load.
    LaunchedEffect(opened, title == null) {
        if (opened != said && title != null) {
            val listStayed = saidCardOfList && listBesideCard && top == CompendiumKey
            said = opened
            saidCardOfList = top.isCardOfList
            if (!listStayed) {
                // Two variants have the same name, and TalkBack only hears a change.
                if (saying == title) {
                    saying = null
                    delay(SILENCE_MILLIS)
                }
                saying = title
                delay(SAYING_MILLIS)
            }
        }
        saying = null
    }
    Announcement(saying)
}

@Composable
private fun titleOf(
    key: NavKey,
    cards: CardsInLanguage,
): AnnotatedString? =
    when (key) {
        is CardKey -> (cards.library.lookup(key.id) as? CardLookup.Found)?.card?.spokenName()
        is CatastropheKey -> AnnotatedString(pickerTitle(key.slot))
        is TraitsKey -> AnnotatedString(traitPickerTitle(key.spot))
        CompendiumKey -> AnnotatedString(stringResource(R.string.app_name))
        ScoreKey -> AnnotatedString(stringResource(R.string.score_title))
        GameKey -> AnnotatedString(stringResource(R.string.game_title))
        AboutKey -> AnnotatedString(stringResource(R.string.about))
        else -> null
    }
