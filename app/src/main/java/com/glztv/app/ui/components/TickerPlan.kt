package com.glztv.app.ui.components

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

/**
 * Loop order: every section once, whole and with its own intro. One with an alert opens the loop with that alert,
 * then the leagues with live games, news, weather, traffic, flights, and the other leagues.
 * Same rules as planTickerOrder in Web TV's tv.js.
 */
internal fun <T> planTickerOrder(
    leagues: List<List<T>>,
    sections: List<List<T>>,
    isUrgent: (T) -> Boolean = { false },
    isLive: (T) -> Boolean = { false }
): List<T> {
    val (live, others) = leagues.partition { it.any(isLive) }
    val (alerts, rest) = (live + sections + others)
        .map { section -> section.sortedByDescending(isUrgent) }
        .partition { it.any(isUrgent) }
    return (alerts + rest).flatten()
}

/**
 * Where the loop is. The list is made anew all the time (scores change), so the place is kept as "which section, which
 * item, what is done": a section is finished before another starts and none is skipped or repeated.
 * Same rules as nextInLoop in tv.js.
 */
internal class TickerLoop<T>(private val sectionOf: (T) -> String) {
    private var section: String? = null
    private var index = 0
    private val done = mutableSetOf<String>()

    fun next(items: List<T>): T? {
        items.filter { sectionOf(it) == section }.getOrNull(index)?.let { index++; return it }
        section?.let(done::add)
        val next = items.firstOrNull { sectionOf(it) !in done } ?: items.firstOrNull()?.also { done.clear() } ?: return null
        section = sectionOf(next)
        index = 1
        return next
    }
}
