package app.mythos.data

import android.content.Context

/**
 * Persists the extra shortcuts the user pinned inside the Easy Touch panel, and carries a search
 * query from that panel over to the discover/search screen.
 *
 * Kept deliberately tiny: a string-set in its own SharedPreferences file plus one-shot hand-off.
 */
object EasyTouchShortcuts {

    private const val PREFS_NAME = "mythos_easy_touch"
    private const val KEY_PINNED = "pinned_routes"

    fun pinned(context: Context): Set<String> =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_PINNED, emptySet())
            ?.toSet()
            .orEmpty()

    /** Adds or removes [route] and returns the new pinned set. */
    fun toggle(context: Context, route: String): Set<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = prefs.getStringSet(KEY_PINNED, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (!current.add(route)) current.remove(route)
        prefs.edit().putStringSet(KEY_PINNED, current).apply()
        return current.toSet()
    }
}

/** One-shot hand-off of a search query from the Easy Touch panel into the search screen. */
object EasyTouchSearchBridge {

    @Volatile
    private var pendingQuery: String? = null

    fun post(query: String) {
        pendingQuery = query
    }

    /** Returns the pending query once, then clears it. */
    fun consume(): String? {
        val value = pendingQuery
        pendingQuery = null
        return value
    }
}
