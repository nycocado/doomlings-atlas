package dev.nycocado.atlas

import android.view.ViewGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.ui.component.Announcement
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

// The sweep is only worth running if it can fail: this is its proof.
@HiltAndroidTest
class AccessibilitySweepTest : AtlasBehaviorTest() {
    private fun over(content: @Composable () -> Unit) {
        launchPastNotice().onActivity { activity ->
            val view = ComposeView(activity).apply { setContent(content) }
            val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
            activity.addContentView(view, ViewGroup.LayoutParams(wrap, wrap))
        }
        compose.waitForIdle()
    }

    private fun fails(why: String) {
        val thrown = assertThrows(IllegalStateException::class.java) { assertAccessible() }
        assertTrue(thrown.message, why in thrown.message.orEmpty())
    }

    @Test
    fun aClickableWithoutALabelFailsTheSweep() {
        over { Box(Modifier.size(48.dp).clickable {}) }

        fails("Clickable without a label")
    }

    @Test
    fun oneThatAnotherNodeKeepsFromTalkBackFailsTheSweep() {
        over {
            Box {
                Box(Modifier.size(48.dp).clickable {}.semantics { contentDescription = "A button" })
                Box(Modifier.size(48.dp).semantics { text = AnnotatedString("") })
            }
        }

        fails("TalkBack can't get to")
    }

    // As over a page that stretches what is on it.
    @Test
    fun anAnnouncementCoversNothing() {
        over {
            Box(Modifier.size(48.dp), propagateMinConstraints = true) {
                Box(Modifier.clickable {}.semantics { contentDescription = "A button" })
                Announcement(AnnotatedString("Said"))
            }
        }

        assertAccessible()
    }
}
