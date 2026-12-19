package org.andstatus.todoagenda.week

import java.util.concurrent.ConcurrentHashMap

/**
 * Weeks away from the current one, per week widget. Kept in memory like [org.andstatus.todoagenda.InstanceState],
 * so it survives refreshes but not a process restart or reboot, which return the widget to the current week.
 */
object WeekOffsets {
    private val offsets = ConcurrentHashMap<Int, Int>()

    operator fun get(widgetId: Int): Int = offsets[widgetId] ?: 0

    fun change(
        widgetId: Int,
        deltaWeeks: Int,
    ) {
        offsets[widgetId] = get(widgetId) + deltaWeeks
    }

    fun reset(widgetId: Int) {
        offsets.remove(widgetId)
    }
}
