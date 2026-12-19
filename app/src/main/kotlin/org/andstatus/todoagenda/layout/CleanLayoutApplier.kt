package org.andstatus.todoagenda.layout

import android.view.View
import android.widget.RemoteViews
import org.andstatus.todoagenda.R
import org.andstatus.todoagenda.prefs.colors.TextColorPref
import org.andstatus.todoagenda.util.DateUtil
import org.andstatus.todoagenda.util.RemoteViewsUtil
import org.andstatus.todoagenda.widget.CalendarEntry
import org.andstatus.todoagenda.widget.EventEntryVisualizer
import org.andstatus.todoagenda.widget.WidgetEntry

/**
 * Clean layout: colour bar, wrapping title, the event's real time range, then the location on one line.
 * The layout owns its look (no Day X/Y prefix, no separator lines, no text shadow, no description).
 * The content toggles still apply: time-until tag, alarm and recurring indicators, end time, location.
 */
class CleanLayoutApplier(
    visualizer: EventEntryVisualizer,
) : EventEntryLayoutApplier(visualizer) {
    override fun apply(
        entry: WidgetEntry,
        rv: RemoteViews,
    ): RemoteViews {
        super.apply(entry, rv)
        if (!settings.isCompactLayout) {
            RemoteViewsUtil.setPadding(
                settings,
                rv,
                R.id.event_entry,
                R.dimen.calender_padding,
                R.dimen.clean_entry_vertical_padding,
                R.dimen.calender_padding,
                R.dimen.clean_entry_vertical_padding,
            )
        }
        return rv
    }

    override fun getTitleString(event: WidgetEntry): CharSequence = event.title

    override fun setTitle(
        entry: WidgetEntry,
        rv: RemoteViews,
    ) {
        super.setTitle(entry, rv)
        RemoteViewsUtil.setTextSize(settings, rv, R.id.event_entry_title, R.dimen.clean_title)
        RemoteViewsUtil.setMultiline(rv, R.id.event_entry_title, true)
        RemoteViewsUtil.setMaxLines(rv, R.id.event_entry_title, settings.maxLinesTitle)
    }

    override fun setDetails(
        entry: WidgetEntry,
        rv: RemoteViews,
    ) {
        // Hierarchy: title at full colour, time at 70%, location at 55%, all from the configured colours.
        setDetailsText(entry, rv, R.id.event_entry_details, timeText(entry), R.dimen.clean_time, TIME_ALPHA)
        val location = entry.locationShown
        if (location == null) {
            rv.setViewVisibility(R.id.event_entry_location_row, View.GONE)
        } else {
            rv.setViewVisibility(R.id.event_entry_location_row, View.VISIBLE)
            setDetailsText(entry, rv, R.id.event_entry_location, location, R.dimen.clean_location, LOCATION_ALPHA)
            RemoteViewsUtil.setMultiline(rv, R.id.event_entry_location, settings.cleanLocation == "full")
            RemoteViewsUtil.setColorFilter(rv, R.id.event_entry_location_icon, eventTextColor(entry, LOCATION_ALPHA))
        }
    }

    private fun timeText(entry: WidgetEntry): String =
        if (entry is CalendarEntry) {
            CleanText.timeRange(
                start = entry.event.startDate,
                end = entry.event.endDate,
                allDay = entry.allDay,
                showEndTime = settings.showEndTime,
                formatTime = { DateUtil.formatTime({ settings }, it) },
                formatDate = { DateUtil.formatShortDate(settings, it) },
            )
        } else {
            entry.eventTimeString
        }

    private fun setDetailsText(
        entry: WidgetEntry,
        rv: RemoteViews,
        viewId: Int,
        text: String,
        sizeDimenId: Int,
        alpha: Float,
    ) {
        if (text.isEmpty()) {
            rv.setViewVisibility(viewId, View.GONE)
            return
        }
        rv.setViewVisibility(viewId, View.VISIBLE)
        rv.setTextViewText(viewId, text)
        RemoteViewsUtil.setTextSize(settings, rv, viewId, sizeDimenId)
        rv.setTextColor(viewId, eventTextColor(entry, alpha))
    }

    /** The event title colour (user setting) with reduced alpha for secondary lines. */
    private fun eventTextColor(
        entry: WidgetEntry,
        alpha: Float,
    ): Int =
        CleanText.withAlpha(
            settings.colors().getTextColor(settings.context, TextColorPref.forTitle(entry), R.attr.eventEntryTitle),
            alpha,
        )

    override fun setDate(
        entry: WidgetEntry,
        rv: RemoteViews,
    ) {
    }

    override fun setTime(
        entry: WidgetEntry,
        rv: RemoteViews,
    ) {
    }

    companion object {
        const val TIME_ALPHA = 0.70f
        const val LOCATION_ALPHA = 0.55f
    }
}
