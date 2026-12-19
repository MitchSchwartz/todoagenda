package org.andstatus.todoagenda

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import org.andstatus.todoagenda.prefs.AllSettings
import org.andstatus.todoagenda.week.WeekWidgetRenderer

/** The week grid widget. Its settings are the same per-widget [org.andstatus.todoagenda.prefs.InstanceSettings] as the agenda widget's. */
class WeekAppWidgetProvider : android.appwidget.AppWidgetProvider() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        AllSettings.ensureLoadedFromFiles(context)
        super.onReceive(context, intent)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        Log.d(TAG, "onUpdate, widgetIds:" + appWidgetIds.toList())
        for (widgetId in appWidgetIds) {
            WeekWidgetRenderer.update(context, widgetId)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        // Resized: redraw at the new size
        WeekWidgetRenderer.update(context, appWidgetId)
    }

    override fun onDeleted(
        context: Context,
        appWidgetIds: IntArray,
    ) {
        super.onDeleted(context, appWidgetIds)
        for (widgetId in appWidgetIds) {
            AllSettings.delete(context, widgetId)
        }
    }

    companion object {
        private val TAG = WeekAppWidgetProvider::class.java.simpleName

        fun getWidgetIds(context: Context): IntArray =
            AppWidgetManager.getInstance(context)?.getAppWidgetIds(
                ComponentName(context, WeekAppWidgetProvider::class.java),
            ) ?: intArrayOf()

        fun isWeekWidget(
            context: Context,
            widgetId: Int,
        ): Boolean =
            AppWidgetManager
                .getInstance(context)
                ?.getAppWidgetInfo(widgetId)
                ?.provider
                ?.className == WeekAppWidgetProvider::class.java.name
    }
}
