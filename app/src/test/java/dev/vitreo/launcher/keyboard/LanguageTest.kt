package dev.vitreo.launcher.keyboard

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Locale

class LanguageTest {
    private fun data(name: String) = File("src/main/assets/keyboard/$name.json").readText()
    private val catalog = parseProfiles(data("profiles"))
    private val layouts = JSONObject(data("layouts"))
    private val popups = JSONObject(data("popups"))
    private fun language(p: Profile) = Language(p, layouts.getJSONObject(p.layout), popups)

    @Test fun allProfilesHavePrintableKeysAndControls() {
        assertEquals(100, catalog.map { it.id }.distinct().size)
        assertEquals(76, catalog.map { it.layout }.distinct().size)
        catalog.forEach { p ->
            val lang = language(p)
            assertTrue(lang.rows.size in 3..4)
            assertTrue(lang.rows.all { it.isNotEmpty() })
            val keys = rows(Layer.Letters, false, false, 1, lang).flatten()
            listOf(SHIFT, DELETE, RETURN, PICKER, SPACE).forEach { control ->
                assertEquals(p.id, 1, keys.count { it == control })
            }
            lang.rows.flatten().forEach {
                assertTrue(p.id, it.isNotEmpty() && lang.upper(it).isNotEmpty())
                assertFalse(lang.alternatives(it).contains(""))
            }
        }
    }

    @Test fun regionalDefaultsAndFallback() {
        fun match(tag: String) = catalog.match(Locale.forLanguageTag(tag))
        assertEquals("spanish", match("es-MX").layout)
        assertEquals("azerty", match("fr-FR").layout)
        assertEquals("swiss_german", match("de-CH").layout)
        assertEquals("qwerty", match("zz-ZZ").layout)
        assertEquals("İ", language(match("tr")).upper("i"))
        assertEquals("ア", language(match("ja")).upper("あ"))
        assertEquals("á", language(match("es")).alternatives("a").first())
        assertEquals("ض", language(match("ar")).rows.first().first())
    }

    @Test fun composition() {
        assertEquals("가", hangul('ㄱ', 'ㅏ')?.text)
        assertEquals("한", hangul('하', 'ㄴ')?.text)
        assertEquals("과", hangul('고', 'ㅏ')?.text)
        assertEquals("하나", hangul('한', 'ㅏ')?.text)
        assertEquals("が", kana('か', "\u3099")?.text)
        assertEquals("ấ", telex("â", "s", JSONObject(data("telex")))?.text)
        assertEquals("一", JSONObject(data("zh-a")).getJSONArray("a").getString(0))
    }
}
