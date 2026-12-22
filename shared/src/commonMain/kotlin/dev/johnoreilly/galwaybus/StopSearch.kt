package dev.johnoreilly.galwaybus

import dev.johnoreilly.galwaybus.model.Stop

/**
 * Stops whose English or Irish name, or stop code, contains [query] — ignoring case and fadas, so
 * "mhor" finds "Mhór". Names and codes that start with the query come first, so short queries stay
 * useful.
 */
internal fun searchStops(stops: List<Stop>, query: String, limit: Int = 30): List<Stop> {
    val wanted = query.trim().foldForSearch()
    if (wanted.length < 2) return emptyList()
    return stops
        .mapNotNull { stop ->
            val matches = listOfNotNull(stop.long_name, stop.long_name_ga, stop.stop_id)
                .map { it.foldForSearch() }
                .filter { wanted in it }
            if (matches.isEmpty()) null else stop to matches.any { it.startsWith(wanted) }
        }
        .sortedWith(compareBy({ (_, isPrefix) -> !isPrefix }, { (stop, _) -> stop.long_name }))
        .take(limit)
        .map { (stop, _) -> stop }
}

/** Lower case without fadas. By hand because common Kotlin has no Unicode normaliser. */
private fun String.foldForSearch(): String = buildString {
    for (c in this@foldForSearch.lowercase()) {
        when (c) {
            'á' -> append('a')
            'é' -> append('e')
            'í' -> append('i')
            'ó' -> append('o')
            'ú' -> append('u')
            '\u0301' -> Unit // a fada typed as a separate combining accent
            else -> append(c)
        }
    }
}
