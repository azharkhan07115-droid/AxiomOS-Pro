package dev.vitreo.launcher.keyboard

import android.text.InputType as T
import android.view.inputmethod.EditorInfo as E
import org.junit.Assert.*
import org.junit.Test

class KeyDimensionsTest {
    @Test fun sizesAndOffsetsAreBoundedForSmallDisplays() {
        assertEquals(54, keyHeight(KeyboardSizing(), false, 840, 4, false))
        assertEquals(40, keyHeight(KeyboardSizing(), true, 411, 4, false))
        assertEquals(81, keyHeight(KeyboardSizing(height = 150), false, 900, 4, false))
        assertEquals(27, keyHeight(KeyboardSizing(height = 50), false, 900, 4, false))
        val large = KeyboardSizing(height = 150, bottom = 60)
        val height = keyHeight(large, true, 411, 6, true)
        assertTrue(height >= 24 && height * 6 + 60 + 42 + 12 <= 411 * .72)
    }

    @Test fun hintsRespectDedicatedNumberRow() {
        val options = KeyboardOptions(numberHints = true, symbolHints = true)
        assertEquals("0", hintFor(options, 0, 9))
        assertNull(hintFor(options.copy(digits = true), 0, 9))
        assertEquals("@", hintFor(options, 1, 0))
        assertNull(hintFor(options, 1, 11))
    }

    @Test fun privateEditorsDisablePreviews() {
        assertTrue(privateEditor(T.TYPE_CLASS_NUMBER or T.TYPE_NUMBER_VARIATION_PASSWORD, 0))
        assertTrue(privateEditor(T.TYPE_CLASS_TEXT or T.TYPE_TEXT_VARIATION_WEB_PASSWORD, 0))
        assertTrue(privateEditor(T.TYPE_CLASS_TEXT, E.IME_FLAG_NO_PERSONALIZED_LEARNING))
        assertFalse(privateEditor(T.TYPE_CLASS_TEXT or T.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 0))
    }
}
