package org.andstatus.todoagenda

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.andstatus.todoagenda.prefs.AllSettings
import org.andstatus.todoagenda.task.AbstractTaskProvider
import org.andstatus.todoagenda.util.CalendarIntentUtil
import org.andstatus.todoagenda.util.PermissionsUtil
import org.andstatus.todoagenda.week.WeekOffsets
import org.andstatus.todoagenda.week.WeekWidgetRenderer
import org.andstatus.todoagenda.widget.WidgetEntryClick
import org.joda.time.DateTime

private const val TAG = "WidgetActionDispatcher"

internal fun dispatchWidgetAction(
    context: Context,
    intent: Intent,
) {
    AllSettings.ensureLoadedFromFiles(context)
    val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
    val settings = AllSettings.loadedInstances[widgetId]
    // The week widget needs calendar access only; task-app permissions must not turn its taps into Settings.
    val mustRequest: () -> Boolean =
        if (WeekAppWidgetProvider.isWeekWidget(context, widgetId)) {
            { PermissionsUtil.mustRequestCalendarPermission(context) }
        } else {
            { PermissionsUtil.mustRequestPermissions(context) }
        }
    val action =
        if (settings == null || intent.action.isNullOrBlank()) {
            RemoteViewsFactory.ACTION_REFRESH
        } else if (mustRequest()) {
            // Recheck
            AllSettings.reInitialize(context)
            if (mustRequest()) RemoteViewsFactory.ACTION_CONFIGURE else intent.action
        } else {
            intent.action
        }
    when (action) {
        RemoteViewsFactory.ACTION_OPEN_CALENDAR -> {
            val openCalendar =
                CalendarIntentUtil.newOpenCalendarAtDayIntent(
                    DateTime(settings!!.timeZone).millis,
                )
            startActivity(context, openCalendar, action, widgetId, "Open Calendar")
            updateWidget(context, widgetId)
        }

        RemoteViewsFactory.ACTION_WEEK_PREV,
        RemoteViewsFactory.ACTION_WEEK_NEXT,
        RemoteViewsFactory.ACTION_WEEK_TODAY,
        -> {
            when (action) {
                RemoteViewsFactory.ACTION_WEEK_PREV -> WeekOffsets.change(widgetId, -1)
                RemoteViewsFactory.ACTION_WEEK_NEXT -> WeekOffsets.change(widgetId, 1)
                else -> WeekOffsets.reset(widgetId)
            }
            WeekWidgetRenderer.update(context, widgetId)
        }

        RemoteViewsFactory.ACTION_OPEN_CALENDAR_DAY -> {
            val dayMillis =
                intent.getLongExtra(RemoteViewsFactory.EXTRA_DAY_MILLIS, 0L)
                    .takeIf { it != 0L } ?: DateTime(settings!!.timeZone).millis
            startActivity(
                context,
                CalendarIntentUtil.newOpenCalendarAtDayIntent(dayMillis),
                action,
                widgetId,
                "Open Calendar at day",
            )
        }

        RemoteViewsFactory.ACTION_VIEW_ENTRY -> {
            viewEntry(context, intent, action, widgetId)
            updateWidget(context, widgetId)
        }

        RemoteViewsFactory.ACTION_GOTO_TODAY -> {
            gotoToday(context, widgetId)
        }

        RemoteViewsFactory.ACTION_ADD_CALENDAR_EVENT -> {
            val addCalendarEvent =
                settings!!
                    .getFirstSource(true)
                    .source.providerType
                    .getEventProvider(context, widgetId)
                    .addEventIntent
            startActivity(context, addCalendarEvent, action, widgetId, "Add calendar event")
        }

        RemoteViewsFactory.ACTION_ADD_TASK -> {
            val addTask =
                settings!!
                    .getFirstSource(false)
                    .source.providerType
                    .getEventProvider(context, widgetId)
                    .addEventIntent
            startActivity(context, addTask, action, widgetId, "Add task")
        }

        RemoteViewsFactory.ACTION_CONFIGURE -> {
            val activityIntent: Intent = MainActivity.intentToConfigure(context, widgetId)
            startActivity(context, activityIntent, action, widgetId, "Open widget Settings")
        }

        else -> {
            updateAllWidgets(context)
        }
    }
}

private fun viewEntry(
    context: Context,
    intent: Intent,
    action: String,
    widgetId: Int,
) {
    val entry = intentToWidgetEntry(intent) ?: return
    val activityIntent = when (entry) {
        is WidgetEntryClick.CalendarDay -> CalendarIntentUtil.newOpenCalendarAtDayIntent(entry.timeMillis)
        is WidgetEntryClick.CalendarOccurrence ->
            CalendarIntentUtil.newViewEventIntent(entry.eventId, entry.startMillis, entry.endMillis)

        is WidgetEntryClick.Task ->
            (entry.providerType.getEventProvider(context, widgetId) as? AbstractTaskProvider)
                ?.newViewEventIntent(entry.eventId)
    }
    startActivity(
        context,
        activityIntent,
        action,
        widgetId,
        "View entry",
    )
}

private fun intentToWidgetEntry(intent: Intent): WidgetEntryClick? {
    val json = intent.getStringExtra(WidgetEntryClick.EXTRA) ?: return null
    return try {
        WidgetEntryClick.fromJson(Json.decodeFromString(json))
    } catch (_: SerializationException) {
        Log.w(TAG, "Invalid widget entry click payload")
        null
    }
}

private fun startActivity(
    context: Context,
    activityIntent: Intent?,
    action: String,
    widgetId: Int,
    msg1: String,
) {
    var msgLog =
        msg1 + "; " + (activityIntent ?: "(no intent), action:$action") +
            ", widgetId:" + widgetId
    if (activityIntent != null) {
        try {
            context.startActivity(activityIntent)
        } catch (e: Exception) {
            msgLog = "Failed to open Calendar/Tasks app.\n$msgLog"
            ErrorReportActivity.showMessage(context, msgLog, e)
        }
    }
    Log.d(TAG, msgLog)
}

fun updateWidget(
    context: Context,
    widgetId: Int,
) {
    val provider =
        if (WeekAppWidgetProvider.isWeekWidget(context, widgetId)) {
            WeekAppWidgetProvider::class.java
        } else {
            AppWidgetProvider::class.java
        }
    val intent = Intent(context, provider)
    intent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
    intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(widgetId))
    Log.d(TAG, "updateWidget:$widgetId, context:$context")
    context.sendBroadcast(intent)
}

fun updateAllWidgets(context: Context) {
    val intent = Intent(context, AppWidgetProvider::class.java)
    intent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
    val widgetIds: IntArray = AppWidgetProvider.getWidgetIds(context)
    intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, widgetIds)
    Log.d(TAG, "updateAllWidgets:" + widgetIds.toList() + ", context:" + context)
    context.sendBroadcast(intent)
    val weekIds = WeekAppWidgetProvider.getWidgetIds(context)
    if (weekIds.isNotEmpty()) {
        val weekIntent = Intent(context, WeekAppWidgetProvider::class.java)
        weekIntent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
        weekIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, weekIds)
        Log.d(TAG, "updateAllWidgets, week:" + weekIds.toList())
        context.sendBroadcast(weekIntent)
    }
}
