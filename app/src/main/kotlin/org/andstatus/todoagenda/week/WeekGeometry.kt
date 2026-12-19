package org.andstatus.todoagenda.week

/** An event reduced to what the week grid needs. Times are epoch millis. */
data class WeekEvent(
    val id: Long,
    val startMillis: Long,
    val endMillis: Long,
    val allDay: Boolean,
)

data class RectF(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/** A timed event clipped to one day. Minutes count from the start of that day. */
data class TimedBlock(
    val eventId: Long,
    val startMinute: Int,
    val endMinute: Int,
    val column: Int,
    val columnCount: Int,
    /** The part of an overnight event that began on the previous day (starts at 00:00 of this day) */
    val continuation: Boolean = false,
)

/** An all-day event over day columns [startDay, endDayExclusive), drawn in a lane of the all-day strip. */
data class AllDayBar(
    val eventId: Long,
    val startDay: Int,
    val endDayExclusive: Int,
    val lane: Int,
)

/**
 * Pure geometry for the week grid. No Android types, so it can be unit-tested on the JVM.
 *
 * Day boundaries are passed in by the caller (computed with the widget's time zone, so DST is the
 * caller's problem): a list of N+1 epoch millis, the start of each of N days followed by the end of the last.
 */
object WeekGeometry {
    private const val MINUTE = 60_000L
    private const val MINUTES_PER_DAY = 24 * 60

    /** Zero-length and very short events are laid out as if they lasted this long. */
    private const val MIN_LAYOUT_MINUTES = 15

    /** ISO day of week: Monday=1 ... Sunday=7. */
    fun daysFromWeekStart(
        isoDayOfWeek: Int,
        firstDayIso: Int,
    ): Int = ((isoDayOfWeek - firstDayIso) % 7 + 7) % 7

    /** ISO day of week (Monday=1..Sunday=7) of an epoch day (1970-01-01 = 0, a Thursday). */
    fun isoDayOfWeek(epochDay: Long): Int = (((epochDay + 3) % 7 + 7) % 7 + 1).toInt()

    /** Epoch day on which the week [offsetWeeks] weeks from the one containing [todayEpochDay] starts. */
    fun weekStartEpochDay(
        todayEpochDay: Long,
        firstDayIso: Int,
        offsetWeeks: Int,
    ): Long = todayEpochDay - daysFromWeekStart(isoDayOfWeek(todayEpochDay), firstDayIso) + 7L * offsetWeeks

    /** Offsets (0..6 from the first day of the week) of the day columns to show. */
    fun visibleOffsets(
        weekendsShown: Boolean,
        firstDayIso: Int,
    ): List<Int> =
        (0..6).filter { offset ->
            weekendsShown || ((firstDayIso - 1 + offset) % 7 + 1) < 6
        }

    private const val MIN_SPAN_HOURS = 4
    private const val EMPTY_START_HOUR = 9
    private const val EMPTY_END_HOUR = 17

    /**
     * Start and end hour (end exclusive, 0..24) of the grid, from the timed events: earliest start rounded down,
     * latest end rounded up. The continuation of an overnight event on the next day is ignored here, so a party
     * ending at 2 a.m. does not pull the whole week down to midnight (its first-day part still counts up to 24:00).
     * At least 4 hours; 9:00-17:00 when there are no timed events.
     */
    fun hourRange(
        events: List<WeekEvent>,
        dayStarts: List<Long>,
    ): Pair<Int, Int> {
        var start = Int.MAX_VALUE
        var end = Int.MIN_VALUE
        for (dayIndex in 0 until dayStarts.size - 1) {
            for (b in layoutTimed(events, dayStarts[dayIndex], dayStarts[dayIndex + 1])) {
                if (b.continuation) continue
                start = minOf(start, b.startMinute / 60)
                end = maxOf(end, (b.endMinute + 59) / 60)
            }
        }
        if (start == Int.MAX_VALUE) return EMPTY_START_HOUR to EMPTY_END_HOUR
        start = start.coerceIn(0, 23)
        end = end.coerceIn(start + 1, 24)
        val deficit = MIN_SPAN_HOURS - (end - start)
        if (deficit > 0) {
            start -= deficit / 2
            end += deficit - deficit / 2
            if (start < 0) {
                end -= start
                start = 0
            }
            if (end > 24) {
                start -= end - 24
                end = 24
            }
            start = maxOf(start, 0)
        }
        return start to end
    }

    /** Clips the timed events to one day and assigns overlap columns. Result is ordered by start. */
    fun layoutTimed(
        events: List<WeekEvent>,
        dayStart: Long,
        dayEnd: Long,
    ): List<TimedBlock> {
        val clipped =
            events
                .filter { !it.allDay && it.startMillis < dayEnd && maxOf(it.endMillis, it.startMillis + 1) > dayStart }
                .map { e ->
                    val s = (maxOf(e.startMillis, dayStart) - dayStart) / MINUTE
                    val en = (minOf(e.endMillis, dayEnd) - dayStart) / MINUTE
                    Triple(e.id, s.toInt().coerceIn(0, MINUTES_PER_DAY), en.toInt().coerceIn(0, MINUTES_PER_DAY)) to (e.startMillis < dayStart)
                }
                .sortedWith(compareBy({ it.first.second }, { -it.first.third }, { it.first.first }))

        val result = ArrayList<TimedBlock>(clipped.size)
        var clusterStart = 0
        var clusterEnd = Int.MIN_VALUE
        val columnEnds = ArrayList<Int>()

        fun closeCluster(until: Int) {
            for (i in clusterStart until until) {
                result[i] = result[i].copy(columnCount = columnEnds.size)
            }
        }

        for ((triple, cont) in clipped) {
            val (id, s, en) = triple
            val layoutEnd = maxOf(en, s + MIN_LAYOUT_MINUTES)
            if (s >= clusterEnd) {
                closeCluster(result.size)
                clusterStart = result.size
                columnEnds.clear()
                clusterEnd = Int.MIN_VALUE
            }
            var column = columnEnds.indexOfFirst { it <= s }
            if (column < 0) {
                column = columnEnds.size
                columnEnds.add(layoutEnd)
            } else {
                columnEnds[column] = layoutEnd
            }
            clusterEnd = maxOf(clusterEnd, layoutEnd)
            result.add(TimedBlock(id, s, en, column, 1, cont))
        }
        closeCluster(result.size)
        return result
    }

    /**
     * A week event in local time. The calendar provider stores an all-day event as UTC midnights, which in a
     * zone west of UTC fall on the evening before and so touch two local days; those are moved to the same
     * calendar dates at local midnight. Timed events are unchanged.
     */
    fun weekEvent(
        id: Long,
        startMillis: Long,
        endMillis: Long,
        allDay: Boolean,
        zone: org.joda.time.DateTimeZone,
    ): WeekEvent {
        if (!allDay) return WeekEvent(id, startMillis, endMillis, false)
        fun local(millis: Long) =
            org.joda.time.DateTime(millis, org.joda.time.DateTimeZone.UTC).toLocalDate().toDateTimeAtStartOfDay(zone).millis
        return WeekEvent(id, local(startMillis), local(endMillis), true)
    }

    /** All-day events as bars over day columns, clipped to the week, with lanes so overlapping bars do not collide. */
    fun allDayBars(
        events: List<WeekEvent>,
        dayStarts: List<Long>,
    ): List<AllDayBar> {
        val days = dayStarts.size - 1
        if (days <= 0) return emptyList()
        val bars =
            events
                .filter { it.allDay }
                .mapNotNull { e ->
                    val end = maxOf(e.endMillis, e.startMillis + 1)
                    var first = -1
                    var last = -1
                    for (i in 0 until days) {
                        if (dayStarts[i] < end && dayStarts[i + 1] > e.startMillis) {
                            if (first < 0) first = i
                            last = i
                        }
                    }
                    if (first < 0) null else Triple(e.id, first, last + 1)
                }
                .sortedWith(compareBy({ it.second }, { -it.third }, { it.first }))

        val laneEnds = ArrayList<Int>()
        return bars.map { (id, s, en) ->
            var lane = laneEnds.indexOfFirst { it <= s }
            if (lane < 0) {
                lane = laneEnds.size
                laneEnds.add(en)
            } else {
                laneEnds[lane] = en
            }
            AllDayBar(id, s, en, lane)
        }
    }

    fun laneCount(bars: List<AllDayBar>): Int = if (bars.isEmpty()) 0 else bars.maxOf { it.lane } + 1

    /** Y of a minute of the day, or null if it is outside the shown hours. */
    fun minuteToY(
        minute: Int,
        startHour: Int,
        endHour: Int,
        gridTop: Float,
        gridHeight: Float,
    ): Float? {
        val from = startHour * 60
        val to = endHour * 60
        if (minute < from || minute > to) return null
        return gridTop + (minute - from).toFloat() / (to - from) * gridHeight
    }

    /** Rectangle of a block, clamped to the shown hours; null if it lies entirely outside them. */
    fun blockRectOrNull(
        block: TimedBlock,
        startHour: Int,
        endHour: Int,
        colLeft: Float,
        colWidth: Float,
        gridTop: Float,
        gridHeight: Float,
        minHeight: Float,
    ): RectF? {
        val from = startHour * 60
        val to = endHour * 60
        if (block.endMinute <= from && block.startMinute < from) return null
        if (block.startMinute >= to) return null
        val s = block.startMinute.coerceIn(from, to)
        val e = block.endMinute.coerceIn(from, to)
        val top = gridTop + (s - from).toFloat() / (to - from) * gridHeight
        var bottom = gridTop + (e - from).toFloat() / (to - from) * gridHeight
        if (bottom - top < minHeight) bottom = minOf(top + minHeight, gridTop + gridHeight)
        val w = colWidth / block.columnCount
        val left = colLeft + w * block.column
        return RectF(left, top, left + w, bottom)
    }

    fun blockRect(
        block: TimedBlock,
        startHour: Int,
        endHour: Int,
        colLeft: Float,
        colWidth: Float,
        gridTop: Float,
        gridHeight: Float,
        minHeight: Float,
    ): RectF =
        blockRectOrNull(block, startHour, endHour, colLeft, colWidth, gridTop, gridHeight, minHeight)
            ?: RectF(colLeft, gridTop, colLeft, gridTop)

    /** Label every n-th hour so labels are at least [minPixelsPerLabel] apart. */
    fun hourLabelStep(
        pixelsPerHour: Float,
        minPixelsPerLabel: Float,
    ): Int {
        if (pixelsPerHour <= 0f) return 24
        return kotlin.math.ceil(minPixelsPerLabel / pixelsPerHour - 1e-4f).toInt().coerceIn(1, 24)
    }

    /** Shrinks a rectangle by [horizontal] and [vertical] on each side, collapsing to its centre instead of inverting. */
    fun inset(
        r: RectF,
        horizontal: Float,
        vertical: Float,
    ): RectF {
        val cx = (r.left + r.right) / 2f
        val cy = (r.top + r.bottom) / 2f
        val halfW = maxOf(0f, (r.right - r.left) / 2f - horizontal)
        val halfH = maxOf(0f, (r.bottom - r.top) / 2f - vertical)
        return RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
    }
}
