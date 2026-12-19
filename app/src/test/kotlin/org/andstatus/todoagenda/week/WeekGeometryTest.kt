package org.andstatus.todoagenda.week

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class WeekGeometryTest {
    private val min = 60_000L
    private val hour = 60 * min
    private val day = 24 * hour

    /** Seven consecutive days starting at t=0 (boundaries: 8 values) */
    private val dayStarts = (0..7).map { it * day }

    private fun timed(id: Long, dayIndex: Int, fromMin: Int, toMin: Int) =
        WeekEvent(id, dayIndex * day + fromMin * min, dayIndex * day + toMin * min, false)

    // --- week boundaries

    @Test
    fun daysFromWeekStartIsZeroOnTheFirstDay() {
        // ISO: Monday=1 ... Sunday=7
        WeekGeometry.daysFromWeekStart(isoDayOfWeek = 1, firstDayIso = 1) shouldBe 0
        WeekGeometry.daysFromWeekStart(isoDayOfWeek = 7, firstDayIso = 1) shouldBe 6
    }

    @Test
    fun daysFromWeekStartWrapsForSundayFirstWeeks() {
        WeekGeometry.daysFromWeekStart(isoDayOfWeek = 7, firstDayIso = 7) shouldBe 0
        WeekGeometry.daysFromWeekStart(isoDayOfWeek = 1, firstDayIso = 7) shouldBe 1
        WeekGeometry.daysFromWeekStart(isoDayOfWeek = 6, firstDayIso = 7) shouldBe 6
    }

    @Test
    fun visibleOffsetsAreAllSevenWithWeekends() {
        WeekGeometry.visibleOffsets(weekendsShown = true, firstDayIso = 1) shouldBe listOf(0, 1, 2, 3, 4, 5, 6)
    }

    @Test
    fun visibleOffsetsDropSaturdayAndSunday() {
        // Monday-first: Sat=5, Sun=6
        WeekGeometry.visibleOffsets(weekendsShown = false, firstDayIso = 1) shouldBe listOf(0, 1, 2, 3, 4)
        // Sunday-first: Sun=0, Sat=6
        WeekGeometry.visibleOffsets(weekendsShown = false, firstDayIso = 7) shouldBe listOf(1, 2, 3, 4, 5)
        // Saturday-first: Sat=0, Sun=1
        WeekGeometry.visibleOffsets(weekendsShown = false, firstDayIso = 6) shouldBe listOf(2, 3, 4, 5, 6)
    }

    // --- hour range (automatic)

    @Test
    fun hourRangeFollowsTheEventsRoundedToWholeHours() {
        val events = listOf(timed(1, 0, 9 * 60 + 30, 11 * 60), timed(2, 3, 14 * 60, 16 * 60 + 15))
        WeekGeometry.hourRange(events, dayStarts) shouldBe (9 to 17)
    }

    @Test
    fun hourRangeIgnoresAllDayEvents() {
        val events = listOf(WeekEvent(1, 0, day, true), timed(2, 1, 10 * 60, 13 * 60))
        WeekGeometry.hourRange(events, dayStarts) shouldBe (10 to 14)
    }

    @Test
    fun emptyWeekShowsNineToFive() {
        WeekGeometry.hourRange(emptyList(), dayStarts) shouldBe (9 to 17)
        WeekGeometry.hourRange(listOf(WeekEvent(1, 0, day, true)), dayStarts) shouldBe (9 to 17)
    }

    @Test
    fun minimumSpanIsFourHoursExtendedAroundTheEvent() {
        // 12:00-13:00 => 1 h, needs 3 more: 1 below, 2 above... split evenly with the extra hour going up
        val r = WeekGeometry.hourRange(listOf(timed(1, 0, 12 * 60, 13 * 60)), dayStarts)
        (r.second - r.first) shouldBe 4
        (r.first <= 12 && r.second >= 13) shouldBe true
    }

    @Test
    fun minimumSpanIsShiftedInsideTheDayAtTheEdges() {
        WeekGeometry.hourRange(listOf(timed(1, 0, 23 * 60, 24 * 60)), dayStarts) shouldBe (20 to 24)
        WeekGeometry.hourRange(listOf(timed(1, 0, 0, 30)), dayStarts) shouldBe (0 to 4)
    }

    @Test
    fun overnightContinuationDoesNotStretchTheRangeToMidnight() {
        // 21:00 on day 0 until 02:00 on day 1, plus a 10:00-12:00 event on day 1
        val party = WeekEvent(1, 21 * hour, day + 2 * hour, false)
        val lunch = timed(2, 1, 10 * 60, 12 * 60)
        // party counts on day 0 up to midnight (21..24), continuation on day 1 is ignored
        WeekGeometry.hourRange(listOf(party, lunch), dayStarts) shouldBe (10 to 24)
    }

    @Test
    fun overnightContinuationAloneLeavesTheRangeToTheFirstDaySegment() {
        val party = WeekEvent(1, 22 * hour, day + 2 * hour, false)
        WeekGeometry.hourRange(listOf(party), dayStarts) shouldBe (20 to 24)
    }

    @Test
    fun anEventStartingAfterMidnightOnItsOwnDayCounts() {
        val flight = timed(1, 2, 60, 3 * 60)
        val lunch = timed(2, 2, 12 * 60, 13 * 60)
        WeekGeometry.hourRange(listOf(flight, lunch), dayStarts) shouldBe (1 to 13)
    }

    @Test
    fun layoutMarksContinuationSegments() {
        val party = WeekEvent(1, 22 * hour, day + 2 * hour, false)
        WeekGeometry.layoutTimed(listOf(party), dayStarts[0], dayStarts[1]).single().continuation shouldBe false
        WeekGeometry.layoutTimed(listOf(party), dayStarts[1], dayStarts[2]).single().continuation shouldBe true
    }

    @Test
    fun continuationOutsideTheRangeIsNotDrawnAndInsideIsClipped() {
        val cont = TimedBlock(1, startMinute = 0, endMinute = 2 * 60, column = 0, columnCount = 1, continuation = true)
        WeekGeometry.blockRectOrNull(cont, 10, 24, 0f, 100f, 0f, 1400f, 0f) shouldBe null
        val inside = WeekGeometry.blockRectOrNull(cont, 0, 4, 0f, 100f, 0f, 400f, 0f)
        (inside!!.top to inside.bottom) shouldBe (0f to 200f)
    }

    // --- overlap columns

    @Test
    fun separateEventsEachUseTheFullWidth() {
        val blocks =
            WeekGeometry.layoutTimed(
                listOf(timed(1, 0, 540, 600), timed(2, 0, 600, 660)),
                dayStarts[0],
                dayStarts[1],
            )
        blocks.map { it.column to it.columnCount } shouldBe listOf(0 to 1, 0 to 1)
    }

    @Test
    fun overlappingEventsShareColumns() {
        val blocks =
            WeekGeometry.layoutTimed(
                listOf(timed(1, 0, 540, 660), timed(2, 0, 600, 720)),
                dayStarts[0],
                dayStarts[1],
            )
        blocks.map { it.eventId to (it.column to it.columnCount) } shouldBe
            listOf(1L to (0 to 2), 2L to (1 to 2))
    }

    @Test
    fun aFreedColumnIsReusedWithinACluster() {
        // 1: 9-12, 2: 9:30-10, 3: 10-11 overlaps 1 only (2 ended) so reuses column 1
        val blocks =
            WeekGeometry.layoutTimed(
                listOf(timed(1, 0, 540, 720), timed(2, 0, 570, 600), timed(3, 0, 600, 660)),
                dayStarts[0],
                dayStarts[1],
            )
        blocks.associate { it.eventId to it.column } shouldBe mapOf(1L to 0, 2L to 1, 3L to 1)
        blocks.all { it.columnCount == 2 } shouldBe true
    }

    @Test
    fun aLaterClusterDoesNotInheritAnEarlierClustersColumnCount() {
        val blocks =
            WeekGeometry.layoutTimed(
                listOf(timed(1, 0, 540, 600), timed(2, 0, 540, 600), timed(3, 0, 720, 780)),
                dayStarts[0],
                dayStarts[1],
            )
        blocks.first { it.eventId == 3L }.columnCount shouldBe 1
        blocks.first { it.eventId == 1L }.columnCount shouldBe 2
    }

    @Test
    fun zeroLengthEventsStillGetARowAndOverlapNeighbours() {
        val blocks =
            WeekGeometry.layoutTimed(
                listOf(timed(1, 0, 600, 600), timed(2, 0, 605, 650)),
                dayStarts[0],
                dayStarts[1],
            )
        blocks.all { it.columnCount == 2 } shouldBe true
    }

    @Test
    fun eventsCrossingMidnightAreClippedToTheDay() {
        // 22:00 on day 0 to 02:00 on day 1
        val e = WeekEvent(1, 22 * hour, day + 2 * hour, false)
        val day0 = WeekGeometry.layoutTimed(listOf(e), dayStarts[0], dayStarts[1])
        val day1 = WeekGeometry.layoutTimed(listOf(e), dayStarts[1], dayStarts[2])
        (day0.single().startMinute to day0.single().endMinute) shouldBe (22 * 60 to 24 * 60)
        (day1.single().startMinute to day1.single().endMinute) shouldBe (0 to 2 * 60)
    }

    @Test
    fun eventsOutsideTheDayAreDropped() {
        val blocks = WeekGeometry.layoutTimed(listOf(timed(1, 3, 540, 600)), dayStarts[0], dayStarts[1])
        blocks shouldBe emptyList()
    }

    @Test
    fun allDayEventsAreNotInTheTimeGrid() {
        val blocks = WeekGeometry.layoutTimed(listOf(WeekEvent(1, 0, day, true)), dayStarts[0], dayStarts[1])
        blocks shouldBe emptyList()
    }

    // --- all-day strip

    @Test
    fun allDayBarSpansItsDays() {
        val bars = WeekGeometry.allDayBars(listOf(WeekEvent(1, day, 3 * day, true)), dayStarts)
        bars shouldBe listOf(AllDayBar(1, startDay = 1, endDayExclusive = 3, lane = 0))
    }

    @Test
    fun allDayBarIsClippedToTheWeek() {
        val bars = WeekGeometry.allDayBars(listOf(WeekEvent(1, -2 * day, 2 * day, true)), dayStarts)
        bars shouldBe listOf(AllDayBar(1, 0, 2, 0))
        val bars2 = WeekGeometry.allDayBars(listOf(WeekEvent(2, 6 * day, 10 * day, true)), dayStarts)
        bars2 shouldBe listOf(AllDayBar(2, 6, 7, 0))
    }

    @Test
    fun allDayBarsOutsideTheWeekAreDropped() {
        WeekGeometry.allDayBars(listOf(WeekEvent(1, 8 * day, 9 * day, true)), dayStarts) shouldBe emptyList()
        // ends exactly when the week starts
        WeekGeometry.allDayBars(listOf(WeekEvent(2, -day, 0, true)), dayStarts) shouldBe emptyList()
    }

    @Test
    fun overlappingAllDayBarsUseSeparateLanes() {
        val bars =
            WeekGeometry.allDayBars(
                listOf(WeekEvent(1, 0, 3 * day, true), WeekEvent(2, day, 2 * day, true), WeekEvent(3, 3 * day, 4 * day, true)),
                dayStarts,
            )
        bars.associate { it.eventId to it.lane } shouldBe mapOf(1L to 0, 2L to 1, 3L to 0)
    }

    @Test
    fun timedEventsAreNotInTheAllDayStrip() {
        WeekGeometry.allDayBars(listOf(timed(1, 0, 540, 600)), dayStarts) shouldBe emptyList()
    }

    @Test
    fun laneCountIsOneMoreThanTheHighestLane() {
        WeekGeometry.laneCount(emptyList()) shouldBe 0
        WeekGeometry.laneCount(listOf(AllDayBar(1, 0, 1, 0), AllDayBar(2, 0, 1, 2))) shouldBe 3
    }

    // --- rectangles

    @Test
    fun blockRectMapsTimeToPixels() {
        // hours 6..22 => 16h over 1600 px => 100 px/hour. Block 9:00-10:30 in a single column.
        val block = TimedBlock(1, startMinute = 540, endMinute = 630, column = 0, columnCount = 1)
        val r = WeekGeometry.blockRect(block, 6, 22, colLeft = 50f, colWidth = 100f, gridTop = 20f, gridHeight = 1600f, minHeight = 0f)
        r shouldBe RectF(50f, 320f, 150f, 470f)
    }

    @Test
    fun blockRectSplitsTheColumnWidth() {
        val block = TimedBlock(1, 540, 600, column = 1, columnCount = 2)
        val r = WeekGeometry.blockRect(block, 6, 22, 0f, 100f, 0f, 1600f, 0f)
        (r.left to r.right) shouldBe (50f to 100f)
    }

    @Test
    fun blockRectIsClampedToTheVisibleHours() {
        val block = TimedBlock(1, startMinute = 4 * 60, endMinute = 23 * 60, column = 0, columnCount = 1)
        val r = WeekGeometry.blockRect(block, 6, 22, 0f, 100f, 0f, 1600f, 0f)
        (r.top to r.bottom) shouldBe (0f to 1600f)
    }

    @Test
    fun blockRectKeepsAMinimumHeight() {
        val block = TimedBlock(1, 540, 545, column = 0, columnCount = 1)
        val r = WeekGeometry.blockRect(block, 6, 22, 0f, 100f, 0f, 1600f, minHeight = 30f)
        (r.bottom - r.top) shouldBe 30f
    }

    @Test
    fun blockRectForAnEventFullyOutsideTheRangeIsNull() {
        val block = TimedBlock(1, startMinute = 60, endMinute = 120, column = 0, columnCount = 1)
        WeekGeometry.blockRectOrNull(block, 6, 22, 0f, 100f, 0f, 1600f, 0f) shouldBe null
    }

    @Test
    fun nowLineYIsProportionalOrNullOutsideTheRange() {
        // 12:00, hours 6..22 over 1600 => (12-6)/16*1600 = 600
        WeekGeometry.minuteToY(12 * 60, 6, 22, gridTop = 0f, gridHeight = 1600f) shouldBe 600f
        WeekGeometry.minuteToY(3 * 60, 6, 22, 0f, 1600f) shouldBe null
        WeekGeometry.minuteToY(23 * 60, 6, 22, 0f, 1600f) shouldBe null
    }

    // --- week navigation (epoch days: 1970-01-01 = 0, a Thursday)

    private val sat20261219 = 20806L

    @Test
    fun isoDayOfWeekFromEpochDay() {
        WeekGeometry.isoDayOfWeek(0) shouldBe 4
        WeekGeometry.isoDayOfWeek(sat20261219) shouldBe 6
        WeekGeometry.isoDayOfWeek(20801) shouldBe 1
        WeekGeometry.isoDayOfWeek(-1) shouldBe 3
    }

    @Test
    fun weekStartForMondayFirst() {
        WeekGeometry.weekStartEpochDay(sat20261219, firstDayIso = 1, offsetWeeks = 0) shouldBe 20801L
    }

    @Test
    fun weekStartForSundayFirst() {
        WeekGeometry.weekStartEpochDay(sat20261219, firstDayIso = 7, offsetWeeks = 0) shouldBe 20800L
    }

    @Test
    fun weekStartMovesBySevenDaysPerOffsetAcrossAYearBoundary() {
        // Dec 28 2026 starts the week that ends on Jan 3 2027
        WeekGeometry.weekStartEpochDay(sat20261219, 1, 2) shouldBe 20815L
        WeekGeometry.weekStartEpochDay(sat20261219, 1, -2) shouldBe 20787L
    }

    @Test
    fun aDayOnTheFirstDayOfTheWeekStartsItsOwnWeek() {
        WeekGeometry.weekStartEpochDay(20801, 1, 0) shouldBe 20801L
        WeekGeometry.weekStartEpochDay(20800, 1, 0) shouldBe 20794L
    }

    @Test
    fun dstChangeDoesNotMatterBecauseDaysAreCounted() {
        // 2026-03-08 (US spring forward) is a Sunday; Sunday-first week starts that day
        WeekGeometry.weekStartEpochDay(20520, 7, 0) shouldBe 20520L
        WeekGeometry.weekStartEpochDay(20520, 7, 1) shouldBe 20527L
    }

    // --- visual helpers

    @Test
    fun hourLabelsEveryHourWhenThereIsRoom() {
        WeekGeometry.hourLabelStep(pixelsPerHour = 20f, minPixelsPerLabel = 18f) shouldBe 1
        WeekGeometry.hourLabelStep(18f, 18f) shouldBe 1
    }

    @Test
    fun hourLabelsEverySecondHourWhenCrowded() {
        WeekGeometry.hourLabelStep(pixelsPerHour = 12f, minPixelsPerLabel = 18f) shouldBe 2
    }

    @Test
    fun hourLabelStepGrowsForVeryTightGrids() {
        WeekGeometry.hourLabelStep(5f, 18f) shouldBe 4
        WeekGeometry.hourLabelStep(0f, 18f) shouldBe 24
    }

    @Test
    fun insetShrinksARectangleOnEachSide() {
        WeekGeometry.inset(RectF(0f, 0f, 100f, 50f), horizontal = 2f, vertical = 1f) shouldBe RectF(2f, 1f, 98f, 49f)
    }

    @Test
    fun insetNeverInvertsASmallRectangle() {
        val r = WeekGeometry.inset(RectF(0f, 0f, 3f, 2f), horizontal = 5f, vertical = 5f)
        (r.right >= r.left && r.bottom >= r.top) shouldBe true
        ((r.left + r.right) / 2f) shouldBe 1.5f
        ((r.top + r.bottom) / 2f) shouldBe 1f
    }

    /** Android stores all-day events as UTC midnights; in Toronto that is 7 p.m. the evening before. */
    @Test
    fun allDayEventFromUtcMidnightsCoversOneLocalDay() {
        val zone = org.joda.time.DateTimeZone.forID("America/Toronto")
        val utc = org.joda.time.DateTimeZone.UTC
        // Week Sunday 20 to Saturday 26 December 2026, local midnights
        val dayStarts = (0..7).map { org.joda.time.DateTime(2026, 12, 20, 0, 0, zone).plusDays(it).millis }
        // An all-day event on Monday 21 December, as the calendar provider stores it
        val start = org.joda.time.DateTime(2026, 12, 21, 0, 0, utc).millis
        val end = org.joda.time.DateTime(2026, 12, 22, 0, 0, utc).millis
        val event = WeekGeometry.weekEvent(7L, start, end, true, zone)
        val bars = WeekGeometry.allDayBars(listOf(event), dayStarts)
        bars.size shouldBe 1
        bars[0].startDay shouldBe 1
        bars[0].endDayExclusive shouldBe 2
    }

    @Test
    fun timedEventMillisAreUnchanged() {
        val zone = org.joda.time.DateTimeZone.forID("America/Toronto")
        val e = WeekGeometry.weekEvent(8L, 1000L, 2000L, false, zone)
        e.startMillis shouldBe 1000L
        e.endMillis shouldBe 2000L
    }
}
