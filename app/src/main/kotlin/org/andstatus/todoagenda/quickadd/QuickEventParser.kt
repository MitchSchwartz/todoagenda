package org.andstatus.todoagenda.quickadd

import org.joda.time.DateTime
import org.joda.time.DateTimeZone
import org.joda.time.LocalDate

/**
 * Result of reading a spoken or typed event. For an all-day event the millis are midnight UTC of the first day and of
 * the day after the last, which is what the calendar's insert screen expects. All of them are null when no date or time was found.
 */
data class QuickEvent(
    val title: String,
    val startMillis: Long?,
    val endMillis: Long?,
    val allDay: Boolean,
    val location: String?,
)

/** Small English parser: "lunch with Sam tomorrow at 1", "dentist from 2 to 4 Friday", "Dec 23 at 10:30 in the boardroom". */
object QuickEventParser {
    private const val MONTHS =
        "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
    private val monthNames = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val weekdayNames = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")

    private const val T = "(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?"
    private val opts = setOf(RegexOption.IGNORE_CASE)

    private val rangeFrom = Regex("\\b(?:from|between)\\s+$T\\s*(?:to|until|till|and|-|–)\\s*$T\\b", opts)
    private val rangeMeridiem = Regex("\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?\\s*(?:to|until|till|-|–)\\s*(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)\\b", opts)
    private val timeAt = Regex("(?:\\b(?:at|@)\\s*)$T\\b", opts)
    private val timeMeridiem = Regex("\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)\\b", opts)
    private val timeColon = Regex("\\b(\\d{1,2}):(\\d{2})\\b")
    private val noonMidnight = Regex("\\b(?:at\\s+)?(noon|midnight)\\b", opts)

    private val relativeDay = Regex("\\b(day after tomorrow|tomorrow|today|tonight)\\b", opts)
    private val dayPart = Regex("\\b(?:this\\s+)?(morning|afternoon|evening)\\b", opts)
    private val weekday =
        Regex("\\b(?:(next|this|on)\\s+)?(mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:rs(?:day)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?)\\b", opts)
    private val monthDay = Regex("\\b(?:on\\s+)?$MONTHS\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b", opts)
    private val dayMonth = Regex("\\b(?:on\\s+)?(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?$MONTHS\\b", opts)
    private val location = Regex("\\b(?:at|in|@)\\s+(?!\\d)(.+)$", opts)

    private val hourWords =
        listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve")
    private val minuteWords =
        mapOf(
            "oh five" to 5, "o five" to 5, "ten" to 10, "fifteen" to 15, "twenty" to 20, "twenty five" to 25,
            "thirty" to 30, "thirty five" to 35, "forty" to 40, "forty five" to 45, "fifty" to 50, "fifty five" to 55,
        )
    private const val HOUR_W = "(one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve)"
    private const val MIN_W =
        "(oh five|o five|fifteen|twenty[- ]five|twenty|thirty[- ]five|thirty|forty[- ]five|forty|fifty[- ]five|fifty|ten)"

    // A number word is a time only in a time context, so "one on one" in a title stays as words.
    private val wordTimeAfter =
        Regex("\\b(at|from|to|until|till|between)\\s+$HOUR_W(?:\\s+$MIN_W)?(?:\\s+o'?clock)?\\b", RegexOption.IGNORE_CASE)
    private val wordTimeBefore =
        Regex("\\b$HOUR_W(?:\\s+$MIN_W)?(?=\\s*(?:[ap]\\.?\\s?m\\b|o'?clock))", RegexOption.IGNORE_CASE)

    /** "at four thirty p.m." -> "at 4:30 p.m.": some recognizers (FUTO) write times as words. */
    internal fun numberWordTimes(text: String): String {
        fun clock(hour: String, minutes: String?): String {
            val h = hourWords.indexOf(hour.lowercase()) + 1
            val m = minutes?.lowercase()?.replace('-', ' ')?.let { minuteWords[it] }
            return if (m == null) "$h" else "$h:" + "%02d".format(m)
        }
        return text
            .replace(wordTimeAfter) { it.groupValues[1] + " " + clock(it.groupValues[2], it.groupValues[3].ifEmpty { null }) }
            .replace(wordTimeBefore) { clock(it.groupValues[1], it.groupValues[2].ifEmpty { null }) }
            .replace(Regex("(?i)(\\d)\\s*o'?clock\\b"), "$1")
    }

