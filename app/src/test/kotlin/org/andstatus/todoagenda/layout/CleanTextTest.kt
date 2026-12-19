package org.andstatus.todoagenda.layout

import io.kotest.matchers.shouldBe
import org.joda.time.DateTime
import org.joda.time.DateTimeZone
import org.junit.jupiter.api.Test

class CleanTextTest {
    private val zone = DateTimeZone.forID("America/Toronto")

    private fun at(
        day: Int,
        hour: Int,
        minute: Int = 0,
    ) = DateTime(2026, 12, day, hour, minute, zone)

    // Stand-ins for the locale-aware Android formatters, so the tests check the logic only.
    private val time: (DateTime) -> String = { "%d:%02d".format(it.hourOfDay, it.minuteOfHour) }
    private val date: (DateTime) -> String = { "Dec ${it.dayOfMonth}" }

    private fun range(
        start: DateTime,
        end: DateTime?,
        allDay: Boolean = false,
        showEndTime: Boolean = true,
    ) = CleanText.timeRange(start, end, allDay, showEndTime, time, date)

    // --- time range

    @Test
    fun singleDayEventShowsStartAndEndJoinedByAnEnDash() {
        range(at(19, 12, 30), at(19, 13, 30)) shouldBe "12:30 – 13:30"
    }

    @Test
    fun allDayEventHasNoTimeLine() {
        range(at(19, 0), at(20, 0), allDay = true) shouldBe ""
    }

    @Test
    fun eventEndingAtMidnightShowsTimesOnly() {
        range(at(19, 19), at(20, 0)) shouldBe "19:00 – 0:00"
    }

    @Test
    fun eventCrossingMidnightUnderADayShowsItsRealRangeWithoutDates() {
        range(at(19, 22), at(20, 2)) shouldBe "22:00 – 2:00"
    }

    @Test
    fun eventLastingADayOrMoreShowsDatesOnBothEnds() {
        range(at(19, 19), at(21, 11)) shouldBe "Dec 19, 19:00 – Dec 21, 11:00"
    }

    @Test
    fun endTimeHiddenWhenTheSettingIsOff() {
        range(at(19, 12, 30), at(19, 13, 30), showEndTime = false) shouldBe "12:30"
    }

    @Test
    fun zeroLengthOrOpenEndedEventShowsStartOnly() {
        range(at(19, 9), at(19, 9)) shouldBe "9:00"
        range(at(19, 9), null) shouldBe "9:00"
    }

    // --- day header

    private fun header(
        day: DateTime,
        now: DateTime = at(19, 10),
    ) = CleanText.dayHeader(day, now, "Today", "Tomorrow", "Yesterday") { "Monday, December ${it.dayOfMonth}" }

    @Test
    fun dayHeaderSaysTodayAndTomorrow() {
        header(at(19, 0)) shouldBe "Today"
        header(at(20, 0)) shouldBe "Tomorrow"
        header(at(18, 0)) shouldBe "Yesterday"
    }

    @Test
    fun dayHeaderFallsBackToTheFullDate() {
        header(at(21, 0)) shouldBe "Monday, December 21"
    }

    @Test
    fun dayHeaderCountsCalendarDaysNotHours() {
        // 23:30 today to 00:10 tomorrow is under an hour, and still "Tomorrow".
        header(at(20, 0, 10), now = at(19, 23, 30)) shouldBe "Tomorrow"
        // Early this morning is still today, late in the evening.
        header(at(19, 0), now = at(19, 23, 59)) shouldBe "Today"
    }

    @Test
    fun dayHeaderUsesTheDatesZoneForNow() {
        // "now" in UTC is already Dec 20, but in Toronto it is still Dec 19 evening.
        val nowUtc = at(19, 21).withZone(DateTimeZone.UTC)
        header(at(19, 0), now = nowUtc) shouldBe "Today"
    }

    // --- secondary text colours

    @Test
    fun withAlphaScalesTheColoursOwnAlphaAndKeepsItsRgb() {
        CleanText.withAlpha(0xFFFFFFFF.toInt(), 0.70f) shouldBe 0xB3FFFFFF.toInt()
        CleanText.withAlpha(0xFF123456.toInt(), 0.55f) shouldBe 0x8C123456.toInt()
        // A colour the user already made translucent gets lighter still, not reset to opaque.
        CleanText.withAlpha(0x80FFFFFF.toInt(), 0.5f) shouldBe 0x40FFFFFF
    }

    @Test
    fun withAlphaClampsTheFraction() {
        CleanText.withAlpha(0xFF000000.toInt(), 2f) shouldBe 0xFF000000.toInt()
        CleanText.withAlpha(0xFF000000.toInt(), -1f) shouldBe 0
    }
}
