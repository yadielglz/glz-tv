package com.glztv.app.ui.components

/** Live games that open each loop, and how many come back between the other sections. */
private const val LEAD_GAMES = 6
private const val REPEAT_GAMES = 2

/** Only real alerts count as breaking: "BREAKING: …", "Tornado warning", "Amber Alert" — not "New restaurant alert". */
private val BREAKING_HEADLINE = Regex(
    listOf(
        "^\\W*(?:breaking(?: news)?|urgent|just in|alert)\\s*[:|\\-–—]",
        "\\bbreaking news\\b",
        "\\b(?:amber|silver) alert\\b",
        "\\b(?:tornado|hurricane|tropical storm|flash flood|tsunami|severe thunderstorm|storm surge) (?:warning|emergency)\\b",
        "\\b(?:mandatory evacuations?|evacuation orders?|evacuations? ordered|state of emergency)\\b"
    ).joinToString("|"),
    RegexOption.IGNORE_CASE
)

internal fun isBreakingHeadline(title: String): Boolean = BREAKING_HEADLINE.containsMatchIn(title)

/** Up to [max] items, starting further along on each [cycle] so every item gets its turn. */
internal fun <T> List<T>.rotatingWindow(cycle: Int, max: Int): List<T> {
    if (size <= max) return this
    val start = ((cycle.toLong() * max) % size).toInt()
    return List(max) { this[(start + it) % size] }
}

/**
 * Loop order: urgent items, live games, then each section with a couple of live games in between, then
 * the rest of the scores. [markRepeat] marks a live game that is shown again (it skips the category intro).
 * Same rules as planTickerOrder in Web TV's tv.js.
 */
internal fun <T> planTickerOrder(
    urgent: List<T>,
    live: List<T>,
    sections: List<List<T>>,
    closing: List<T>,
    cycle: Int,
    markRepeat: (T) -> T = { it }
): List<T> = buildList {
    val lead = live.rotatingWindow(cycle, LEAD_GAMES)
    val pool = live.filter { it !in lead } + lead
    var next = 0
    addAll(urgent)
    addAll(lead)
    val filled = sections.filter { it.isNotEmpty() }
    filled.forEachIndexed { index, section ->
        addAll(section)
        if (index < filled.lastIndex) {
            repeat(minOf(REPEAT_GAMES, pool.size)) { add(markRepeat(pool[next++ % pool.size])) }
        }
    }
    addAll(closing.filter { it !in lead })
}
