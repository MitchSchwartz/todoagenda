package org.andstatus.todoagenda.util

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class PermissionDecisionTest {
    @Test
    fun missingTasksPermissionDoesNotMatterWhenCalendarIsGranted() {
        PermissionDecision.mustRequest(
            calendarGranted = true, askForPermissions = true, hasAvailableSources = true, isTestMode = false,
        ) shouldBe false
    }

    @Test
    fun missingCalendarPermissionMustBeRequested() {
        PermissionDecision.mustRequest(false, askForPermissions = true, hasAvailableSources = false, isTestMode = false) shouldBe true
    }

    @Test
    fun userWhoDeclinedToBeAskedIsLeftAloneIfThereAreSources() {
        PermissionDecision.mustRequest(false, askForPermissions = false, hasAvailableSources = true, isTestMode = false) shouldBe false
    }

    @Test
    fun declinedButNoSourcesStillRequests() {
        PermissionDecision.mustRequest(false, askForPermissions = false, hasAvailableSources = false, isTestMode = false) shouldBe true
    }

    @Test
    fun testModeNeverRequests() {
        PermissionDecision.mustRequest(false, true, false, isTestMode = true) shouldBe false
    }
}
