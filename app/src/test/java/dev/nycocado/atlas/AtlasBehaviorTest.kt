package dev.nycocado.atlas

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.os.LocaleList
import android.os.Parcel
import android.util.DisplayMetrics
import android.view.KeyEvent
import android.view.accessibility.AccessibilityManager
import androidx.annotation.StringRes
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.util.withJson
import dagger.hilt.android.testing.HiltAndroidRule
import dev.nycocado.atlas.ui.component.pointsText
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.drawAndroidBars
import org.robolectric.shadows.removeAndroidBars
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlin.time.Duration

// Where Android puts its three navigation buttons: at a side only on a phone turned on its side.
enum class NavigationBarSide(
    val thickness: Float = 48f,
) {
    Below,
    Left,
    Right,

    // Below too, as thin as the line for gestures.
    Gestures(24f),
}

// The real app on the JVM: the real activity, Hilt and the card data packaged into the assets. Every test runs a
// phone-sized window.
// Hilt wants @HiltAndroidTest on each concrete test class, so a subclass carries it.
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
abstract class AtlasBehaviorTest {
    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    // Android's own setting, for a test to turn the animations off: at 0 they end in their first frame.
    protected class Animations : MotionDurationScale {
        override var scaleFactor = 1f
    }

    protected val animations = Animations()

    // Empty, so a test can launch the activity more than once. Without a limit, as the default one of 60 seconds stops a slow test.
    @get:Rule(order = 1)
    val compose = createEmptyComposeRule(ComposeUiTestConfig(animations, testTimeout = Duration.INFINITE))

    @Inject
    lateinit var process: TestProcess

    protected val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun inject() {
        hilt.inject()
        compose.registerIdlingResource(CountingFilterDispatcher)
    }

    private val scenarios = mutableListOf<ActivityScenario<MainActivity>>()
    private val restored = mutableListOf<ActivityController<MainActivity>>()

    // Compose keeps every screen still attached in a static list, so one left open stays in memory for all the tests after.
    @After
    fun closeScreens() {
        scenarios.filter { it.state != Lifecycle.State.DESTROYED }.forEach { it.close() }
        restored.forEach { it.close() }
    }

    protected fun launch(): ActivityScenario<MainActivity> =
        ActivityScenario.launch(MainActivity::class.java).also { scenarios += it }

    protected fun launchPastNotice(): ActivityScenario<MainActivity> {
        context
            .getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(NOTICE_SEEN, true)
            .commit()
        return launch()
    }

    // As if the player had picked it in an earlier use of the app.
    protected fun useCardLanguage(code: String) {
        context
            .getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(CARD_LANGUAGE, code)
            .commit()
    }

    // The phone's languages, in Android's order. RuntimeEnvironment.setQualifiers takes one, and leaves the process's default
    // locale alone.
    protected fun phoneLanguages(tags: String) {
        phoneConfiguration { setLocales(LocaleList.forLanguageTags(tags)) }
        LocaleList.setDefault(context.resources.configuration.locales)
    }

    // As ResourcesManager does when a setting of the phone changes, before any activity is made again. Not through
    // Resources.updateConfiguration, after which Robolectric writes the phone's configuration over the activity's own.
    protected fun phoneConfiguration(change: Configuration.() -> Unit) {
        val configuration = Configuration(context.resources.configuration).apply(change)
        val manager = Class.forName("android.app.ResourcesManager")
        manager.methods
            // Its name on Android 8 ends in Locked.
            .first { it.name.startsWith("applyConfigurationToResources") && it.parameterCount == 2 }
            .invoke(manager.getMethod("getInstance").invoke(null), configuration, null)
    }

    private val defaultLocales = LocaleList.getDefault()

    // The whole JVM's, so it would stay for the tests after.
    @After
    fun restoreDefaultLocales() = LocaleList.setDefault(defaultLocales)

    protected fun string(
        @StringRes id: Int,
    ) = context.getString(id)

    protected fun text(
        @StringRes id: Int,
    ): SemanticsNodeInteraction = shown(string(id))

    // A text on the screen, and not the same one as TalkBack is told it.
    protected fun shown(text: String): SemanticsNodeInteraction = compose.onNode(hasText(text) and !isAnnouncement)

    protected fun button(
        @StringRes id: Int,
    ): SemanticsNodeInteraction = compose.onNodeWithContentDescription(string(id))

    // What TalkBack says a control is. Where that has a card's name it is a text, the only one that can say its language.
    protected fun described(
        description: String,
        substring: Boolean = false,
    ): SemanticsMatcher =
        hasContentDescription(description, substring) or (isButton and hasText(description, substring))

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    // As `described` finds it, empty for what has none.
    protected val SemanticsNode.description: String
        get() =
            config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
                ?: config
                    .getOrNull(
                        SemanticsProperties.Text,
                    )?.takeIf { isButton.matches(this) }
                    ?.joinToString { it.text }
                ?: ""

