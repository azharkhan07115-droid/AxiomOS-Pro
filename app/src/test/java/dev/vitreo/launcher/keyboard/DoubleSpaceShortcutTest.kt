package dev.vitreo.launcher.keyboard

import org.junit.Assert.*
import org.junit.Test

class DoubleSpaceShortcutTest {
    private val shortcut = DoubleSpaceShortcut()

    @Test fun rapidTypingPreservesTheFirstLetterOfEachWord() {
        "hola que tal".forEachIndexed { index, char ->
            val key = if (char == ' ') SPACE else char.toString()
            assertFalse("Unexpected period at $char", shortcut.onKey(key, 1000L + index * 45L))
        }
    }

    @Test fun onlyTwoConsecutiveSpacesWithinTheWindowTriggerOnce() {
        assertFalse(shortcut.onKey(SPACE, 1000))
        assertTrue(shortcut.onKey(SPACE, 1349))
        assertFalse(shortcut.onKey(SPACE, 1400))
        assertFalse(shortcut.onKey(SPACE, 1750))
    }

    @Test fun interveningKeysOrNewInputCancelTheShortcut() {
        for (key in listOf("a", "ñ", ".", "😀", SHIFT, DELETE, RETURN)) {
            shortcut.reset()
            assertFalse(shortcut.onKey(SPACE, 1000))
            assertFalse(shortcut.onKey(key, 1070))
            assertFalse(shortcut.onKey(SPACE, 1140))
            shortcut.reset()
            assertFalse(shortcut.onKey(SPACE, 1200))
        }
    }
}
