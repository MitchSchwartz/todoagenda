package org.andstatus.todoagenda.layout

import org.joda.time.DateTime
import org.joda.time.Days

/**
 * Text for the Clean entry layout. Formatting of a single time or date is passed in, so the
 * rules here stay free of Android and can be unit tested.
 */
object CleanText {
    const val RANGE_SEPARATOR = " – "
    private const val DAY_MILLIS = 24L * 60 * 60 * 1000

    /**
     * The time line under the title: "12:30 p.m. – 1:30 p.m.".
     * All-day events get no time line. An event lasting a day or more shows the date on both ends,
     * so the same text is true on every day the event is listed under.
     */
    fun timeRange(
        start: DateTime,
        end: DateTime?,
        allDay: Boolean,
        showEndTime: Boolean,
        formatTime: (DateTime) -> String,
        formatDate: (DateTime) -> String,
    ): String {
        if (allDay) return ""
        if (end == null || !showEndTime || !end.isAfter(start)) return formatTime(start)
        return if (end.millis - start.millis < DAY_MILLIS) {
            formatTime(start) + RANGE_SEPARATOR + formatTime(end)
        } else {
            formatDate(start) + ", " + formatTime(start) + RANGE_SEPARATOR + formatDate(end) + ", " + formatTime(end)
        }
    }

    /** "Today", "Tomorrow", "Yesterday", otherwise the formatted date. Days are counted in the date's own zone. */
    fun dayHeader(
        date: DateTime,
        now: DateTime,
        today: String,
        tomorrow: String,
        yesterday: String,
        formatDate: (DateTime) -> String,
    ): String =
        when (daysFrom(now, date)) {
            0 -> today
            1 -> tomorrow
            -1 -> yesterday
            else -> formatDate(date)
        }

    /** The colour with its own alpha scaled by [fraction], so a user's colour setting still shows through. */
    fun withAlpha(
        color: Int,
        fraction: Float,
    ): Int {
        val alpha = Math.round(((color ushr 24) and 0xFF) * fraction.coerceIn(0f, 1f))
        return (alpha shl 24) or (color and 0x00FFFFFF)
    }

    fun daysFrom(
        now: DateTime,
        date: DateTime,
    ): Int =
        Days
            .daysBetween(
                now.withZone(date.zone).withTimeAtStartOfDay(),
                date.withTimeAtStartOfDay(),
            ).days
}
