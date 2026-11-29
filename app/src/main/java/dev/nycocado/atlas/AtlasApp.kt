package dev.nycocado.atlas

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import dev.nycocado.atlas.about.AboutScreen
import dev.nycocado.atlas.about.NoticeDialog
import dev.nycocado.atlas.cardpane.CardKey
import dev.nycocado.atlas.cardpane.rememberCardPane
import dev.nycocado.atlas.cardpane.rememberListDetailLayout
import dev.nycocado.atlas.compendium.CompendiumScreen
import dev.nycocado.atlas.compendium.CompendiumViewModel
import dev.nycocado.atlas.scoring.CatastrophePickerScreen
import dev.nycocado.atlas.scoring.GameScreen
import dev.nycocado.atlas.scoring.ScoreHomeScreen
import dev.nycocado.atlas.ui.component.DockTab
import dev.nycocado.atlas.ui.component.LocalDockTransition
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.StatusBarIcons
import dev.nycocado.atlas.update.InstallUpdate
import dev.nycocado.atlas.update.UpdateViewModel
import kotlinx.serialization.Serializable

@Serializable
data object CompendiumKey : NavKey

@Serializable
data object AboutKey : NavKey

// The Score tab of the dock.
@Serializable
data object ScoreKey : NavKey

// The game's flow, pushed over the Score tab.
@Serializable
data object GameKey : NavKey

// Picking the catastrophe of a slot of the game, pushed over its flow.
@Serializable
data class CatastropheKey(
    val slot: Int,
) : NavKey

private val Motion = 350

// Between the dock's tabs the screens crossfade, as the dock and its highlight stay.
private val TabSwitch =
    NavDisplay.transitionSpec { fadeIn(tween(Motion)) togetherWith fadeOut(tween(Motion)) } +
        NavDisplay.popTransitionSpec { fadeIn(tween(Motion)) togetherWith fadeOut(tween(Motion)) } +
        NavDisplay.predictivePopTransitionSpec { fadeIn(tween(Motion)) togetherWith fadeOut(tween(Motion)) }

// A flow slides in over the screen it starts from, which drifts a little the other way, and slides back out.
private val Push =
    NavDisplay.transitionSpec {
        slideInHorizontally(tween(Motion, easing = FastOutSlowInEasing)) { it } togetherWith
            slideOutHorizontally(tween(Motion, easing = FastOutSlowInEasing)) { -it / 4 } +
            fadeOut(tween(Motion), targetAlpha = 0.6f)
    } +
        NavDisplay.popTransitionSpec {
            slideInHorizontally(tween(Motion, easing = FastOutSlowInEasing)) { -it / 4 } +
                fadeIn(tween(Motion), initialAlpha = 0.6f) togetherWith
                slideOutHorizontally(tween(Motion, easing = FastOutSlowInEasing)) { it }
        } +
        NavDisplay.predictivePopTransitionSpec {
            slideInHorizontally(tween(Motion, easing = FastOutSlowInEasing)) { -it / 4 } +
                fadeIn(tween(Motion), initialAlpha = 0.6f) togetherWith
                slideOutHorizontally(tween(Motion, easing = FastOutSlowInEasing)) { it }
        }

// A screen fading out keeps its back button, which can fire again after the screen left: it must not take the screen
// below with it.
fun NavBackStack<NavKey>.leave(key: NavKey) {
    if (lastOrNull() == key) removeLastOrNull()
}

// A double tap during the enter fade finds the button still there: the screen goes on the stack once.
fun NavBackStack<NavKey>.open(key: NavKey) {
    if (lastOrNull() != key) add(key)
}

