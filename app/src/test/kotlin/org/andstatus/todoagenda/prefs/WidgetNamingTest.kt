package org.andstatus.todoagenda.prefs

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class WidgetNamingTest {
    @Test
    fun oldDefaultNamesAreRecognised() {
        WidgetNaming.isOldDefault("Todo Agenda 118", "Todo Agenda") shouldBe true
        WidgetNaming.isOldDefault("Todo Agenda 2", "Todo Agenda") shouldBe true
    }

    @Test
    fun namesTheUserTypedAreNotOldDefaults() {
        WidgetNaming.isOldDefault("Todo Agenda", "Todo Agenda") shouldBe false
        WidgetNaming.isOldDefault("Todo Agenda work", "Todo Agenda") shouldBe false
        WidgetNaming.isOldDefault("My Todo Agenda 3", "Todo Agenda") shouldBe false
        WidgetNaming.isOldDefault("Todo Agenda 3 (kitchen)", "Todo Agenda") shouldBe false
        WidgetNaming.isOldDefault("Agenda", "Todo Agenda") shouldBe false
    }

    @Test
    fun appNameWithRegexCharactersIsMatchedLiterally() {
        WidgetNaming.isOldDefault("A.B 5", "A.B") shouldBe true
        WidgetNaming.isOldDefault("AxB 5", "A.B") shouldBe false
    }

    @Test
    fun firstWidgetOfATypeGetsThePlainPrefix() {
        WidgetNaming.uniqueName("Agenda", emptySet()) shouldBe "Agenda"
    }

    @Test
    fun laterWidgetsGetASmallSequentialNumber() {
        WidgetNaming.uniqueName("Agenda", setOf("Agenda")) shouldBe "Agenda 2"
        WidgetNaming.uniqueName("Agenda", setOf("Agenda", "Agenda 2")) shouldBe "Agenda 3"
    }

    @Test
    fun gapsAreFilled() {
        WidgetNaming.uniqueName("Week view", setOf("Week view 2")) shouldBe "Week view"
        WidgetNaming.uniqueName("Week view", setOf("Week view", "Week view 3")) shouldBe "Week view 2"
    }

    @Test
    fun typesDoNotShareNumbers() {
        WidgetNaming.uniqueName("Week view", setOf("Agenda", "Agenda 2")) shouldBe "Week view"
    }
}
