package dev.vitreo.launcher.keyboard

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration

internal fun Context.keyboardPrefs() = getSharedPreferences("keyboard", Context.MODE_PRIVATE)

internal data class KeyboardSizing(val height: Int = 100, val font: Int = 100, val bottom: Int = 0) {
    fun save(editor: SharedPreferences.Editor, prefix: String) {
        editor.putInt(prefix + "Height", height).putInt(prefix + "Font", font).putInt(prefix + "Offset", bottom)
    }

    companion object {
        fun read(prefs: SharedPreferences, prefix: String) = with(prefs) {
            KeyboardSizing(getInt(prefix + "Height", 100).coerceIn(50, 150),
                getInt(prefix + "Font", 100).coerceIn(50, 150), getInt(prefix + "Offset", 0).coerceIn(0, 60))
        }
    }
}

internal data class KeyboardOptions(
    val style: Int = 0, val portrait: KeyboardSizing = KeyboardSizing(), val landscape: KeyboardSizing = KeyboardSizing(),
    val gap: Int = 5, val vertical: Int = 8, val hand: Int = 0, val width: Int = 80,
    val delay: Int = 340, val digits: Boolean = false, val haptic: Boolean = true,
    val autoCaps: Boolean = true, val doubleSpace: Boolean = true, val sounds: Boolean = false,
    val preview: Boolean = false, val numberHints: Boolean = false, val symbolHints: Boolean = false,
    val mergeHints: Boolean = true, val spaceLabel: Int = 0, val utility: Int = 0,
    val spaceReturns: Boolean = true, val fixedCaps: Boolean = false, val fullscreen: Boolean = false,
    val privateIndicator: Boolean = true
) {
    companion object {
        fun read(context: Context) = with(context.keyboardPrefs()) {
            KeyboardOptions(getInt("style", 0).coerceIn(0, 3), KeyboardSizing.read(this, "portrait"),
                KeyboardSizing.read(this, "landscape"), getInt("gap", 5).coerceIn(0, 10),
                getInt("vertical", 8).coerceIn(0, 10), getInt("hand", 0).coerceIn(0, 2),
                getInt("width", 80).coerceIn(70, 90), getInt("delay", 340).coerceIn(100, 700),
                getBoolean("digits", false), getBoolean("haptic", true), getBoolean("autoCaps", true),
                getBoolean("doubleSpace", true), getBoolean("sounds", false), getBoolean("preview", false),
                getBoolean("numberHints", false), getBoolean("symbolHints", false), getBoolean("mergeHints", true),
                getInt("spaceLabel", 0).coerceIn(0, 2), getInt("utility", 0).coerceIn(0, 2),
                getBoolean("spaceReturns", true), getBoolean("fixedCaps", false), getBoolean("fullscreen", false),
                getBoolean("privateIndicator", true))
        }
    }

    fun save(context: Context) {
        val editor = context.keyboardPrefs().edit()
        portrait.save(editor, "portrait")
        landscape.save(editor, "landscape")
        editor.putInt("style", style).putInt("gap", gap).putInt("vertical", vertical)
            .putInt("hand", hand).putInt("width", width).putInt("delay", delay)
            .putBoolean("digits", digits).putBoolean("haptic", haptic)
            .putBoolean("autoCaps", autoCaps).putBoolean("doubleSpace", doubleSpace)
            .putBoolean("sounds", sounds).putBoolean("preview", preview)
            .putBoolean("numberHints", numberHints).putBoolean("symbolHints", symbolHints)
            .putBoolean("mergeHints", mergeHints).putInt("spaceLabel", spaceLabel).putInt("utility", utility)
            .putBoolean("spaceReturns", spaceReturns).putBoolean("fixedCaps", fixedCaps)
            .putBoolean("fullscreen", fullscreen).putBoolean("privateIndicator", privateIndicator).apply()
    }

    fun resolvedStyle(context: Context): Int {
        if (style != 0) return style
        val prefs = context.keyboardPrefs()
        if (prefs.getBoolean("cyber", false)) return 3
        val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        return prefs.getInt("interface", 0).takeIf { it in 1..2 } ?: if (dark) 2 else 1
    }
}
