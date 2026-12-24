package dev.vitreo.launcher.keyboard

import android.content.Context
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.*
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONException

internal data class EmojiGroup(val title: String, val entries: List<List<String>>)

internal fun parseEmojiGroups(text: String) = text.lineSequence().filter { it.isNotBlank() }.map { line ->
    val cells = line.split('\t')
    EmojiGroup(cells.first(), cells.drop(1).map { it.split(' ') })
}.toList()

private const val RECENT_EMOJI_KEY = "recentEmoji"
private const val RECENT_EMOJI_LIMIT = 48

internal fun rememberEmoji(history: List<String>, emoji: String): List<String> =
    (listOf(emoji) + history).distinct().take(RECENT_EMOJI_LIMIT)

/** Recycle only visible cells. Variants use a separate strip so a long press
 * cannot accidentally insert the default glyph, even while the grid scrolls. */
internal class EmojiPanel(
    context: Context, private val groups: List<EmojiGroup>, private val options: KeyboardOptions,
    private val inkColor: Int, private val selection: Int, private val sound: Boolean,
    private val privateField: Boolean,
    private val insert: (String) -> Boolean
) : LinearLayout(context) {
    private val prefs = context.keyboardPrefs()
    private var history = if (privateField) emptyList() else try {
        JSONArray(prefs.getString(RECENT_EMOJI_KEY, "[]") ?: "[]").strings().distinct().take(RECENT_EMOJI_LIMIT)
    } catch (_: JSONException) {
        emptyList()
    }
    private val firstCategory = if (privateField) 0 else 1
    private var selected = firstCategory
    private val labels = listOf("😀", "👋", "🐻", "🍎", "🚗", "⚽", "💡", "❤️", "🏁")
    private val glyphs = Paint()
    private val tabs = LinearLayout(context)
    private val header = FrameLayout(context)
    private val grid = GridView(context)
    private val emptyHistory = TextView(context).apply {
        text = "No recently used emoji"
        gravity = Gravity.CENTER
        setTextColor(inkColor)
        visibility = View.GONE
    }
    private val adapter = Cells()
    private var entries = emptyList<List<String>>()
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    init {
        orientation = VERTICAL
        layoutDirection = LAYOUT_DIRECTION_LTR
        addView(header, LayoutParams.MATCH_PARENT, dp(36))
        addView(FrameLayout(context).apply {
            addView(grid, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            addView(emptyHistory, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        fun addTab(label: String, description: String, index: Int) {
            val tab = button(label, 18f).apply {
                contentDescription = description
                setOnClickListener { select(index) }
            }
            tabs.addView(tab, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        if (!privateField) addTab("◷", "Recently used", 0)
        groups.forEachIndexed { index, group ->
            addTab(labels[index], group.title, index + firstCategory)
        }
        grid.columnWidth = dp(42)
        grid.numColumns = GridView.AUTO_FIT
        grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.adapter = adapter
        grid.isSoundEffectsEnabled = sound
        grid.setOnItemClickListener { _, _, position, _ ->
            showTabs()
            commit(entries[position].first())
        }
        grid.setOnItemLongClickListener { _, _, position, _ ->
            val choices = entries[position]
            if (choices.size == 1) return@setOnItemLongClickListener false
            showVariants(choices)
            true
        }
        grid.isHapticFeedbackEnabled = options.haptic
        showTabs()
        select(firstCategory)
    }

    private fun button(label: String, size: Float) = TextView(context).apply {
        text = label
        textSize = size
        gravity = Gravity.CENTER
        maxLines = 1
        setTextColor(inkColor)
        isSoundEffectsEnabled = sound
    }

    private fun select(index: Int) {
        selected = index
        for (i in 0 until tabs.childCount) {
            tabs.getChildAt(i).apply {
                isSelected = index == i
                background = if (isSelected) GradientDrawable().apply {
                    setColor(selection)
                    cornerRadius = dp(9).toFloat()
                } else null
            }
        }
        val recent = !privateField && index == 0
        val source = if (recent) history.map(::listOf) else groups[index - firstCategory].entries
        entries = source.mapNotNull { family ->
            family.filter { glyphs.hasGlyph(it) }.takeIf { it.isNotEmpty() }
        }
        emptyHistory.visibility = if (recent && entries.isEmpty()) View.VISIBLE else View.GONE
        adapter.notifyDataSetChanged()
        grid.setSelection(0)
    }

    private fun commit(emoji: String) {
        if (options.haptic) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (insert(emoji) && !privateField) {
            val updated = rememberEmoji(history, emoji)
            if (updated != history) {
                history = updated
                prefs.edit().putString(RECENT_EMOJI_KEY, JSONArray(history).toString()).apply()
                if (selected == 0) select(0)
            }
        }
    }

    private fun showTabs() {
        if (tabs.parent === header) return
        header.removeAllViews()
        header.addView(tabs)
    }

    private fun showVariants(choices: List<String>) {
        val strip = LinearLayout(context)
        strip.addView(button("×", 24f).apply {
            contentDescription = "Close variants"
            setOnClickListener { showTabs() }
        }, dp(38), LayoutParams.MATCH_PARENT)
        for (choice in choices) strip.addView(button(choice, 23f).apply {
            setOnClickListener {
                showTabs()
                commit(choice)
            }
        }, dp(42), LayoutParams.MATCH_PARENT)
        header.removeAllViews()
        header.addView(HorizontalScrollView(context).apply { addView(strip) })
    }

    private inner class Cells : BaseAdapter() {
        override fun getCount() = entries.size
        override fun getItem(position: Int) = entries[position].first()
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, recycled: View?, parent: ViewGroup): View {
            val tile = recycled as? TextView ?: button("", 25f).apply {
                layoutParams = AbsListView.LayoutParams(LayoutParams.MATCH_PARENT, dp(43))
            }
            val emoji = getItem(position)
            tile.text = emoji
            tile.contentDescription = if (entries[position].size > 1) "$emoji, hold for variants" else emoji
            return tile
        }
    }
}
