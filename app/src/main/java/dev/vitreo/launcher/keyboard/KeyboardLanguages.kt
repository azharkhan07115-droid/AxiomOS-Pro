package dev.vitreo.launcher.keyboard

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

internal data class Profile(val tag: String, val layout: String, val title: String, val mapping: String) {
    val id = "$tag/$layout"
    val locale = Locale.forLanguageTag(tag)
    val name by lazy {
        when {
            tag == "und-fonipa" -> "International Phonetic Alphabet"
            tag.startsWith("zh-") -> "中文 · Zhengma"
            else -> locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
        }
    }
}

internal fun JSONArray.strings() = List(length()) { getString(it) }

internal fun parseProfiles(data: String): List<Profile> {
    val source = JSONArray(data)
    return List(source.length()) { index ->
        val p = source.getJSONArray(index)
        Profile(p.getString(0), p.getString(1), p.getString(2), p.getString(3))
    }
}

internal fun List<Profile>.match(locale: Locale): Profile {
    // Regional defaults precede alternate layouts such as Dvorak and Colemak.
    val matches = filter { it.locale.language == locale.language }
    return matches.firstOrNull { locale.country.isNotEmpty() && it.locale.country == locale.country }
        ?: matches.firstOrNull() ?: first()
}

internal class Language(val profile: Profile, data: JSONObject, mappings: JSONObject) {
    val rows = data.getJSONArray("rows").let { lines -> List(lines.length()) { lines.getJSONArray(it).strings() } }
    private val shift = data.getJSONObject("shift")
    private val popup = data.getJSONObject("popup")
    private val local = mappings.optJSONObject(profile.mapping)
    private val defaults = mappings.optJSONObject("default")

    fun upper(key: String) = shift.optString(key, key.uppercase(profile.locale))
    fun alternatives(key: String): List<String> {
        val mapped = popup.optJSONArray(key) ?: local?.optJSONArray(key) ?: defaults?.optJSONArray(key)
        return mapped?.strings()?.takeIf { it.isNotEmpty() } ?: variants(key).map(Char::toString)
    }
}

internal fun Context.keyboardAsset(name: String) =
    assets.open("keyboard/$name.json").bufferedReader().use { it.readText() }

internal class KeyboardCatalog(private val context: Context) {
    val profiles by lazy { parseProfiles(context.keyboardAsset("profiles")) }
    private val layouts by lazy { JSONObject(context.keyboardAsset("layouts")) }
    private val popups by lazy { JSONObject(context.keyboardAsset("popups")) }
    val telex by lazy { JSONObject(context.keyboardAsset("telex")) }
    fun language(profile: Profile) = Language(profile, layouts.getJSONObject(profile.layout), popups)
}

internal fun Context.selectedProfiles(): List<String> = with(keyboardPrefs()) {
    val legacy = when (getInt("language", 0)) {
        1 -> "en-US/qwerty"
        2 -> "es-ES/spanish"
        else -> ""
    }
    getString("profiles", legacy).orEmpty().split(',').filter(String::isNotBlank).distinct()
}