    fun parse(
        text: String,
        now: DateTime,
        defaultMinutes: Int = 60,
        bareHoursPm: Boolean = true,
    ): QuickEvent {
        val original = text.trim()
        // Speech recognizers put no-break and narrow no-break spaces before "p.m."; \s does not match them.
        val spaced = original.replace(Regex("[\\p{Z}\\s]+"), " ")
        var rest = " " + numberWordTimes(spaced).replace(Regex("(?i)\\b([ap])\\.m\\.?"), "$1m") + " "
        val zone = now.zone
        val today = now.toLocalDate()

        fun take(regex: Regex): MatchResult? {
            val m = regex.find(rest) ?: return null
            rest = rest.substring(0, m.range.first) + " " + rest.substring(m.range.last + 1)
            return m
        }

        // --- date
        var date: LocalDate? = null
        var evening = false
        take(monthDay)?.let { m ->
            val month = monthNames.indexOf(m.groupValues[1].take(3).lowercase()) + 1
            date = nextOccurrence(today, month, m.groupValues[2].toInt())
        } ?: take(dayMonth)?.let { m ->
            val month = monthNames.indexOf(m.groupValues[2].take(3).lowercase()) + 1
            date = nextOccurrence(today, month, m.groupValues[1].toInt())
        } ?: take(relativeDay)?.let { m ->
            val word = m.groupValues[1].lowercase()
            if (word == "tonight") evening = true
            date =
                when (word) {
                    "tomorrow" -> today.plusDays(1)
                    "day after tomorrow" -> today.plusDays(2)
                    else -> today
                }
        } ?: take(weekday)?.let { m ->
            val target = weekdayNames.indexOf(m.groupValues[2].take(3).lowercase()) + 1
            val ahead = ((target - today.dayOfWeek) % 7 + 7) % 7
            val days = if (m.groupValues[1].equals("next", true) && ahead == 0) 7 else if (m.groupValues[1].equals("next", true)) ahead else ahead
            date = today.plusDays(days)
        }
        take(dayPart)?.let { if (it.groupValues[1].equals("evening", true)) evening = true }

        // --- time
        var startMin: Int? = null
        var endMin: Int? = null
        val range = take(rangeFrom) ?: take(rangeMeridiem)
        if (range != null) {
            val g = range.groupValues
            val startAm = g[3].ifEmpty { null }
            val endAm = g[6].ifEmpty { null }
            // "from 2 to 4pm": the start shares the end's am/pm unless that would put it after the end
            val sharedMeridiem = if (startAm == null && endAm != null && g[1].toInt() <= g[4].toInt()) endAm else startAm
            val s = hourToMinutes(g[1].toInt(), g[2], sharedMeridiem, evening, bareHoursPm)
            var e = hourToMinutes(g[4].toInt(), g[5], endAm, evening, bareHoursPm)
            if (e <= s && e + 12 * 60 < 24 * 60) e += 12 * 60
            startMin = s
            endMin = e
        } else {
            val single =
                take(noonMidnight)?.let { if (it.groupValues[1].equals("noon", true)) 12 * 60 else 0 }
                    ?: take(timeAt)?.let { hourToMinutes(it.groupValues[1].toInt(), it.groupValues[2], it.groupValues[3].ifEmpty { null }, evening, bareHoursPm) }
                    ?: take(timeMeridiem)?.let { hourToMinutes(it.groupValues[1].toInt(), it.groupValues[2], it.groupValues[3], evening, bareHoursPm) }
                    ?: take(timeColon)?.let { hourToMinutes(it.groupValues[1].toInt(), it.groupValues[2], null, evening, bareHoursPm) }
            startMin = single
        }

        val recognised = date != null || startMin != null
        if (!recognised) return QuickEvent(spaced.trim(), null, null, false, null)

        // --- location (only when a date or time was found, so "relax in the garden" stays a title)
        var place: String? = null
        location.find(rest)?.let { m ->
            place = m.groupValues[1].trim().trim(',', '.', ';').ifEmpty { null }
            rest = rest.substring(0, m.range.first) + " "
        }
        val title = cleanTitle(rest)

        if (startMin == null) {
            val d = date!!
            val start = d.toDateTimeAtStartOfDay(DateTimeZone.UTC).millis
            return QuickEvent(title, start, d.plusDays(1).toDateTimeAtStartOfDay(DateTimeZone.UTC).millis, true, place)
        }
        var day = date
        if (day == null) {
            day = today
            if (!minutesOnDay(day, startMin, zone).isAfter(now)) day = today.plusDays(1)
        }
        val start = minutesOnDay(day, startMin, zone)
        val end = if (endMin != null) minutesOnDay(day, endMin, zone) else start.plusMinutes(defaultMinutes)
        return QuickEvent(title, start.millis, end.millis, false, place)
    }

    private fun nextOccurrence(
        today: LocalDate,
        month: Int,
        day: Int,
    ): LocalDate {
        val safeDay = day.coerceIn(1, 28).let { if (day > 28) minOf(day, today.withMonthOfYear(month).dayOfMonth().maximumValue) else it }
        val thisYear = today.withDayOfMonth(1).withMonthOfYear(month).withDayOfMonth(safeDay)
        return if (thisYear.isBefore(today)) thisYear.plusYears(1) else thisYear
    }

    private fun minutesOnDay(
        day: LocalDate,
        minutes: Int,
        zone: DateTimeZone,
    ): DateTime = day.toDateTimeAtStartOfDay(zone).plusMinutes(minutes)

    /** Bare hours 1-6 are afternoon, 7-11 morning (evening after "tonight"/"evening"), 12 noon. */
    private fun hourToMinutes(
        hour: Int,
        minutes: String,
        meridiem: String?,
        evening: Boolean,
        bareHoursPm: Boolean = true,
    ): Int {
        val m = minutes.ifEmpty { "0" }.toInt().coerceIn(0, 59)
        val h =
            when (meridiem?.lowercase()) {
                "am" -> if (hour == 12) 0 else hour
                "pm" -> if (hour < 12) hour + 12 else hour
                else ->
                    when {
                        hour in 1..6 -> if (bareHoursPm) hour + 12 else hour
                        hour in 7..11 -> if (evening) hour + 12 else hour
                        else -> hour
                    }
            }
        return h.coerceIn(0, 23) * 60 + m
    }

    private fun cleanTitle(raw: String): String {
        var t = raw.replace(Regex("\\s+"), " ").trim()
        val edge = Regex("(?i)^(?:on|at|from|for|by|to|and|the)\\s+")
        val tail = Regex("(?i)\\s+(?:on|at|from|for|by|to|and|in|this|next)$")
        var changed = true
        while (changed) {
            val before = t
            t = t.trim(',', '.', ';', ':', '-', ' ')
            t = edge.replace(t, "")
            t = tail.replace(t, "")
            changed = t != before
        }
        return t.replaceFirstChar { it.uppercase() }
    }
}
