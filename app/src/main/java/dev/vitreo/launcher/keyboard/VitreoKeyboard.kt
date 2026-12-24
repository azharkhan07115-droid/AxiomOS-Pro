package dev.vitreo.launcher.keyboard

import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType as T
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo as E
import android.view.inputmethod.InputMethodManager
import org.json.JSONObject

internal fun initialLayer(type: Int) = when (type and T.TYPE_MASK_CLASS) {
    T.TYPE_CLASS_NUMBER, T.TYPE_CLASS_PHONE, T.TYPE_CLASS_DATETIME -> Layer.Pad
    else -> Layer.Letters
}

internal fun plainProse(type: Int) = type and T.TYPE_MASK_CLASS == T.TYPE_CLASS_TEXT &&
    type and T.TYPE_MASK_VARIATION in listOf(T.TYPE_TEXT_VARIATION_NORMAL, T.TYPE_TEXT_VARIATION_SHORT_MESSAGE,
        T.TYPE_TEXT_VARIATION_LONG_MESSAGE, T.TYPE_TEXT_VARIATION_EMAIL_SUBJECT, T.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT)

internal fun enterAction(options: Int): Int {
    if (options and E.IME_FLAG_NO_ENTER_ACTION != 0) return E.IME_ACTION_NONE
    return options and E.IME_MASK_ACTION
}

internal fun privateEditor(type: Int, options: Int): Boolean {
    if (options and E.IME_FLAG_NO_PERSONALIZED_LEARNING != 0) return true
    val variation = type and T.TYPE_MASK_VARIATION
    return when (type and T.TYPE_MASK_CLASS) {
        T.TYPE_CLASS_NUMBER -> variation == T.TYPE_NUMBER_VARIATION_PASSWORD
        T.TYPE_CLASS_TEXT -> variation in listOf(T.TYPE_TEXT_VARIATION_PASSWORD,
            T.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, T.TYPE_TEXT_VARIATION_WEB_PASSWORD)
        else -> false
    }
}

class VitreoKeyboard : InputMethodService() {
    private var board: KeyboardView? = null
    private var visibleEditor: E? = null
    private lateinit var config: KeyboardOptions
    private var layer = Layer.Letters
    private var shift = Shift.Off
    private val catalog by lazy { KeyboardCatalog(this) }
    private lateinit var language: Language
    private val spanish get() = language.profile.locale.language == "es"
    private var rotation = emptyList<Profile>()
    private var code = ""
    private var dictionary: Pair<Char, JSONObject>? = null
    private var lastShift = 0L
    private val doubleSpace = DoubleSpaceShortcut()
    private var sensitive = false
    private var type = 0
    private var action = E.IME_ACTION_NONE

    override fun onEvaluateFullscreenMode() =
        keyboardPrefs().getBoolean("fullscreen", false) && super.onEvaluateFullscreenMode()

