package org.andstatus.todoagenda.week

/** Maps the week-view preference values to numbers. "normal" is the look before these settings existed. */
object WeekOptions {
    fun linesAlpha(value: String): Int =
        when (value) {
            "off" -> 0
            "faint" -> 20
            "strong" -> 60
            else -> 34
        }

    fun fillAlpha(value: String): Int =
        when (value) {
            "light" -> 45
            "strong" -> 120
            else -> 77
        }

    fun micAlpha(value: String): Int =
        when (value) {
            "subtle" -> 70
            "full" -> 255
            else -> 115
        }

    /** The fixed range when [mode] is "fixed" and the hours make sense, otherwise the [automatic] one. */
    fun hourRange(
        mode: String,
        start: String,
        end: String,
        automatic: Pair<Int, Int>,
    ): Pair<Int, Int> {
        if (mode != "fixed") return automatic
        val s = start.toIntOrNull() ?: return automatic
        val e = end.toIntOrNull() ?: return automatic
        val from = s.coerceIn(0, 23)
        val to = e.coerceIn(1, 24)
        return from to (if (to <= from) 24 else to)
    }
}
