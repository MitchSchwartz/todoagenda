package org.andstatus.todoagenda.prefs

/** Pure naming rules for widget instances. */
object WidgetNaming {
    /** The names this app used to give: the app name and a number, e.g. "Todo Agenda 118". */
    fun isOldDefault(
        name: String,
        appName: String,
    ): Boolean = Regex("^" + Regex.escape(appName) + " \\d+$").matches(name)

    /** [prefix] if free, else the lowest "prefix n" (n from 2) that is free among [taken]. */
    fun uniqueName(
        prefix: String,
        taken: Set<String>,
    ): String {
        if (prefix !in taken) return prefix
        var n = 2
        while ("$prefix $n" in taken) n++
        return "$prefix $n"
    }
}
