package dev.vitreo.launcher.keyboard

import android.text.InputType as T
import android.view.inputmethod.EditorInfo as E
import org.junit.Assert.*
import org.junit.Test

class KeyboardLayoutTest {
    @Test fun languagesAndDigits() {
        val en = rows(Layer.Letters, false, false, T.TYPE_CLASS_TEXT)
        val es = rows(Layer.Letters, true, true, T.TYPE_CLASS_TEXT)
        assertEquals(4, en.size)
        assertEquals(5, es.size)
        assertEquals("1234567890", es.first().joinToString(""))
        assertTrue("ñ" in es[2] && "ñ" !in en[1])
        assertTrue('á' in variants("a"))
        assertTrue('ü' in variants("u"))
    }

    @Test fun padsRespectFieldConstraints() {
        val number = T.TYPE_CLASS_NUMBER
        fun pad(type: Int) = rows(initialLayer(type), false, false, type).flatten()
        assertFalse("." in pad(number))
        assertTrue("." in pad(number or T.TYPE_NUMBER_FLAG_DECIMAL))
        assertTrue("-" in pad(number or T.TYPE_NUMBER_FLAG_SIGNED))
        assertTrue("+" in pad(T.TYPE_CLASS_PHONE))
        assertTrue(":" in pad(T.TYPE_CLASS_DATETIME))
    }

    @Test fun skipProseFeaturesInSensitiveAndStructuredFields() {
        assertTrue(plainProse(T.TYPE_CLASS_TEXT or T.TYPE_TEXT_FLAG_CAP_SENTENCES))
        for (variation in listOf(T.TYPE_TEXT_VARIATION_PASSWORD, T.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            T.TYPE_TEXT_VARIATION_WEB_PASSWORD, T.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, T.TYPE_TEXT_VARIATION_URI)) {
            assertFalse(plainProse(T.TYPE_CLASS_TEXT or variation))
        }
        assertFalse(plainProse(T.TYPE_CLASS_NUMBER or T.TYPE_NUMBER_VARIATION_PASSWORD))
    }

    @Test fun actionAndSpecialKeys() {
        assertEquals(E.IME_ACTION_NONE, enterAction(E.IME_ACTION_SEND or E.IME_FLAG_NO_ENTER_ACTION))
        assertEquals(E.IME_ACTION_SEARCH, enterAction(E.IME_ACTION_SEARCH or E.IME_FLAG_NO_EXTRACT_UI))
        val email = rows(Layer.Letters, false, false, T.TYPE_CLASS_TEXT or T.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        assertTrue("@" in email.last())
        assertTrue("ABC" in rows(Layer.Emoji, false, false, 0).last())
    }
}
