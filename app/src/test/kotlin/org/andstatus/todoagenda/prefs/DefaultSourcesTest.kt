package org.andstatus.todoagenda.prefs

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class DefaultSourcesTest {
    private data class Src(
        val name: String,
        val isCalendar: Boolean,
    )

    private val work = Src("work", true)
    private val home = Src("home", true)
    private val tasks = Src("tasks.org", false)
    private val available = listOf(work, tasks, home)

    private fun select(explicit: List<Src>) = DefaultSources.select(explicit, available) { it.isCalendar }

    @Test
    fun withNoSelectionOnlyCalendarsAreActive() {
        select(emptyList()) shouldBe listOf(work, home)
    }

    @Test
    fun anExplicitSelectionIsKeptAsSavedIncludingTaskSources() {
        select(listOf(tasks, work)) shouldBe listOf(tasks, work)
        select(listOf(tasks)) shouldBe listOf(tasks)
    }

    @Test
    fun withOnlyTaskSourcesAvailableTheDefaultIsEmpty() {
        DefaultSources.select(emptyList(), listOf(tasks)) { it.isCalendar } shouldBe emptyList()
    }
}
