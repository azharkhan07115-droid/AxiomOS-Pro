package dev.vitreo.launcher.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.*
import android.widget.*
import kotlin.math.*

private data class Colors(val panel: Int, val key: Int, val special: Int, val ink: Int, val accent: Int, val onAccent: Int)
private fun colors(style: Int) = when (style) {
    3 -> Colors(0xff080e19.toInt(), 0xff102433.toInt(), 0xff30202e.toInt(), 0xff65faf7.toInt(),
        0xfff9ed42.toInt(), Color.BLACK)
    2 -> Colors(0xff27272b.toInt(), 0xff56565b.toInt(), 0xff38383e.toInt(), Color.WHITE,
        0xff087eff.toInt(), Color.WHITE)
    else -> Colors(0xffd5d9e1.toInt(), Color.WHITE, 0xffafb6c3.toInt(), 0xff101015.toInt(),
        0xff007aff.toInt(), Color.WHITE)
}

internal class KeyboardView(context: Context) : LinearLayout(context) {
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    private val letters = mutableListOf<Pair<String, TextView>>()
    private var shiftKey: TextView? = null
    private var cancelTouches = mutableListOf<() -> Unit>()
    private var palette = colors(1)
    private var cyber = false
    private var shift = Shift.Off
    private var sizing = KeyboardSizing()
    private var privateField = false
    private var options = KeyboardOptions.read(context)
    private lateinit var language: Language
    private val emojiGroups by lazy {
        context.assets.open("keyboard/emoji.tsv").bufferedReader().use { parseEmojiGroups(it.readText()) }
    }
    private var candidates: LinearLayout? = null
    var chooseCandidate: (String) -> Unit = {}
    var picker: () -> Unit = {}
    var insertEmoji: (String) -> Boolean = { false }
    var input: (String) -> Unit = {}
    var moveCursor: (Int) -> Unit = {}