// The one preferences file: the notice flag and the card language. The name is kept so installs keep their flag.
internal const val APP_PREFS = "atlas"
internal const val CARD_LANGUAGE = "card_language"
internal const val NOTICE_SEEN = "notice_seen"

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun AtlasApp() {
    val prefs = LocalContext.current.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE)
    var noticeSeen by remember { mutableStateOf(prefs.getBoolean(NOTICE_SEEN, false)) }
    val backStack = rememberNavBackStack(CompendiumKey)
    val viewModel: CompendiumViewModel = hiltViewModel()
    val updates: UpdateViewModel = hiltViewModel()
    val update by updates.update.collectAsStateWithLifecycle()
    val banner by updates.banner.collectAsStateWithLifecycle()
    InstallUpdate(
        updates.download.collectAsStateWithLifecycle().value,
        updates::awaitPermission,
        updates::resetDownload,
    )
    if (!noticeSeen) {
        NoticeDialog {
            prefs.edit { putBoolean(NOTICE_SEEN, true) }
            noticeSeen = true
        }
    }
    val cardPane =
        rememberCardPane(
            backStack,
            viewModel.library.collectAsStateWithLifecycle(),
            viewModel.translations.collectAsStateWithLifecycle(),
            viewModel.cardLanguage.collectAsStateWithLifecycle(),
            viewModel::chooseCardLanguage,
        )
    val layout = rememberListDetailLayout(cardPane)
    // The dock's highlight, shared by the dock of every screen: it slides when the Score tab opens or closes, by the dock
    // or by back.
    val tab = if (ScoreKey in backStack) DockTab.Score else DockTab.Cards
    val dockHighlight = remember { Animatable(tab.ordinal.toFloat()) }
    LaunchedEffect(tab) { dockHighlight.animateTo(tab.ordinal.toFloat(), tween(Motion, easing = FastOutSlowInEasing)) }
    val translations by viewModel.translations.collectAsStateWithLifecycle()
    val cardLanguage by viewModel.cardLanguage.collectAsStateWithLifecycle()
    val listDetail =
        rememberListDetailSceneStrategy<NavKey>(
            shouldHandleSinglePaneLayout = layout.sideBySide,
            directive = layout.directive,
        )
    // The list and the card share one scene beside each other, which NavDisplay sees as having nothing to go back to:
    // without this, back leaves the app instead of closing the card.
    BackHandler(enabled = layout.besideCard && backStack.lastOrNull() is CardKey, onBack = {
        (backStack.lastOrNull() as? CardKey)?.let(cardPane::close)
    })
    SharedTransitionLayout {
        CompositionLocalProvider(LocalDockTransition provides this) {
            NavDisplay(
                backStack = backStack,
                sharedTransitionScope = this,
                // Shows wherever the panes leave room, like around the fold.
                modifier = Modifier.background(AtlasTheme.colors.surface),
                onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
                sceneStrategies = listOf(listDetail),
                entryProvider =
                    entryProvider {
                        entry<CompendiumKey>(
                            metadata =
                                ListDetailSceneStrategy.listPane(
                                    detailPlaceholder = { cardPane.DetailPlaceholder(layout) },
                                ) +
                                    ListDetailSceneStrategy.preferredPaneSize(width = 0.5f) +
                                    ListDetailSceneStrategy.paneAnimation(boundsAnimationSpec = snap()),
                        ) {
                            StatusBarIcons(dark = false)
                            CompendiumScreen(
                                viewModel,
                                onCardClick = cardPane::open,
                                onAboutClick = { backStack.open(AboutKey) },
                                layout = layout,
                                update = banner,
                                onInstallUpdate = updates::install,
                                onDismissUpdate = updates::dismiss,
                                onScoreClick = { backStack.open(ScoreKey) },
                                dockHighlight = dockHighlight.value,
                            )
                        }
                        // One content key for every card at a depth, so picking another card beside the list only changes what
                        // the pane shows instead of replacing the pane (which also flickered the status bar icons). A cited
                        // card sits on top of its citer, so it needs a key of its own.
                        entry<CardKey>(
                            clazzContentKey = { "card ${it.depth}" },
                            metadata =
                                ListDetailSceneStrategy.detailPane() +
                                    ListDetailSceneStrategy.paneAnimation(
                                        enterTransition = fadeIn(),
                                        exitTransition = fadeOut(),
                                        boundsAnimationSpec = snap(),
                                    ),
                        ) { key ->
                            cardPane.Detail(key, layout) { backStack.open(AboutKey) }
                        }
                        entry<ScoreKey>(metadata = TabSwitch) {
                            StatusBarIcons(dark = false)
                            ScoreHomeScreen(
                                hiltViewModel(),
                                translations,
                                cardLanguage,
                                dockHighlight.value,
                                onCardsClick = { backStack.leave(ScoreKey) },
                                onOpenGame = { backStack.open(GameKey) },
                            )
                        }
                        entry<GameKey>(metadata = Push) {
                            StatusBarIcons(dark = false)
                            GameScreen(
                                hiltViewModel(),
                                translations,
                                cardLanguage,
                                onBack = { backStack.leave(GameKey) },
                                onPickCatastrophe = { backStack.open(CatastropheKey(it)) },
                            )
                        }
                        entry<CatastropheKey>(metadata = Push) { key ->
                            StatusBarIcons(dark = false)
                            CatastrophePickerScreen(hiltViewModel(), key.slot, translations, cardLanguage) {
                                backStack.leave(key)
                            }
                        }
                        entry<AboutKey> {
                            StatusBarIcons(dark = false)
                            AboutScreen(update, updates::install) { backStack.leave(AboutKey) }
                        }
                    },
            )
        }
    }
}