    // Something the app has on every screen for TalkBack to read out as it changes: it has a place but nothing to see.
    protected val isAnnouncement =
        SemanticsMatcher("is an announcement") { node ->
            node.config.getOrNull(SemanticsProperties.LiveRegion) == LiveRegionMode.Polite &&
                node.size.height <= with(node.layoutInfo.density) { 1.dp.roundToPx() }
        }

    // What each one says, empty while it says nothing. Only those that get to TalkBack: Compose keeps from it what other nodes
    // cover, and answers with an empty node.
    protected fun announcementTexts(): List<AnnotatedString> =
        compose
            .onAllNodes(isAnnouncement)
            .fetchSemanticsNodes(atLeastOneRootRequired = false)
            .filter { it.getsToTalkBack() }
            .map { it.config.getOrNull(SemanticsProperties.Text)?.single() ?: AnnotatedString("") }

    protected fun SemanticsNode.getsToTalkBack(): Boolean {
        val provider = (root as ViewRootForTest).view.accessibilityNodeProvider
        return provider.createAccessibilityNodeInfo(id)?.className != null
    }

    protected fun announcements(): List<String> = announcementTexts().map { it.text }

    // For Android: nothing speaks.
    protected fun turnTalkBackOn() =
        shadowOf(context.getSystemService(AccessibilityManager::class.java)).run {
            setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
            setEnabled(true)
            setTouchExplorationEnabled(true)
        }

    protected fun turnTalkBackOff() =
        shadowOf(context.getSystemService(AccessibilityManager::class.java)).run {
            setTouchExplorationEnabled(false)
            setEnabled(false)
            setEnabledAccessibilityServiceList(emptyList())
        }

    // A card in the list is described as "Name, color, points": matched by the name it starts with.
    protected fun cardNamed(name: String): SemanticsMatcher = described("$name,", substring = true)

    protected fun card(name: String): SemanticsNodeInteraction = compose.onNode(cardNamed(name))

    protected fun collapsedStack(
        name: String,
        count: Int,
    ) = described(context.resources.getQuantityString(R.plurals.card_group_collapsed, count, name, count))

    protected fun openGroup(
        name: String,
        count: Int,
    ) = described(context.resources.getQuantityString(R.plurals.card_group_open, count, name, count))

    // Not a card in the list, whose description is a text too.
    protected fun detailOf(name: String): SemanticsNodeInteraction =
        compose.onNode(hasText(name) and !isButton and !isAnnouncement)

    // The green color filter of the compendium.
    protected val green: SemanticsMatcher get() = isSelectable() and hasText(string(R.string.color_green))

    // The points badge of the open card: its description is the points as the resources write them.
    protected val pointsBadge: SemanticsMatcher
        get() {
            val all = (-20..20).map { context.resources.pointsText(it) }
            return SemanticsMatcher("is a points badge") { node ->
                node.config
                    .getOrNull(SemanticsProperties.ContentDescription)
                    .orEmpty()
                    .any { it in all }
            }
        }

    // Only the list scrolls vertically: the search field and the row of kinds scroll sideways.
    protected val scrollingList: SemanticsMatcher
        get() = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    // The page of the open card, which has the back button in it or in the panel beside it, and not the list's.
    protected val cardPage: SemanticsMatcher
        get() {
            val back = hasAnyDescendant(hasContentDescription(string(R.string.back)))
            val panel = SemanticsMatcher.keyIsDefined(SemanticsProperties.IsTraversalGroup) and back
            return scrollingList and (back or hasAnySibling(panel))
        }

    protected fun scrollCardToItsEnd() {
        compose.onNode(cardPage).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        compose.waitForIdle()
    }

    protected fun scrollListTo(matcher: SemanticsMatcher) {
        compose.onNode(scrollingList).performScrollToNode(matcher)
    }

