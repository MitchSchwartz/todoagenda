package org.andstatus.todoagenda.quickadd

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.CalendarContract
import android.speech.RecognizerIntent
import android.util.Log
import android.widget.Toast
import androidx.core.net.toUri
import org.andstatus.todoagenda.R
import org.andstatus.todoagenda.prefs.AllSettings
import org.joda.time.DateTime

/**
 * Transparent activity that asks the system speech recognizer for an event, parses it, and opens the calendar's
 * new-event screen filled in. A widget cannot start an activity for a result, so this hosts the request. Nothing is saved here.
 */
class QuickAddActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return // The recognizer is already running or has returned
        val speech =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.quick_add_prompt))
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(speech, REQUEST_SPEECH)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No speech recognizer", e)
            toastAndFinish(R.string.quick_add_no_recognizer)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_SPEECH) {
            finish()
            return
        }
        if (resultCode != RESULT_OK) {
            finish() // Cancelled: nothing to say
            return
        }
        val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        // Non-ASCII characters escaped, so recognizer quirks (odd spaces, punctuation) show in logcat.
        Log.i(TAG, "Recognized: " + text?.map { if (it.code < 128) "$it" else "\\u%04X".format(it.code) }?.joinToString(""))
        if (text.isNullOrEmpty()) {
            toastAndFinish(R.string.quick_add_nothing_heard)
            return
        }
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        val settings = runCatching { AllSettings.instanceFromId(this, widgetId) }.getOrNull()
        val event =
            QuickEventParser.parse(
                text,
                DateTime.now(),
                defaultMinutes = settings?.quickAddMinutes?.toIntOrNull() ?: 60,
                bareHoursPm = settings?.quickAddBareHoursPm ?: true,
            )
        val insert =
            Intent(Intent.ACTION_INSERT)
                .setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE, event.title)
        event.startMillis?.let { insert.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, it) }
        event.endMillis?.let { insert.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, it) }
        if (event.allDay) insert.putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
        event.location?.let { insert.putExtra(CalendarContract.Events.EVENT_LOCATION, it) }
        try {
            startActivity(insert)
            finish()
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No calendar to insert into", e)
            toastAndFinish(R.string.quick_add_no_calendar)
        }
    }

    private fun toastAndFinish(messageId: Int) {
        Toast.makeText(this, messageId, Toast.LENGTH_LONG).show()
        finish()
    }

    companion object {
        private val TAG = QuickAddActivity::class.java.simpleName
        private const val REQUEST_SPEECH = 1

        fun pendingIntent(
            context: Context,
            widgetId: Int,
        ): PendingIntent {
            val intent =
                Intent(context, QuickAddActivity::class.java)
                    .setAction("org.andstatus.todoagenda.action.QUICK_ADD")
                    .setData("intent:quickAdd:$widgetId".toUri())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            return PendingIntent.getActivity(
                context,
                "quickAdd".hashCode() + widgetId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
