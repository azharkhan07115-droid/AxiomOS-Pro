package dev.vitreo.launcher.keyboard

import android.text.InputType as T

internal enum class Layer { Letters, Numbers, Symbols, Emoji, Pad }
internal enum class Shift { Off, Once, Locked }
internal const val DELETE = "⌫"
internal const val SHIFT = "⇧"
internal const val RETURN = "return"
internal const val PICKER = "🌐"
internal const val EMOJI = "☺"
internal const val SPACE = "space"

internal fun variants(key: String) = when (key.lowercase()) {
    "a" -> "áàäâãåæ"
    "e" -> "éèëê"
    "i" -> "íìïî"
    "o" -> "óòöôõø"
    "u" -> "úüùû"
    "n" -> "ñ"
    "c" -> "ç"
    "s" -> "ß"
    "?" -> "¿"
    "!" -> "¡"
    "." -> "…"
    else -> ""
}

// Every key is a literal string unless it is one of the explicit controls.
internal fun rows(layer: Layer, spanish: Boolean, digits: Boolean, type: Int, language: Language? = null): List<List<String>> {
    val kind = type and T.TYPE_MASK_CLASS
    val variation = type and T.TYPE_MASK_VARIATION
    val phone = kind == T.TYPE_CLASS_PHONE
    if (layer == Layer.Pad) {
        val extra = when {
            phone -> listOf("+", "*", "#", ",", ";")
            kind == T.TYPE_CLASS_DATETIME -> listOf("/", ":", "-", ".")
            else -> listOfNotNull("-".takeIf { type and T.TYPE_NUMBER_FLAG_SIGNED != 0 },
                ".".takeIf { type and T.TYPE_NUMBER_FLAG_DECIMAL != 0 })
        }
        return listOf("123","456","789").map { it.map(Char::toString) } +
            listOf(listOf(DELETE, "0", RETURN)) + if (extra.isEmpty()) emptyList() else listOf(extra)
    }
    if (layer == Layer.Emoji) return listOf(listOf("ABC", SPACE, DELETE, RETURN))
    val lines = mutableListOf<List<String>>()
    fun line(keys: String) { lines.add(keys.map(Char::toString)) }
    when (layer) {
        Layer.Letters -> {
            if (digits) line("1234567890")
            if (language != null) {
                lines.addAll(language.rows.dropLast(1))
                lines.add(listOf(SHIFT) + language.rows.last() + DELETE)
            } else {
                line("qwertyuiop")
                line(if (spanish) "asdfghjklñ" else "asdfghjkl")
                lines.add(listOf(SHIFT) + "zxcvbnm".map(Char::toString) + DELETE)
            }
        }
        Layer.Numbers -> {
            line("1234567890")
            line(if (spanish) "-/:;()€&@\"" else "-/:;()$&@\"")
            lines.add(listOf("#+=", ".", ",", "?", "!", "'", DELETE))
        }
        Layer.Symbols -> {
            line("[]{}#%^*+=")
            line("_\\|~<>€£¥$")
            lines.add(listOf("123", ".", ",", "¿", "¡", "•", DELETE))
        }
        else -> error("Handled above")
    }
    val email = variation == T.TYPE_TEXT_VARIATION_EMAIL_ADDRESS || variation == T.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
    val url = variation == T.TYPE_TEXT_VARIATION_URI
    lines.add(buildList {
        add(if (layer == Layer.Letters) "123" else "ABC")
        add(PICKER)
        add(EMOJI)
        add(SPACE)
        if (email || url) { add(if (email) "@" else "/"); add(".") }
        add(RETURN)
    })
    return lines
}
