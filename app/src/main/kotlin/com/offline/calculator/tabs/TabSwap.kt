package com.offline.calculator.tabs

/** Moving a tool's live values in and out of storage, so each browser-style tab keeps its own. */
object TabSwap {
    /**
     * [prefs] with the values whose keys start with any of [live] moved under [stash] (dropped if it is null),
     * and the values that were kept under [bring] moved back to where they are used (nothing is brought if it is null).
     */
    fun switch(prefs: Map<String, String>, live: List<String>, stash: String?, bring: String?): Map<String, String> {
        val mine = prefs.filterKeys { key -> live.any { key.startsWith(it) } }
        val brought = if (bring == null) {
            emptyMap()
        } else {
            prefs.filterKeys { it.startsWith(bring) }.mapKeys { it.key.removePrefix(bring) }
        }
        val kept = prefs.filterKeys { key ->
            key !in mine && (stash == null || !key.startsWith(stash)) && (bring == null || !key.startsWith(bring))
        }
        val stashed = if (stash == null) emptyMap() else mine.mapKeys { stash + it.key }
        return kept + stashed + brought
    }
}
