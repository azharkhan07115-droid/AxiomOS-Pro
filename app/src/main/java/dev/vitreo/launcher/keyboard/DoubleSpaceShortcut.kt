package dev.vitreo.launcher.keyboard

internal class DoubleSpaceShortcut {
    private var lastSpace: Long? = null

    fun reset() {
        lastSpace = null
    }

    fun onKey(key: String, now: Long): Boolean {
        val previous = lastSpace
        reset()
        if (key != SPACE) return false
        if (previous != null && now - previous in 0L until 350L) return true
        lastSpace = now
        return false
    }
}