    override fun onCreateInputView(): View = KeyboardView(this).also {
        board = it
        visibleEditor = null
        it.input = ::press
        // Emoji such as 🌐 are also keyboard control labels. Commit them literally.
        it.insertEmoji = { emoji ->
            doubleSpace.reset()
            layer == Layer.Emoji && currentInputConnection?.commitText(emoji, 1) == true
        }
        it.picker = ::picker
        it.chooseCandidate = { word ->
            if (code.isNotEmpty()) currentInputConnection?.commitText(word, 1)
            clearCode()
        }
        it.moveCursor = { delta ->
            finishCode()
            repeat(kotlin.math.abs(delta)) {
                sendDownUpKeyEvents(if (delta > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)
            }
        }
    }

    override fun onStartInputView(info: E, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val options = KeyboardOptions.read(this)
        val previous = visibleEditor
        visibleEditor = info
        if (restarting && previous != null && previous.packageName == info.packageName &&
            previous.fieldId == info.fieldId && previous.inputType == info.inputType &&
            previous.imeOptions == info.imeOptions && config == options) {
            // Some editors restart their connection during typing. Keep the existing key views
            // and the active gesture while resetting composition for the new connection.
            clearCode()
            updateCaps()
            return
        }
        config = options
        type = info.inputType
        sensitive = privateEditor(type, info.imeOptions)
        action = enterAction(info.imeOptions)
        layer = initialLayer(type)
        lastShift = 0
        doubleSpace.reset()
        shift = Shift.Off
        clearCode()
        val byId = catalog.profiles.associateBy { it.id }
        rotation = selectedProfiles().mapNotNull { byId[it] }.ifEmpty {
            listOf(catalog.profiles.match(resources.configuration.locales[0]))
        }
        val id = keyboardPrefs().getString("currentProfile", null)
        language = catalog.language(rotation.find { it.id == id } ?: rotation.first())
        updateCaps()
        render()
    }

    private fun clearCode() {
        code = ""
        board?.showCandidates(emptyList())
    }

    private fun finishCode() {
        if (code.isNotEmpty()) currentInputConnection?.finishComposingText()
        clearCode()
    }

    private fun showCode(value: String) {
        code = value
        currentInputConnection?.setComposingText(value, 1)
        if (value.isEmpty()) {
            clearCode()
            return
        }
        val prefix = value.first()
        if (dictionary?.first != prefix) dictionary = prefix to JSONObject(keyboardAsset("zh-$prefix"))
        board?.showCandidates(dictionary?.second?.optJSONArray(value)?.strings().orEmpty())
    }

    private fun picker() {
        finishCode()
        getSystemService(InputMethodManager::class.java).showInputMethodPicker()
    }

    private fun nextLanguage() {
        if (rotation.size < 2) return picker()
        finishCode()
        val next = rotation[(rotation.indexOf(language.profile) + 1) % rotation.size]
        language = catalog.language(next)
        keyboardPrefs().edit().putString("currentProfile", next.id).apply()
        layer = Layer.Letters
        shift = Shift.Off
        updateCaps()
        render()
    }

    private fun compose(text: String): Boolean {
        if (layer != Layer.Letters || !plainProse(type) || text.length != 1) return false
        val connection = currentInputConnection ?: return false
        val locale = language.profile.locale.language
        if (locale == "zh" && text[0] in 'a'..'z') {
            if (code.length == 4) finishCode()
            showCode(code + text)
            return true
        }
        if (locale !in listOf("vi", "ko", "ja")) return false
        val before = connection.getTextBeforeCursor(if (locale == "vi") 3 else 1, 0)?.toString() ?: return false
        val edit = when (locale) {
            "vi" -> telex(before, text, catalog.telex)
            "ko" -> hangul(before.lastOrNull() ?: return false, text[0])
            else -> kana(before.lastOrNull() ?: return false, text)
        } ?: return false
        if (!connection.getSelectedText(0).isNullOrEmpty()) return false
        connection.beginBatchEdit()
        try {
            if (edit.count > 0 && !connection.deleteSurroundingText(edit.count, 0)) return false
            connection.commitText(edit.text, 1)
        } finally {
            connection.endBatchEdit()
        }
        return true
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        visibleEditor = null
        clearCode()
        board?.cancelGestures()
        super.onFinishInputView(finishingInput)
    }

    private fun render() {
        val label = when (action) {
            E.IME_ACTION_GO -> if (spanish) "Ir" else "Go"
            E.IME_ACTION_SEARCH -> if (spanish) "Buscar" else "Search"
            E.IME_ACTION_SEND -> if (spanish) "Enviar" else "Send"
            E.IME_ACTION_NEXT -> if (spanish) "Sig." else "Next"
            E.IME_ACTION_PREVIOUS -> if (spanish) "Ant." else "Prev"
            E.IME_ACTION_DONE -> if (spanish) "OK" else "Done"
            else -> if (spanish) "intro" else "return"
        }
        board?.render(config, language, layer, type, label, shift, sensitive)
    }

    private fun updateCaps() {
        if (shift == Shift.Locked) return
        val flags = type and (T.TYPE_TEXT_FLAG_CAP_SENTENCES or T.TYPE_TEXT_FLAG_CAP_WORDS or T.TYPE_TEXT_FLAG_CAP_CHARACTERS)
        shift = if (language.profile.locale.language !in listOf("zh", "ja", "ko", "th", "hi", "bn", "ta") && plainProse(type) && config.autoCaps && flags != 0 &&
            (currentInputConnection?.getCursorCapsMode(flags) ?: 0) != 0) Shift.Once else Shift.Off
        board?.updateShift(shift)
    }

    private fun press(key: String) {
        val connection = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        val secondShift = now - lastShift < 350 && lastShift != 0L
        val secondSpace = doubleSpace.onKey(key, now)
        lastShift = if (key == SHIFT && !secondShift) now else 0
        when (key) {
            PICKER -> nextLanguage()
            SHIFT -> {
                shift = when {
                    secondShift -> Shift.Locked
                    shift == Shift.Off -> Shift.Once
                    else -> Shift.Off
                }
                board?.updateShift(shift)
            }
            "123", "ABC", "#+=", EMOJI -> {
                finishCode()
                layer = when (key) {
                    "123" -> Layer.Numbers
                    "ABC" -> Layer.Letters
                    "#+=" -> Layer.Symbols
                    else -> Layer.Emoji
                }
                render()
            }
            DELETE -> if (code.isNotEmpty()) showCode(code.dropLast(1)) else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            RETURN -> {
                finishCode()
                if (action !in E.IME_ACTION_GO..E.IME_ACTION_PREVIOUS || !connection.performEditorAction(action)) {
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
                }
                updateCaps()
            }
            else -> {
                val text = when {
                    key == SPACE -> " "
                    shift != Shift.Off && layer == Layer.Letters -> language.upper(key)
                    else -> key
                }
                if (compose(text)) {
                    updateCaps()
                    return
                }
                if (code.isNotEmpty()) finishCode()
                if (secondSpace && config.doubleSpace && plainProse(type) &&
                    connection.getTextBeforeCursor(2, 0)?.let { it.length == 2 && it[0].isLetterOrDigit() && it[1] == ' ' } == true) {
                    connection.beginBatchEdit()
                    try {
                        connection.deleteSurroundingText(1, 0)
                        connection.commitText(". ", 1)
                    } finally {
                        connection.endBatchEdit()
                    }
                } else connection.commitText(text, 1)
                updateCaps()
                if (config.spaceReturns && key == SPACE && layer in listOf(Layer.Numbers, Layer.Symbols)) {
                    layer = Layer.Letters
                    render()
                }
            }
        }
    }
}
