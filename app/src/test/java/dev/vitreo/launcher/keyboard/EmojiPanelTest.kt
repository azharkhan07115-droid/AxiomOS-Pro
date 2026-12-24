package dev.vitreo.launcher.keyboard

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class EmojiPanelTest {
    private val groups = parseEmojiGroups(File("src/main/assets/keyboard/emoji.tsv").readText())

    @Test fun preservesQualifiedSequencesAndGroups() {
        assertEquals(9, groups.size)
        val all = groups.flatMap { it.entries }.flatten()
        assertEquals(3944, all.size)
        assertEquals(all.size, all.distinct().size)
        for (entry in listOf("😀", "🌐", "👩‍💻", "🏳️‍🌈", "🇪🇸", "1️⃣", "❤️")) assertTrue(entry in all)
    }

    @Test fun recentsAreUniqueAndKeepTheExactVariant() {
        val history = listOf("👍", "🇪🇸", "👍🏽", "👩‍💻")
        assertEquals(listOf("👍🏽", "👍", "🇪🇸", "👩‍💻"), rememberEmoji(history, "👍🏽"))
    }

    @Test fun recentsDropTheOldestEntryWhenFull() {
        val history = groups.first().entries.take(48).map { it.first() }
        assertEquals(listOf("🏁") + history.dropLast(1), rememberEmoji(history, "🏁"))
    }

    @Test fun variantsStayWithTheirBase() {
        val people = groups.single { it.title == "People & Body" }.entries
        assertEquals(6, people.single { it.first() == "👍" }.size)
        assertTrue("🫱🏿‍🫲🏻" in people.single { it.first() == "🤝" })
    }
}
