package org.andstatus.todoagenda.prefs

/**
 * Which event sources a widget reads. An explicitly saved selection is used as is. With no
 * selection, only calendars are active: task apps are added by selecting them in settings.
 */
object DefaultSources {
    fun <T> select(
        explicit: List<T>,
        available: List<T>,
        isCalendar: (T) -> Boolean,
    ): List<T> = explicit.ifEmpty { available.filter(isCalendar) }
}
