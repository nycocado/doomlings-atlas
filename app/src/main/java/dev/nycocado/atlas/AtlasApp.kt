package dev.nycocado.atlas

import android.content.Context
import android.view.ViewConfiguration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.core.content.edit
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.metadata
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.ui.NavDisplay
import dev.nycocado.atlas.about.AboutScreen
import dev.nycocado.atlas.about.NoticeDialog
import dev.nycocado.atlas.cardpane.CardKey
import dev.nycocado.atlas.cardpane.CardPane
import dev.nycocado.atlas.cardpane.ListHeader
import dev.nycocado.atlas.cardpane.fadesFromHowItWas
import dev.nycocado.atlas.cardpane.rememberCardPane
import dev.nycocado.atlas.cardpane.rememberListDetailLayout
import dev.nycocado.atlas.cardpane.sideBySide
import dev.nycocado.atlas.compendium.CompendiumScreen
import dev.nycocado.atlas.compendium.CompendiumViewModel
import dev.nycocado.atlas.scoring.CatastrophePickerScreen
import dev.nycocado.atlas.scoring.GameScreen
import dev.nycocado.atlas.scoring.ScoreHomeScreen
import dev.nycocado.atlas.scoring.TraitPickerScreen
import dev.nycocado.atlas.scoring.TraitPlace
import dev.nycocado.atlas.scoring.TraitSpot
import dev.nycocado.atlas.ui.component.LocalDockTransition
import dev.nycocado.atlas.ui.component.LocalSecondTaps
import dev.nycocado.atlas.ui.component.RailMinWidth
import dev.nycocado.atlas.ui.component.SecondTaps
import dev.nycocado.atlas.ui.component.takesFirstFocus
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.StatusBarIcons
import dev.nycocado.atlas.update.InstallUpdate
import dev.nycocado.atlas.update.UpdateAnnouncement
import dev.nycocado.atlas.update.UpdateViewModel
import kotlinx.serialization.Serializable
import java.util.UUID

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

// Adding traits to a pile or a hand, or choosing the one a player drew, pushed over the flow too.
@Serializable
data class TraitsKey(
    val player: Int,
    val spot: TraitSpot,
) : NavKey

// The list's share of the window when a card opens beside it.
private const val LIST_PANE_SHARE = 0.5f

// How screens change unless their entry says otherwise. The library's own fade takes 700ms.
private fun crossfade() = fadeIn(Motion.spec()) togetherWith fadeOut(Motion.spec())

// Between the dock's tabs the back gesture crossfades too, as the dock and its highlight stay.
private val TabSwitch =
    NavDisplay.predictivePopTransitionSpec {
        fadeIn(Motion.underFinger()) togetherWith fadeOut(Motion.underFinger())
    } + metadata { put(OnlyFades, true) }

// A flow slides in over the screen it starts from, which drifts a little the other way, and slides back out.
private val Push =
    NavDisplay.transitionSpec {
        slideInHorizontally(Motion.spec()) { it } togetherWith
            slideOutHorizontally(Motion.spec()) { -it / 4 } +
            fadeOut(Motion.spec(), targetAlpha = 0.6f)
    } +
        NavDisplay.popTransitionSpec {
            slideInHorizontally(Motion.spec()) { -it / 4 } +
                fadeIn(Motion.spec(), initialAlpha = 0.6f) togetherWith
                slideOutHorizontally(Motion.spec()) { it }
        } +
        NavDisplay.predictivePopTransitionSpec {
            slideInHorizontally(Motion.underFinger()) { -it / 4 } +
                fadeIn(Motion.underFinger(), initialAlpha = 0.6f) togetherWith
                slideOutHorizontally(Motion.underFinger()) { it }
        }

// Only for a card of the list: without it a card has a scene of its own, as wide as the window.
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
private val CardOfListPane =
    ListDetailSceneStrategy.detailPane() +
        ListDetailSceneStrategy.paneAnimation(
            // The card pane fades it, as it leaves too.
            enterTransition = EnterTransition.None,
            boundsAnimationSpec = snap(),
        )