    init {
        orientation = VERTICAL
        layoutDirection = LAYOUT_DIRECTION_LTR
        setPadding(dp(2), dp(6), dp(2), dp(6))
        setOnApplyWindowInsetsListener { _, insets ->
            val nav = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars())
            setPadding(dp(2) + nav.left, dp(6), dp(2) + nav.right, dp(6 + sizing.bottom) + nav.bottom)
            insets
        }
    }

    fun cancelGestures() = cancelTouches.forEach { it() }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != View.VISIBLE) cancelGestures()
    }

    override fun onDetachedFromWindow() {
        cancelGestures()
        super.onDetachedFromWindow()
    }

    fun render(config: KeyboardOptions, language: Language, layer: Layer, type: Int, action: String, caps: Shift, sensitive: Boolean) {
        cancelGestures()
        cancelTouches.clear()
        letters.clear()
        shiftKey = null
        removeAllViews()
        options = config
        privateField = sensitive
        val landscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        sizing = if (landscape) config.landscape else config.portrait
        requestApplyInsets()
        this.language = language
        val spanish = language.profile.locale.language == "es"
        val style = config.resolvedStyle(context)
        cyber = style == 3
        palette = colors(style)
        setBackgroundColor(palette.panel)
        candidates = null
        if (language.profile.locale.language == "zh" && layer == Layer.Letters) {
            val strip = LinearLayout(context)
            candidates = strip
            addView(HorizontalScrollView(context).apply { addView(strip) }, LayoutParams.MATCH_PARENT, dp(42))
        }
        val lines = rows(layer, spanish, config.digits, type, language)
        val rowCount = if (layer == Layer.Emoji) language.rows.size + (if (config.digits) 2 else 1) else lines.size
        val height = dp(keyHeight(sizing, landscape, resources.configuration.screenHeightDp, rowCount, candidates != null))
        if (layer == Layer.Emoji) {
            val panel = EmojiPanel(context, emojiGroups, config, palette.ink, palette.special,
                config.sounds && !privateField, privateField, insertEmoji)
            val area = LinearLayout(context)
            val room = if (config.hand == 0) 100 else config.width
            fun side() = area.addView(Space(context), LayoutParams(0, LayoutParams.MATCH_PARENT, (100 - room).toFloat()))
            if (config.hand == 2) side()
            area.addView(panel, LayoutParams(0, LayoutParams.MATCH_PARENT, room.toFloat()))
            if (config.hand == 1) side()
            addView(area, LayoutParams.MATCH_PARENT, height * (rowCount - 1))
        }
        for ((rowIndex, original) in lines.withIndex()) {
            val keys = when (config.utility) {
                1 -> original.map { if (it == EMOJI) "," else it }
                2 -> original.filterNot { it == EMOJI }
                else -> original
            }
            val row = LinearLayout(context).apply { isBaselineAligned = false }
            addView(row, LayoutParams(LayoutParams.MATCH_PARENT, height))
            fun add(view: View, weight: Float) = row.addView(view, LayoutParams(0, LayoutParams.MATCH_PARENT, weight))
            fun weight(key: String) = if (layer == Layer.Pad) 1f else when (key) {
                SHIFT, DELETE, "#+=", "123" -> if (keys.size == 7 && DELETE in keys) 2.5f else 1.5f
                "ABC" -> 1.5f
                SPACE -> if (keys.size > 5) 3.2f else 4.7f
                RETURN -> 2.3f
                else -> 1f
            }
            val stagger = keys.size == 9 && SHIFT !in keys
            val units = keys.fold(if (stagger) 1f else 0f) { sum, key -> sum + weight(key) }
            val margin = units * (100 - config.width) / config.width
            if (config.hand == 2) add(Space(context), margin)
            if (stagger) add(Space(context), .5f)
            for ((column, key) in keys.withIndex()) {
                val label = when (key) {
                    RETURN -> action
                    SPACE -> when {
                        privateField && config.privateIndicator -> "Private"
                        config.spaceLabel == 2 -> ""
                        config.spaceLabel == 1 -> if (spanish) "espacio" else "space"
                        else -> language.profile.locale.getDisplayLanguage(language.profile.locale).ifBlank { "IPA" }
                    }
                    else -> key
                }
                val hint = if (layer == Layer.Letters && RETURN !in keys && key != SHIFT && key != DELETE)
                    hintFor(config, rowIndex - (if (config.digits) 1 else 0), column - (if (SHIFT in keys) 1 else 0)) else null
                add(makeKey(key, label, layer, hint), weight(key))
            }
            if (stagger) add(Space(context), .5f)
            if (config.hand == 1) add(Space(context), margin)
        }
        updateShift(caps, force = true)
    }

    fun showCandidates(words: List<String>) {
        val strip = candidates ?: return
        strip.removeAllViews()
        strip.scrollTo(0, 0)
        (strip.parent as HorizontalScrollView).scrollTo(0, 0)
        for (word in words) strip.addView(TextView(context).apply {
            text = word
            textSize = 21f
            gravity = Gravity.CENTER
            setTextColor(palette.ink)
            setPadding(dp(13), 0, dp(13), 0)
            setOnClickListener { chooseCandidate(word) }
        }, LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
    }

    private fun surface(fill: Int, special: Boolean) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(if (cyber) 3 else 10).toFloat()
        if (cyber) setStroke(dp(1), if (special) 0xffef425c.toInt() else 0xff246070.toInt())
    }

    fun updateShift(value: Shift, force: Boolean = false) {
        if (!force && shift == value) return
        shift = value
        for ((key, view) in letters) view.text = if (value != Shift.Off || (options.fixedCaps && key.singleOrNull()?.isLowerCase() == true))
            language.upper(key) else key
        shiftKey?.let {
            it.text = if (value == Shift.Locked) "⇪" else "⇧"
            it.setTextColor(if (value == Shift.Off) palette.ink else Color.BLACK)
            ((it.background as InsetDrawable).drawable as GradientDrawable).setColor(if (value == Shift.Off) palette.special else Color.WHITE)
            it.isActivated = value != Shift.Off
        }
    }

    private fun makeKey(key: String, label: String, layer: Layer, hint: String?): TextView {
        val special = key != SPACE && (key.length > 1 || key in listOf(SHIFT, DELETE, EMOJI)) &&
            (layer != Layer.Emoji || key in listOf("ABC", RETURN, DELETE))
        val primary = key == RETURN && label !in listOf("return", "intro")
        val fill = when {
            primary -> palette.accent
            special -> palette.special
            else -> palette.key
        }
        val icon = key == SHIFT || key == DELETE || key == PICKER || key == EMOJI
        val tile = if (icon) ControlKey(context, key) else if (hint != null) HintKey(context, hint) else TextView(context)
        tile.apply {
            gravity = Gravity.CENTER
            maxLines = 1
            text = label
            textSize = when {
                key == RETURN || key == SPACE || key in listOf("ABC", "123", "#+=") -> 16f
                key == PICKER || layer == Layer.Emoji -> 21f
                else -> 24f
            }
            setAutoSizeTextTypeUniformWithConfiguration(10, (textSize / resources.displayMetrics.density * sizing.font / 100).roundToInt().coerceIn(11, 40),
                1, android.util.TypedValue.COMPLEX_UNIT_DIP)
            if (cyber && layer != Layer.Emoji) typeface = Typeface.MONOSPACE
            setTextColor(when {
                primary -> palette.onAccent
                special && cyber -> 0xffff7281.toInt()
                else -> palette.ink
            })
            val inset = dp(options.gap) / 2
            val vertical = dp(options.vertical) / 2
            background = InsetDrawable(surface(fill, special), inset, vertical, inset, vertical)
            setPadding(inset, vertical, inset, vertical)
            elevation = if (cyber) 0f else dp(1).toFloat()
            contentDescription = when (key) {
                SPACE -> "Space"
                DELETE -> "Backspace"
                SHIFT -> "Shift"
                PICKER -> "Change keyboard"
                EMOJI -> "Emoji"
                else -> null
            }
        }
        if (key == SHIFT) shiftKey = tile
        if (layer == Layer.Letters && !icon && key !in listOf(SPACE, RETURN, "123")) letters.add(key to tile)
        // The entire cell receives touches, including the visual gutter around the cap.
        return tile.also { bind(it, key, hint) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun bind(tile: TextView, key: String, hint: String?) {
        var held = false
        var anchor = 0f
        var popup: PopupWindow? = null
        var strip: LinearLayout? = null
        var accentWidth = 0
        var choice = 0
        val accents = when {
            hint == null -> language.alternatives(key)
            !options.mergeHints -> listOf(hint)
            else -> (listOf(hint) + language.alternatives(key)).distinct()
        }
        fun showPopup(content: View, popupWidth: Int, popupHeight: Int, offset: Int): PopupWindow? {
            if (!tile.isAttachedToWindow || !tile.isShown) return null
            return PopupWindow(content, popupWidth, popupHeight, false).apply {
                isTouchable = false
                overlapAnchor = true
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                elevation = dp(6).toFloat()
                animationStyle = 0
            }.let { window ->
                try {
                    // Anchor in the IME window, so Android accounts for its position and insets.
                    window.showAsDropDown(tile, offset, -popupHeight, Gravity.LEFT)
                    window
                } catch (_: WindowManager.BadTokenException) {
                    // The IME window can disappear while an editor is switching.
                    window.dismiss()
                    null
                }
            }
        }
        fun preview() {
            if (!options.preview || privateField || key.codePointCount(0, key.length) != 1 ||
                key in listOf(SHIFT, DELETE, EMOJI, PICKER) || !tile.isAttachedToWindow) return
            val cap = TextView(context).apply {
                background = surface(palette.key, false)
                gravity = Gravity.CENTER
                text = tile.text
                textSize = 31f
                setTextColor(palette.ink)
            }
            val w = max(dp(44), tile.width)
            popup = showPopup(cap, w, dp(58), (tile.width - w) / 2)
        }
        fun haptic() {
            if (options.haptic) tile.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        val repeat = object : Runnable {
            override fun run() {
                if (!tile.isPressed) return
                held = true
                input(DELETE)
                if (tile.isPressed) tile.postDelayed(this, 58)
            }
        }
        val hold = Runnable {
            if (!tile.isPressed) return@Runnable
            held = true
            popup?.dismiss()
            haptic()
            if (key == PICKER) {
                picker()
            } else if (key == SPACE) {
                tile.text = "‹   ›"
            } else {
                accentWidth = min(dp(38), width / accents.size).coerceAtLeast(1)
                val bar = LinearLayout(context).apply { background = surface(palette.key, false) }
                for (letter in accents) {
                    bar.addView(TextView(context).apply {
                        text = if (shift == Shift.Off) letter else language.upper(letter)
                        textSize = 21f
                        gravity = Gravity.CENTER
                        setTextColor(palette.ink)
                    }, accentWidth, dp(48))
                }
                bar.getChildAt(0).background = surface(palette.special, false)
                val popupWidth = accentWidth * accents.size
                val keyLocation = IntArray(2).also(tile::getLocationInWindow)
                val boardLocation = IntArray(2).also(::getLocationInWindow)
                val offset = boardLocation[0] - keyLocation[0]
                val desired = (tile.width - accentWidth) / 2
                val constrained = desired.coerceIn(offset, offset + (width - popupWidth).coerceAtLeast(0))
                popup = showPopup(bar, popupWidth, dp(48), constrained)
                strip = bar.takeIf { popup != null }
                held = strip != null
            }
        }
        val label = tile.text
        fun reset() {
            tile.removeCallbacks(repeat)
            tile.removeCallbacks(hold)
            tile.isPressed = false
            if (key == SPACE) tile.text = label
            tile.alpha = 1f
            popup?.dismiss()
            strip = null
            popup = null
        }
        cancelTouches.add(::reset)
        tile.isSoundEffectsEnabled = options.sounds && !privateField
        tile.setOnClickListener { input(key) }
        tile.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    held = false
                    choice = 0
                    anchor = event.rawX
                    tile.isPressed = true
                    tile.alpha = .56f
                    haptic()
                    if (options.sounds && !privateField && key == DELETE) tile.playSoundEffect(SoundEffectConstants.CLICK)
                    preview()
                    when {
                        key == DELETE -> {
                            input(DELETE)
                            tile.postDelayed(repeat, options.delay.toLong())
                        }
                        accents.isNotEmpty() || key == SPACE || key == PICKER -> tile.postDelayed(hold, options.delay.toLong())
                    }
                }
                MotionEvent.ACTION_MOVE -> if (held) {
                    if (key == SPACE) {
                        val steps = ((event.rawX - anchor) / dp(10)).toInt()
                        if (steps != 0) {
                            moveCursor(steps.coerceIn(-12, 12))
                            anchor += steps * dp(10)
                        }
                    }
                    strip?.let { bar ->
                        if (!bar.isLaidOut) return@let
                        val left = IntArray(2).also(bar::getLocationOnScreen)[0]
                        val next = ((event.rawX - left) / accentWidth).toInt().coerceIn(0, accents.lastIndex)
                        if (choice != next) {
                            bar.getChildAt(choice).background = null
                            choice = next
                            bar.getChildAt(choice).background = surface(palette.special, false)
                        }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val accent = strip?.getChildAt(choice) as? TextView
                    val active = tile.isPressed
                    reset()
                    if (active && accent != null) input(accent.text.toString())
                    else if (active && !held && key != DELETE) tile.performClick()
                }
                MotionEvent.ACTION_CANCEL -> reset()
            }
            true
        }
    }
}