    // The second tap lands on the screen below, whose own back button may be at the same place.
    protected fun tapBackAgainMidFade() {
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        val place = button(R.string.back).getBoundsInRoot()
        repeat(2) {
            compose.onAllNodes(isRoot()).onFirst().performTouchInput {
                click(Offset((place.left + place.width / 2).toPx(), (place.top + place.height / 2).toPx()))
            }
            compose.mainClock.advanceTimeBy(50)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    // The back button or gesture, as the system dispatches it: a key down and a key up, once the screen has settled.
    protected fun pressBack(scenario: ActivityScenario<MainActivity>) =
        pressBack { event -> scenario.onActivity { it.dispatchKeyEvent(event) } }

    protected fun pressBack(dispatch: (KeyEvent) -> Unit) {
        compose.waitForIdle()
        dispatch(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        dispatch(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        compose.waitForIdle()
    }

    // Android closes the app in the background to free memory and later brings it back: only what was saved returns, with new
    // ViewModels and a new TestProcess, and the card data arrives after the first frames. whileLoading looks at the screen
    // before it does. Unlike when Android kills the process, singletons outside TestProcess live on, and onCleared,
    // onDispose and ON_DESTROY run. pressBack { restored.dispatchKeyEvent(it) } goes back afterwards.
    protected fun killAndRestore(
        scenario: ActivityScenario<MainActivity>,
        whileLoading: () -> Unit = {},
    ): MainActivity {
        compose.waitForIdle()
        val saved = Bundle()
        scenario.moveToState(Lifecycle.State.CREATED)
        scenario.onActivity {
            InstrumentationRegistry.getInstrumentation().callActivityOnSaveInstanceState(it, saved)
        }
        scenario.close()
        process.restart()

        val restored = saved.writtenOutAndReadBack()
        val data = CompletableDeferred<Unit>()
        cardDataHeld = data
        try {
            val activity =
                Robolectric
                    .buildActivity(MainActivity::class.java)
                    .also { this.restored += it }
                    .setup(restored)
                    .windowFocusChanged(true)
                    .get()
            compose.waitForIdle()
            whileLoading()
            return activity
        } finally {
            cardDataHeld = null
            data.complete(Unit)
            compose.waitForIdle()
        }
    }

    // As when the system stores it, so nothing survives by object identity.
    private fun Bundle.writtenOutAndReadBack(): Bundle {
        val parcel = Parcel.obtain()
        try {
            parcel.writeBundle(this)
            parcel.setDataPosition(0)
            return parcel.readBundle(MainActivity::class.java.classLoader)!!
        } finally {
            parcel.recycle()
        }
    }

    // Android's status bar and its three navigation buttons, in every window opened from here on: call it before launch().
    protected fun showBars(navigation: NavigationBarSide) = drawAndroidBars(navigation)

    @After
    fun removeBars() = removeAndroidBars()

    // Sweeps what shows for a control or a text under one of Android's bars. What scrolls may pass under a bar on its way, so
    // it only counts at the end of its scroll: scrollToEnd() first to check the last of a list. Fails with a dialog open.
    protected fun assertClearOfBars() {
        val shown =
            compose
                .onAllNodes(
                    hasClickAction() or
                        SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) or
                        SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription),
                ).fetchSemanticsNodes()
                .filterNot { it.boundsInWindow.isEmpty }
        check(shown.isNotEmpty()) { "Nothing on screen to check" }
        val covered =
            shown.mapNotNull { node ->
                node.underBars().ifEmpty { null }?.let { "${node.spokenName()}: $it" }
            }
        check(covered.isEmpty()) { "Under Android's bars:\n" + covered.joinToString("\n") }
    }

    // Scrolls the only list or page on screen until its last content shows at the very end. The caller names that content, as
    // the end can move while the rest still loads (About's licenses) and nothing in the scroll says so.
    protected fun scrollToEnd(last: SemanticsMatcher) {
        compose.waitUntil("the end of the scroll, with its last content", 10_000) {
            compose.onNode(scrollingList).performTouchInput { swipeUp() }
            compose.waitForIdle()
            val scroll =
                compose.onNode(scrollingList).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
            scroll.value() > 0f &&
                scroll.value() >= scroll.maxValue() &&
                compose.onAllNodes(last).fetchSemanticsNodes().any { !it.boundsInWindow.isEmpty }
        }
    }

    // The last row of About, which lists the libraries by name.
    protected fun lastLibrary() =
        Libs
            .Builder()
            .withJson(context, R.raw.aboutlibraries)
            .build()
            .libraries
            .maxBy { it.name.lowercase() }
            .name

    private fun SemanticsNode.underBars(): String {
        val view = (root as ViewRootForTest).view
        val window = Rect(0f, 0f, view.rootView.width.toFloat(), view.rootView.height.toFloat())
        val display = view.resources.displayMetrics
        // Robolectric puts it at the top left corner, wherever Android would.
        check(window.width >= display.widthPixels && window.height >= display.heightPixels) {
            "${spokenName()} is in a window smaller than the screen, such as a dialog, which can't be checked for bars"
        }
        val bars =
            WindowInsetsCompat
                .toWindowInsetsCompat(view.rootWindowInsets)
                .getInsets(WindowInsetsCompat.Type.systemBars())
        check(bars != Insets.NONE) { "No bars in this window: call showBars() before launch()" }
        val shown = boundsInWindow
        // The shade behind a sheet, which a tap closes.
        if (shown == window) return ""
        val sideways = scrolls(SemanticsProperties.HorizontalScrollAxisRange)
        val upright = scrolls(SemanticsProperties.VerticalScrollAxisRange)
        return listOf(
            Triple("left", bars.left - shown.left, sideways.all { it.value() <= 0f }),
            Triple("top", bars.top - shown.top, upright.all { it.value() <= 0f }),
            Triple("right", shown.right - (window.right - bars.right), sideways.all { it.value() >= it.maxValue() }),
            Triple("bottom", shown.bottom - (window.bottom - bars.bottom), upright.all { it.value() >= it.maxValue() }),
        ).filter { (_, px, atTheEnd) -> px > 0.5f && atTheEnd }
            .joinToString { (side, px) -> "${(px / layoutInfo.density.density).roundToInt()}dp at the $side" }
    }

    private fun SemanticsNode.scrolls(axis: SemanticsPropertyKey<ScrollAxisRange>) =
        generateSequence(parent) { it.parent }.mapNotNull { it.config.getOrNull(axis) }

    private fun SemanticsNode.spokenName() =
        config.getOrNull(SemanticsProperties.ContentDescription)
            ?: config.getOrNull(SemanticsProperties.Text)
            ?: "A control without a label"

    // Compose's own accessibility checks report NOT_RUN on Robolectric, so this sweeps what is on screen: everything that can
    // be clicked must say what it is, and get to TalkBack unless another control covers it. Touch size isn't checked (Compose
    // widens every touch area to 48dp) nor contrast.
    protected fun assertAccessible() {
        assertControlsGetToTalkBack()
        val unlabeled =
            compose
                .onAllNodes(hasClickAction())
                .fetchSemanticsNodes()
                // Scrolled out of the window: nothing for a player to hit.
                .filterNot { it.touchBoundsInRoot.isEmpty }
                .filterNot { node ->
                    node.config
                        .getOrNull(SemanticsProperties.Text)
                        .orEmpty()
                        .isNotEmpty() ||
                        node.config
                            .getOrNull(SemanticsProperties.ContentDescription)
                            .orEmpty()
                            .isNotEmpty() ||
                        // A link is announced as a link inside the text around it, which is its label.
                        (
                            SemanticsProperties.LinkTestMarker in node.config &&
                                generateSequence(node.parent) { it.parent }.any {
                                    it.config
                                        .getOrNull(SemanticsProperties.Text)
                                        .orEmpty()
                                        .isNotEmpty()
                                }
                        )
                }
        check(unlabeled.isEmpty()) {
            "Clickable without a label:\n" +
                unlabeled.joinToString("\n") { it.config.toString() }
        }
    }

    private fun assertControlsGetToTalkBack() {
        val controls =
            compose
                .onAllNodes(hasClickAction())
                .fetchSemanticsNodes()
                .filterNot { it.boundsInRoot.isEmpty }
        val lost =
            controls
                .filterNot { it.getsToTalkBack() }
                // A link is part of the text around it.
                .filterNot { SemanticsProperties.LinkTestMarker in it.config }
                .filterNot { node ->
                    controls.any { it !== node && it.root === node.root && node.boundsInRoot.center in it.boundsInRoot }
                }
        check(lost.isEmpty()) { "TalkBack can't get to:\n" + lost.joinToString("\n") { it.config.toString() } }
    }

    // Android takes its bars to their size some frames after the window changed. In pixels.
    protected fun ActivityScenario<MainActivity>.barArrivesLate(below: Int) {
        onActivity {
            val window = it.window.decorView
            val bars =
                WindowInsetsCompat
                    .Builder(checkNotNull(ViewCompat.getRootWindowInsets(window)))
                    .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, below))
                    .build()
            ViewCompat.dispatchApplyWindowInsets(window, bars)
        }
        compose.waitForIdle()
    }

    // The screen in another density for some frames, before Android makes the activity again.
    protected fun ActivityScenario<MainActivity>.densityComesFirst(dpi: Int) {
        // Not by the window's qualifiers, with which Robolectric makes it again at once.
        onActivity {
            val metrics = DisplayMetrics().apply { setTo(it.resources.displayMetrics) }
            metrics.density = dpi / 160f
            metrics.scaledDensity = dpi / 160f
            metrics.densityDpi = dpi
            val now = Configuration(it.resources.configuration).apply { densityDpi = dpi }
            @Suppress("DEPRECATION")
            it.resources.updateConfiguration(now, metrics)
            it.window.decorView.dispatchConfigurationChanged(now)
        }
        compose.waitForIdle()
    }
}
