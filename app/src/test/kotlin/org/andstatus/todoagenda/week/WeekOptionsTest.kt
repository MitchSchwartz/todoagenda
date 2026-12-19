package org.andstatus.todoagenda.week

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class WeekOptionsTest {
    @Test
    fun defaultsEqualTheCurrentLook() {
        WeekOptions.linesAlpha("normal") shouldBe 34
        WeekOptions.fillAlpha("normal") shouldBe 77
        WeekOptions.micAlpha("normal") shouldBe 115
    }

    @Test
    fun strengthsAreOrdered() {
        (WeekOptions.linesAlpha("off") < WeekOptions.linesAlpha("faint")) shouldBe true
        (WeekOptions.linesAlpha("faint") < WeekOptions.linesAlpha("normal")) shouldBe true
        (WeekOptions.linesAlpha("normal") < WeekOptions.linesAlpha("strong")) shouldBe true
        WeekOptions.linesAlpha("off") shouldBe 0
        (WeekOptions.fillAlpha("light") < WeekOptions.fillAlpha("normal")) shouldBe true
        (WeekOptions.fillAlpha("normal") < WeekOptions.fillAlpha("strong")) shouldBe true
        WeekOptions.micAlpha("full") shouldBe 255
        (WeekOptions.micAlpha("subtle") < WeekOptions.micAlpha("normal")) shouldBe true
    }

    @Test
    fun unknownValuesFallBackToNormal() {
        WeekOptions.linesAlpha("???") shouldBe 34
        WeekOptions.fillAlpha("") shouldBe 77
        WeekOptions.micAlpha("x") shouldBe 115
    }

    @Test
    fun fixedHoursAreUsedAsGiven() {
        WeekOptions.hourRange("fixed", "7", "19", automatic = 10 to 14) shouldBe (7 to 19)
    }

    @Test
    fun automaticModeKeepsTheAutomaticRange() {
        WeekOptions.hourRange("auto", "7", "19", automatic = 10 to 14) shouldBe (10 to 14)
        WeekOptions.hourRange("anything", "7", "19", automatic = 10 to 14) shouldBe (10 to 14)
    }

    @Test
    fun fixedHoursAreRepairedWhenInvalid() {
        WeekOptions.hourRange("fixed", "20", "8", automatic = 10 to 14) shouldBe (20 to 24)
        WeekOptions.hourRange("fixed", "x", "y", automatic = 10 to 14) shouldBe (10 to 14)
        WeekOptions.hourRange("fixed", "9", "30", automatic = 10 to 14) shouldBe (9 to 24)
    }
}
