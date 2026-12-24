package dev.vitreo.launcher.keyboard

import org.json.JSONObject
import java.text.Normalizer

internal data class Replacement(val count: Int, val text: String)

internal fun telex(before: String, key: String, rules: JSONObject): Replacement? {
    for (length in minOf(3, before.length) downTo 0) {
        val token = before.takeLast(length) + key
        if (!rules.has(token.lowercase())) continue
        val output = rules.getString(token.lowercase())
        return Replacement(length, if (token.first().isUpperCase()) output.replaceFirstChar { it.uppercase() } else output)
    }
    return null
}

internal fun kana(last: Char, key: String): Replacement? {
    if (key != "\u3099" && key != "\u309a") return null
    val normalized = Normalizer.normalize(last + key, Normalizer.Form.NFC)
    return if (normalized.length == 1) Replacement(1, normalized) else null
}

// Unicode modern Hangul syllables are indexed by initial, vowel and optional final.
private const val INITIALS = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
private const val VOWELS = "ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ"
private const val FINALS = " ㄱㄲㄳㄴㄵㄶㄷㄹㄺㄻㄼㄽㄾㄿㅀㅁㅂㅄㅅㅆㅇㅈㅊㅋㅌㅍㅎ"
private val pairs = mapOf("ㅗㅏ" to 'ㅘ', "ㅗㅐ" to 'ㅙ', "ㅗㅣ" to 'ㅚ', "ㅜㅓ" to 'ㅝ',
    "ㅜㅔ" to 'ㅞ', "ㅜㅣ" to 'ㅟ', "ㅡㅣ" to 'ㅢ', "ㄱㅅ" to 'ㄳ', "ㄴㅈ" to 'ㄵ', "ㄴㅎ" to 'ㄶ',
    "ㄹㄱ" to 'ㄺ', "ㄹㅁ" to 'ㄻ', "ㄹㅂ" to 'ㄼ', "ㄹㅅ" to 'ㄽ', "ㄹㅌ" to 'ㄾ', "ㄹㅍ" to 'ㄿ',
    "ㄹㅎ" to 'ㅀ', "ㅂㅅ" to 'ㅄ')

internal fun hangul(last: Char, key: Char): Replacement? {
    fun syllable(initial: Int, vowel: Int, final: Int = 0) =
        (0xac00 + (initial * 21 + vowel) * 28 + final).toChar().toString()
    val vowel = VOWELS.indexOf(key)
    if (last in INITIALS && vowel >= 0) return Replacement(1, syllable(INITIALS.indexOf(last), vowel))
    if (last !in '가'..'힣') return null
    val index = last - '가'
    val i = index / 588
    val v = index / 28 % 21
    val f = index % 28
    val result = when {
        vowel >= 0 && f != 0 -> {
            val split = pairs.entries.firstOrNull { it.value == FINALS[f] }?.key
            val next = INITIALS.indexOf(split?.last() ?: FINALS[f])
            if (next < 0) return null
            syllable(i, v, split?.let { FINALS.indexOf(it.first()) } ?: 0) + syllable(next, vowel)
        }
        vowel >= 0 -> syllable(i, VOWELS.indexOf(pairs["${VOWELS[v]}$key"] ?: return null))
        key in FINALS && key != ' ' -> {
            val end = if (f == 0) key else pairs["${FINALS[f]}$key"] ?: return null
            syllable(i, v, FINALS.indexOf(end))
        }
        else -> return null
    }
    return Replacement(1, result)
}
