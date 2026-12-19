package org.andstatus.todoagenda.quickadd

import io.kotest.matchers.shouldBe
import org.joda.time.DateTime
import org.joda.time.DateTimeZone
import org.junit.jupiter.api.Test

class QuickEventParserTest {
    private val zone = DateTimeZone.forID("America/Toronto")

    /** Saturday 19 December 2026, 10:00 */
    private val now = DateTime(2026, 12, 19, 10, 0, zone)

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int = 0) = DateTime(y, m, d, h, min, zone).millis

    private fun utcDay(y: Int, m: Int, d: Int) = DateTime(y, m, d, 0, 0, DateTimeZone.UTC).millis

    private fun parse(text: String) = QuickEventParser.parse(text, now)

    @Test
    fun bareHourOneMeansOneInTheAfternoon() {
        val r = parse("lunch with Sam tomorrow at 1")
        r.title shouldBe "Lunch with Sam"
        r.startMillis shouldBe at(2026, 12, 20, 13)
        r.endMillis shouldBe at(2026, 12, 20, 14)
        r.allDay shouldBe false
        r.location shouldBe null
    }

    @Test
    fun explicitAmIsHonoured() {
        val r = parse("coffee tomorrow at 1 am")
        r.startMillis shouldBe at(2026, 12, 20, 1)
    }

    @Test
    fun weekdayWithPm() {
        val r = parse("Friday 3pm")
        r.startMillis shouldBe at(2026, 12, 25, 15)
        r.title shouldBe ""
    }

    @Test
    fun monthDayWithMinutes() {
        val r = parse("Dec 23 at 10:30")
        r.startMillis shouldBe at(2026, 12, 23, 10, 30)
        r.endMillis shouldBe at(2026, 12, 23, 11, 30)
    }

    @Test
    fun monthDayWithOrdinalAndLongName() {
        parse("party December 23rd at 8 pm").startMillis shouldBe at(2026, 12, 23, 20)
    }

    @Test
    fun aMonthDayAlreadyPastMeansNextYear() {
        parse("flight Jan 5 at 9 am").startMillis shouldBe at(2027, 1, 5, 9)
    }

    @Test
    fun dateWithNoTimeIsAllDayInUtcMidnights() {
        val r = parse("next Tuesday")
        r.allDay shouldBe true
        r.startMillis shouldBe utcDay(2026, 12, 22)
        r.endMillis shouldBe utcDay(2026, 12, 23)
    }

    @Test
    fun allDayKeepsTheRestAsTitle() {
        val r = parse("Dec 25 Christmas")
        r.allDay shouldBe true
        r.title shouldBe "Christmas"
        r.startMillis shouldBe utcDay(2026, 12, 25)
    }

    @Test
    fun fromToSetsTheEnd() {
        val r = parse("dentist from 2 to 4 tomorrow")
        r.title shouldBe "Dentist"
        r.startMillis shouldBe at(2026, 12, 20, 14)
        r.endMillis shouldBe at(2026, 12, 20, 16)
    }

    @Test
    fun fromToCrossingNoonKeepsTheEndAfterTheStart() {
        val r = parse("workshop from 10 to 2 on Monday")
        r.startMillis shouldBe at(2026, 12, 21, 10)
        r.endMillis shouldBe at(2026, 12, 21, 14)
        r.title shouldBe "Workshop"
    }

    @Test
    fun noEndMeansOneHour() {
        val r = parse("call Sam tomorrow at 9 am")
        (r.endMillis!! - r.startMillis!!) shouldBe 3_600_000L
    }

    @Test
    fun noonIsRecognised() {
        parse("lunch Friday at noon").startMillis shouldBe at(2026, 12, 25, 12)
    }

    @Test
    fun aTimeAloneThatHasPassedMeansTomorrow() {
        // 7 means 7 a.m., which is before the 10:00 "now"
        parse("call mom at 7").startMillis shouldBe at(2026, 12, 20, 7)
    }

    @Test
    fun aTimeAloneStillAheadMeansToday() {
        parse("gym at 5").startMillis shouldBe at(2026, 12, 19, 17)
    }

    @Test
    fun tonightMakesBareHoursEvening() {
        parse("dinner tonight at 8").startMillis shouldBe at(2026, 12, 19, 20)
    }

    @Test
    fun locationAfterInIsExtracted() {
        val r = parse("meeting tomorrow at 3 in the boardroom")
        r.title shouldBe "Meeting"
        r.location shouldBe "the boardroom"
        r.startMillis shouldBe at(2026, 12, 20, 15)
    }

    @Test
    fun locationAfterASecondAtIsExtracted() {
        val r = parse("lunch at Cafe Nero tomorrow at 1")
        r.title shouldBe "Lunch"
        r.location shouldBe "Cafe Nero"
        r.startMillis shouldBe at(2026, 12, 20, 13)
    }

    @Test
    fun theAtBeforeATimeIsNotALocation() {
        parse("standup tomorrow at 9 am").location shouldBe null
    }

    @Test
    fun nothingRecognisedKeepsTheWholeTextAsTheTitle() {
        val r = parse("Buy milk")
        r.title shouldBe "Buy milk"
        r.startMillis shouldBe null
        r.endMillis shouldBe null
        r.location shouldBe null
        r.allDay shouldBe false
    }

    @Test
    fun aPlaceWithoutADateOrTimeIsNotSplitOff() {
        val r = parse("relax in the garden")
        r.title shouldBe "relax in the garden"
        r.location shouldBe null
    }

    @Test
    fun spokenDotsInPmAreUnderstood() {
        parse("yoga tomorrow at 6 p.m.").startMillis shouldBe at(2026, 12, 20, 18)
    }

    @Test
    fun startSharesTheEndsPmWhenItFits() {
        val r = parse("meeting from 9 to 11am tomorrow")
        r.startMillis shouldBe at(2026, 12, 20, 9)
        r.endMillis shouldBe at(2026, 12, 20, 11)
        val r2 = parse("workshop from 11 to 1pm tomorrow")
        r2.startMillis shouldBe at(2026, 12, 20, 11)
        r2.endMillis shouldBe at(2026, 12, 20, 13)
    }

    /** Spellings speech recognition produces for "Monday at 3 p.m." (Monday 21 December 2026). */
    private fun assertMondayThreePm(text: String) {
        val r = parse(text)
        r.startMillis shouldBe at(2026, 12, 21, 15)
        r.location shouldBe null
        r.title shouldBe "Test event"
    }

    @Test fun spokenPmWithDots() = assertMondayThreePm("test event Monday at 3 p.m.")

    @Test fun spokenPmUppercase() = assertMondayThreePm("Test event Monday at 3 PM")

    @Test fun spokenPmWithMinutes() = assertMondayThreePm("test event Monday at 3:00 p.m.")

    @Test fun spokenPmNarrowNoBreakSpace() = assertMondayThreePm("test event Monday at 3\u202Fp.m.")

    @Test fun spokenPmNoBreakSpace() = assertMondayThreePm("test event Monday at 3\u00A0p.m.")

    @Test fun spokenPmWithoutAt() = assertMondayThreePm("test event Monday 3 p.m.")

    @Test fun spokenPmTrailingDotMissing() = assertMondayThreePm("test event Monday at 3 p.m")

    /** FUTO's recognizer writes times as words. Tuesday 22 December 2026. */
    @Test
    fun spokenNumberWordTimeAndLocation() {
        val r = parse("Test event Tuesday at four p.m. at cafe September surf.")
        r.startMillis shouldBe at(2026, 12, 22, 16)
        r.location shouldBe "cafe September surf"
        r.title shouldBe "Test event"
    }

    @Test
    fun spokenNumberWordsWithMinutes() {
        parse("call Tuesday at four thirty p.m.").startMillis shouldBe at(2026, 12, 22, 16, 30)
        parse("call Tuesday at eleven fifteen a.m.").startMillis shouldBe at(2026, 12, 22, 11, 15)
        parse("call Tuesday at nine forty-five").startMillis shouldBe at(2026, 12, 22, 9, 45)
    }

    @Test
    fun spokenNumberWordAfterAtWithoutMeridiem() {
        parse("lunch tomorrow at one").startMillis shouldBe at(2026, 12, 20, 13)
        parse("drinks tomorrow at five o'clock").startMillis shouldBe at(2026, 12, 20, 17)
    }

    @Test
    fun spokenNumberWordRange() {
        val r = parse("workshop Tuesday from two to four p.m.")
        r.startMillis shouldBe at(2026, 12, 22, 14)
        r.endMillis shouldBe at(2026, 12, 22, 16)
    }

    @Test
    fun numberWordsInTitleStayWords() {
        val r = parse("one on one with Ana Tuesday at 3 pm")
        r.title shouldBe "One on one with Ana"
        r.startMillis shouldBe at(2026, 12, 22, 15)
    }

    @Test
    fun defaultLengthCanBeChanged() {
        val r = QuickEventParser.parse("lunch tomorrow at 1", now, defaultMinutes = 90)
        (r.endMillis!! - r.startMillis!!) shouldBe 90 * 60_000L
    }

    @Test
    fun anExplicitEndOverridesTheDefaultLength() {
        val r = QuickEventParser.parse("dentist from 2 to 4 tomorrow", now, defaultMinutes = 30)
        (r.endMillis!! - r.startMillis!!) shouldBe 120 * 60_000L
    }

    @Test
    fun bareSmallHoursCanBeMorning() {
        val r = QuickEventParser.parse("lunch tomorrow at 1", now, bareHoursPm = false)
        r.startMillis shouldBe at(2026, 12, 20, 1)
    }

    @Test
    fun explicitPmStillWorksWhenBareHoursAreNotAfternoon() {
        val r = QuickEventParser.parse("lunch tomorrow at 1 pm", now, bareHoursPm = false)
        r.startMillis shouldBe at(2026, 12, 20, 13)
    }
}
