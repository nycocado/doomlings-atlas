package dev.nycocado.atlas.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class FocusRingTest {
    // A control composed again gets a new ring. Unless it equals the one before, Compose draws it with another node, which nobody
    // tells that the control already has the focus. A lambda in it is only equal here: on Android each ring makes its own.
    @Test
    fun ringsMadeAlikeAreEqual() {
        assertEquals(FocusRing.around(), FocusRing.around())
        val functions = FocusRing::class.java.declaredFields.filter { Function::class.java.isAssignableFrom(it.type) }
        assertEquals(emptyList<Any>(), functions)
    }
}
