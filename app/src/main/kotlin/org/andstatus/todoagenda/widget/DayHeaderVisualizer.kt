package org.andstatus.todoagenda.widget

import android.content.Context
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.RemoteViews
import org.andstatus.todoagenda.R
import org.andstatus.todoagenda.layout.CleanText
import org.andstatus.todoagenda.layout.EventEntryLayout
import org.andstatus.todoagenda.layout.WidgetLayout
import org.andstatus.todoagenda.prefs.MyLocale
import org.andstatus.todoagenda.prefs.colors.TextColorPref
import org.andstatus.todoagenda.provider.EventProvider
import org.andstatus.todoagenda.provider.EventProviderType
import org.andstatus.todoagenda.util.MyClock
import org.andstatus.todoagenda.util.RemoteViewsUtil

class DayHeaderVisualizer(
    context: Context,
    widgetId: Int,
) : WidgetEntryVisualizer(EventProvider(EventProviderType.DAY_HEADER, context, widgetId)) {
    private val alignment: Alignment
    private val horizontalLineBelowDayHeader: Boolean

    /** The Clean entry layout brings its own day header: sentence case, light, no separator line. */
    private val isClean: Boolean

    init {
        alignment = Alignment.valueOf(settings.dayHeaderAlignment)
        isClean = settings.eventEntryLayout == EventEntryLayout.CLEAN
        horizontalLineBelowDayHeader = settings.horizontalLineBelowDayHeader && !isClean
    }

    override fun getRemoteViews(eventEntry: WidgetEntry, position: Int): RemoteViews {
        val entry = eventEntry as DayHeader
        val rv = RemoteViews(
            context.packageName,
            if (isClean) {
                WidgetLayout.DAY_HEADER_CLEAN.noShadowLayoutId
            } else if (horizontalLineBelowDayHeader) {
                WidgetLayout.DAY_HEADER_SEPARATOR_BELOW.shadowed(settings.colors().textShadow)
            } else {
                WidgetLayout.DAY_HEADER_SEPARATOR_ABOVE.shadowed(settings.colors().textShadow)
            },
        )
        rv.setInt(R.id.day_header_title_wrapper, "setGravity", alignment.gravity)
        val textColorPref: TextColorPref = TextColorPref.forDayHeader(entry)
        val themeContext = settings.colors().getThemeContext(settings.context, textColorPref)
        RemoteViewsUtil.setBackgroundColor(
            rv,
            R.id.event_entry,
            settings.colors().getEntryBackgroundColor(entry)
        )
        RemoteViewsUtil.setCompact(settings, rv)
        setTitle(position, entry, rv, textColorPref)
        if (!isClean) setDayHeaderSeparator(position, rv, themeContext)
        return rv
    }

    private fun setTitle(
        position: Int,
        entry: DayHeader,
        rv: RemoteViews,
        textColorPref: TextColorPref,
    ) {
        val dateString = getTitleString(entry).toString().let { if (isClean) it else it.uppercase(MyLocale.locale) }
        rv.setTextViewText(R.id.day_header_title, dateString)
        RemoteViewsUtil.setTextSize(
            settings,
            rv,
            R.id.day_header_title,
            if (isClean) R.dimen.day_header_title_clean else R.dimen.day_header_title,
        )
        if (isClean) {
            // Muted label: the configured day header colour at 55% of its alpha.
            val color = settings.colors().getTextColor(settings.context, textColorPref, R.attr.dayHeaderTitle)
            rv.setTextColor(R.id.day_header_title, CleanText.withAlpha(color, CLEAN_ALPHA))
        } else {
            RemoteViewsUtil.setTextColor(
                settings,
                textColorPref,
                rv,
                R.id.day_header_title,
                R.attr.dayHeaderTitle
            )
        }
        if (settings.isCompactLayout) {
            RemoteViewsUtil.setPadding(
                settings,
                rv,
                R.id.day_header_title,
                R.dimen.zero,
                R.dimen.zero,
                R.dimen.zero,
                R.dimen.zero,
            )
        } else if (isClean) {
            RemoteViewsUtil.setPadding(
                settings,
                rv,
                R.id.day_header_title,
                R.dimen.day_header_clean_padding_left,
                if (position == 0) R.dimen.day_header_clean_padding_top_first else R.dimen.day_header_clean_padding_top,
                R.dimen.day_header_padding_right,
                R.dimen.day_header_clean_padding_bottom,
            )
        } else {
            val paddingTopId =
                if (horizontalLineBelowDayHeader) {
                    R.dimen.day_header_padding_bottom
                } else if (position ==
                    0
                ) {
                    R.dimen.day_header_padding_top_first
                } else {
                    R.dimen.day_header_padding_top
                }
            val paddingBottomId =
                if (horizontalLineBelowDayHeader) R.dimen.day_header_padding_top else R.dimen.day_header_padding_bottom
            RemoteViewsUtil.setPadding(
                settings,
                rv,
                R.id.day_header_title,
                R.dimen.day_header_padding_left,
                paddingTopId,
                R.dimen.day_header_padding_right,
                paddingBottomId,
            )
        }
    }

    fun getTitleString(entry: DayHeader): CharSequence =
        when (entry.entryPosition) {
            WidgetEntryPosition.PAST_AND_DUE_HEADER -> context.getString(R.string.past_header)
            WidgetEntryPosition.END_OF_LIST_HEADER -> context.getString(R.string.end_of_list_header)
            else ->
                if (MyClock.isDateDefined(entry.entryDate)) {
                    settings
                        .dayHeaderDateFormatter()
                        .formatDate(entry.entryDate)
                } else {
                    "??? " + entry.entryPosition
                }
        }

    private fun setDayHeaderSeparator(
        position: Int,
        rv: RemoteViews,
        shadingContext: ContextThemeWrapper?,
    ) {
        val viewId = R.id.day_header_separator
        if (horizontalLineBelowDayHeader) {
            RemoteViewsUtil.setBackgroundColorFromAttr(
                shadingContext,
                rv,
                viewId,
                R.attr.dayHeaderSeparator
            )
        } else {
            if (position == 0) {
                rv.setViewVisibility(viewId, View.GONE)
            } else {
                rv.setViewVisibility(viewId, View.VISIBLE)
                RemoteViewsUtil.setBackgroundColorFromAttr(
                    shadingContext,
                    rv,
                    viewId,
                    R.attr.dayHeaderSeparator
                )
            }
        }
    }

    companion object {
        private const val CLEAN_ALPHA = 0.55f
    }
}
