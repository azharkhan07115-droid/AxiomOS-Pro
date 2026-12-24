package dev.vitreo.launcher.keyboard

internal fun keyHeight(sizing: KeyboardSizing, landscape: Boolean, screenHeight: Int, rows: Int, candidates: Boolean): Int {
    val requested = (if (landscape) 40 else 54) * sizing.height / 100
    val space = screenHeight * 72 / 100 - sizing.bottom - (if (candidates) 42 else 0) - 12
    return requested.coerceAtMost((space / rows).coerceAtLeast(24))
}

internal fun hintFor(options: KeyboardOptions, row: Int, index: Int): String? {
    val symbols = when (row) {
        0 -> if (options.numberHints && !options.digits) "1234567890" else ""
        1 -> if (options.symbolHints) "@#%&-*+()!" else ""
        2 -> if (options.symbolHints) "?!,.:;/" else ""
        else -> ""
    }
    return symbols.getOrNull(index)?.toString()
}
