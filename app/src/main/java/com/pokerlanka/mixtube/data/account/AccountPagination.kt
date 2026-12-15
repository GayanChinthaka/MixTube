package com.pokerlanka.mixtube.data.account

/**
 * Every item of a paged list, one request at a time, stopping at the last page, at a token seen
 * before, or after [maxPages] requests.
 */
internal suspend fun <T> collectPages(
    maxPages: Int,
    fetch: suspend (continuation: String?) -> Pair<List<T>, String?>,
): List<T> {
    val items = mutableListOf<T>()
    val seen = HashSet<String>()
    var continuation: String? = null
    repeat(maxPages) {
        val (page, next) = fetch(continuation)
        items += page
        continuation = next?.takeIf { seen.add(it) } ?: return items
    }
    return items
}