// The one preferences file: the notice flag and the card language. The name is kept so installs keep their flag.
internal const val APP_PREFS = "atlas"
internal const val CARD_LANGUAGE = "card_language"
internal const val NOTICE_SEEN = "notice_seen"

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun AtlasApp(
    flags: FeatureFlags,
    // Only a test has some: screens of its own, to go around with the real ones.
    moreScreens: EntryProviderScope<NavKey>.(BackStack, CardPane) -> Unit = { _, _ -> },
) {
    val prefs = LocalContext.current.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE)
    var noticeSeen by remember { mutableStateOf(prefs.getBoolean(NOTICE_SEEN, false)) }
    val windowDirective = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2())
    val backStack = rememberBackStack(windowDirective.sideBySide)
    val viewModel: CompendiumViewModel = hiltViewModel()
    val updates: UpdateViewModel = hiltViewModel()
    val update by updates.update.collectAsStateWithLifecycle()
    val banner by updates.banner.collectAsStateWithLifecycle()
    val updateState by updates.state.collectAsStateWithLifecycle()
    InstallUpdate(
        updateState,
        update?.releaseUrl,
        updates::taken,
        updates::backFromSetting,
    )
    if (!noticeSeen) {
        NoticeDialog {
            prefs.edit { putBoolean(NOTICE_SEEN, true) }
            noticeSeen = true
        }
    }
    val cards = viewModel.cards.collectAsStateWithLifecycle()
    val cardPane =
        rememberCardPane(
            backStack,
            cards,
            viewModel::chooseCardLanguage,
        )
    val layout = rememberListDetailLayout(windowDirective, cardPane.isOpen)
    // Here and not in the compendium, which isn't there to close its sheet while a card covers it: turned upright beside an
    // open card, the sheet would come back by itself with the list.
    var showSets by rememberSaveable { mutableStateOf(false) }
    if (layout.cardCoversList && showSets) SideEffect { showSets = false }
    // The dock's highlight, shared by the dock of every screen: it slides as the tab changes, by the dock or by back.
    val tab = backStack.tab
    val dockHighlight = remember { Animatable(tab.ordinal.toFloat()) }
    LaunchedEffect(tab) { dockHighlight.animateTo(tab.ordinal.toFloat(), Motion.spec()) }
    // The Score tab's dock is a rail exactly when the compendium's is (its pane is 600dp or more, beside a card or
    // not), so the dock both screens share never changes shape between them.
    val windowWidth =
        with(LocalDensity.current) {
            LocalWindowInfo.current.containerSize.width
                .toDp()
        }
    val dockRail = windowWidth * (if (layout.besideCard) LIST_PANE_SHARE else 1f) >= RailMinWidth
    val listDetail =
        rememberListDetailSceneStrategy<NavKey>(
            shouldHandleSinglePaneLayout = layout.sideBySide,
            directive = layout.directive,
        )
    val scenes =
        remember(listDetail, backStack) {
            val icons = IconsInGesture()
            listOf(
                ClosingScreens(listDetail, layout.directive, backStack, icons),
                ClosingScreens(SinglePaneSceneStrategy(), null, backStack, icons),
            )
        }
    // The list and the card share one scene beside each other, which NavDisplay sees as having nothing to go back to:
    // without this, back leaves the app instead of closing the card.
    BackHandler(enabled = backStack.cardBesideList, onBack = backStack::back)
    val slop = ViewConfiguration.get(LocalContext.current).scaledDoubleTapSlop.toFloat()
    val secondTaps = remember(backStack, slop) { SecondTaps(slop) { backStack.keys.size } }
    SharedTransitionLayout(
        with(secondTaps) {
            Modifier.dropsTheSecondTap()
        }.takesFirstFocus(cardPane::waitsForTheFocus),
    ) {
        CompositionLocalProvider(LocalDockTransition provides this, LocalSecondTaps provides secondTaps) {
            val app = LocalLifecycleOwner.current
            NavDisplay(
                backStack = backStack.keys,
                sharedTransitionScope = this,
                // Shows wherever the panes leave room, like around the fold.
                modifier = Modifier.background(AtlasTheme.colors.surface),
                onBack = backStack::back,
                transitionSpec = { crossfade() },
                popTransitionSpec = { crossfade() },
                // The predictive one stays the library's: the finger drives it, and the app's easing barely moves the screen
                // in the first part of a swipe.
                sceneStrategies = scenes,
                entryProvider =
                    entryProvider {
                        entry<CompendiumKey>(
                            metadata =
                                ListDetailSceneStrategy.listPane(
                                    // Under the list, which already has the whole window and takes the taps, but drawn over it.
                                    detailPlaceholder = {
                                        cardPane.DetailPlaceholder(
                                            layout,
                                            Modifier.renderInSharedTransitionScopeOverlay { true },
                                        )
                                    },
                                ) +
                                    ListDetailSceneStrategy.preferredPaneSize(width = LIST_PANE_SHARE) +
                                    ListDetailSceneStrategy.paneAnimation(boundsAnimationSpec = snap()),
                        ) {
                            StatusBarIcons(dark = false)
                            // As a card beside it opens or closes, the library still measures the list once at the width it had, in
                            // the columns it gets. Besides showing for a frame, that crashes the grid under a finger that scrolls it.
                            Box(
                                Modifier
                                    .skipToLookaheadSize { true }
                                    .fadesFromHowItWas(layout) { cardPane.listHeader }
                                    .then(cardPane.aroundList),
                            ) {
                                CompendiumScreen(
                                    viewModel,
                                    onCardClick = { cardPane.open(CompendiumKey, it) },
                                    onAboutClick = { backStack.open(CompendiumKey, AboutKey) },
                                    layout = layout,
                                    update = banner,
                                    updateState = updateState,
                                    onInstallUpdate = updates::install,
                                    onDismissUpdate = updates::dismiss,
                                    dockTabs = flags.tabs,
                                    onShowTab = backStack::show,
                                    inUse = { backStack.inUse(CompendiumKey) },
                                    showSets = showSets,
                                    onShowSetsChange = { showSets = it },
                                    onSearchFocusChange = { cardPane.searchHasFocus = it },
                                    onHeaderResize = { height, closed ->
                                        cardPane.listHeader = ListHeader(height, closed)
                                    },
                                    dockHighlight = dockHighlight.value,
                                )
                            }
                        }
                        // One content key for every card of the list at a depth, so picking another card beside the list only
                        // changes what the pane shows instead of replacing the pane (which also flickered the status bar
                        // icons). A cited card sits on top of its citer, so it needs a key of its own, and so does a card of
                        // another screen, which can be over the ones beside the list.
                        entry<CardKey>(
                            clazzContentKey = { if (it.fromList) "card ${it.depth}" else "card opening ${it.opening}" },
                            metadata = { if (it.fromList) CardOfListPane else emptyMap() },
                        ) { key ->
                            // As the placeholder it takes the place of when it opens as another card closes, while the list still
                            // has the whole window.
                            val listIsOver = layout.besideCard && !layout.asTheListIsShown().besideCard
                            cardPane.Detail(
                                key,
                                layout,
                                Modifier.renderInSharedTransitionScopeOverlay { listIsOver },
                            )
                        }
                        entry<ScoreKey>(metadata = TabSwitch) {
                            StatusBarIcons(dark = false)
                            ScoreHomeScreen(
                                hiltViewModel(),
                                dockHighlight.value,
                                dockRail,
                                onTabClick = { backStack.show(it) },
                                onNewGame = { backStack.open(ScoreKey, GameKey) },
                                onContinue = { backStack.open(ScoreKey, GameKey) },
                                inUse = { backStack.inUse(ScoreKey) },
                                dockTabs = flags.tabs,
                            )
                        }
                        entry<GameKey>(metadata = Push) {
                            StatusBarIcons(dark = false)
                            GameScreen(
                                hiltViewModel(),
                                onBack = { backStack.leave(GameKey) },
                                onPickCatastrophe = { backStack.open(GameKey, CatastropheKey(it)) },
                                onPickTraits = { backStack.open(GameKey, TraitsKey(it.player, it.spot)) },
                                inUse = { backStack.inUse(GameKey) },
                            )
                        }
                        entry<CatastropheKey>(metadata = Push) { key ->
                            StatusBarIcons(dark = false)
                            WithOwnViewModels(app) { owner ->
                                CatastrophePickerScreen(
                                    hiltViewModel(),
                                    hiltViewModel(owner),
                                    key.slot,
                                    inUse = { backStack.inUse(key) },
                                ) { backStack.leave(key) }
                            }
                        }
                        entry<TraitsKey>(metadata = Push) { key ->
                            StatusBarIcons(dark = false)
                            WithOwnViewModels(app) { owner ->
                                TraitPickerScreen(
                                    hiltViewModel(),
                                    hiltViewModel(owner),
                                    TraitPlace(key.player, key.spot),
                                    inUse = { backStack.inUse(key) },
                                ) { backStack.leave(key) }
                            }
                        }
                        entry<AboutKey> {
                            StatusBarIcons(dark = false)
                            AboutScreen(update, updateState, updates::install) { backStack.leave(AboutKey) }
                        }
                        moreScreens(backStack, cardPane)
                    },
            )
        }
    }
    // Last and side by side, so nothing covers either: Compose keeps from TalkBack what another node covers.
    Row(Modifier.safeDrawingPadding()) {
        ScreenAnnouncement(backStack.keys.last(), layout.sideBySide, cards.value)
        UpdateAnnouncement(updateState)
    }
}

// Gives a screen an owner for a ViewModel that lives as long as this opening of it, where hiltViewModel() alone gives one
// that lives as long as the activity. By the entry's own lifecycle, already destroyed as the entry goes, the owner would
// take the leaving for a rotation and keep the ViewModel. A real rotation while the screen leaves does keep it, so each
// opening has an id of its own, saved with the entry, and never gets the ViewModel of another.
@Composable
private fun WithOwnViewModels(
    app: LifecycleOwner,
    content: @Composable (ViewModelStoreOwner) -> Unit,
) {
    val entry = LocalLifecycleOwner.current
    val opening = rememberSaveable { UUID.randomUUID().toString() }
    key(opening) {
        CompositionLocalProvider(LocalLifecycleOwner provides app) {
            val owner = rememberViewModelStoreOwner()
            CompositionLocalProvider(LocalLifecycleOwner provides entry) { content(owner) }
        }
    }
}
