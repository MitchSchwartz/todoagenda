package org.andstatus.todoagenda.week

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.RectF as AndroidRectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.net.toUri
import org.andstatus.todoagenda.R
import org.andstatus.todoagenda.RemoteViewsFactory
import org.andstatus.todoagenda.WidgetClickActivity
import org.andstatus.todoagenda.calendar.CalendarEvent
import org.andstatus.todoagenda.calendar.CalendarEventProvider
import org.andstatus.todoagenda.prefs.AllSettings
import org.andstatus.todoagenda.prefs.InstanceSettings
import org.andstatus.todoagenda.prefs.colors.TextColorPref
import org.andstatus.todoagenda.provider.EventProviderType
import org.andstatus.todoagenda.util.PermissionsUtil
import org.andstatus.todoagenda.util.RemoteViewsUtil
import org.andstatus.todoagenda.widget.EventStatus
import org.joda.time.DateTime
import org.joda.time.Days
import org.joda.time.LocalDate
import org.joda.time.format.DateTimeFormat
import java.util.Calendar
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Draws the week grid to a bitmap and puts it, with per-day tap targets, into a [RemoteViews]. */
object WeekWidgetRenderer {
    private val TAG = WeekWidgetRenderer::class.java.simpleName

    // Defaults until week-only settings exist (see the follow-up list in the branch notes)
    private const val WEEKENDS_SHOWN = true

    /** Keeps the bitmap well inside what RemoteViews can carry to the launcher. */
    private const val MAX_BITMAP_PIXELS = 1_000_000

    private const val DAY_VIEW_COUNT = 7
    private val DAY_VIEW_IDS =
        intArrayOf(
            R.id.week_day_0, R.id.week_day_1, R.id.week_day_2, R.id.week_day_3,
            R.id.week_day_4, R.id.week_day_5, R.id.week_day_6,
        )

    fun update(
        context: Context,
        widgetId: Int,
    ): Boolean {
        val appWidgetManager = AppWidgetManager.getInstance(context) ?: return false
        return try {
            val settings = AllSettings.instanceFromId(context, widgetId)
            val (widthPx, fullHeightPx) = widgetSizePx(context, appWidgetManager, widgetId)
            val navHeight = if (settings.weekShowNavRow) context.resources.getDimensionPixelSize(R.dimen.week_nav_height) else 0
            val heightPx = max(1, fullHeightPx - navHeight)
            // Without calendar permission, any tap is turned into "open the permission screen" by dispatchWidgetAction
            val week = if (PermissionsUtil.mustRequestCalendarPermission(context)) null else loadWeek(context, settings)
            val bitmap =
                if (week == null) {
                    drawMessage(context, settings, context.getString(R.string.week_tap_to_allow_calendar), widthPx, heightPx)
                } else {
                    draw(context, settings, week, widthPx, heightPx)
                }
            val days = week?.days.orEmpty()
            val rv = RemoteViews(context.packageName, if (settings.weekShowNavRow) R.layout.widget_week else R.layout.widget_week_no_nav)
            RemoteViewsUtil.setBackgroundColor(rv, R.id.widget_parent, settings.colors().widgetBackgroundColor)
            rv.setImageViewBitmap(R.id.week_image, bitmap)
            // Whole widget: open the calendar at today; each day column overrides this with its own day.
            rv.setOnClickPendingIntent(
                R.id.widget_parent,
                dayPendingIntent(context, widgetId, settings.clock.now().withTimeAtStartOfDay().millis),
            )
            for (i in 0 until DAY_VIEW_COUNT) {
                if (i < days.size) {
                    rv.setViewVisibility(DAY_VIEW_IDS[i], View.VISIBLE)
                    rv.setOnClickPendingIntent(DAY_VIEW_IDS[i], dayPendingIntent(context, widgetId, days[i].millis))
                } else {
                    rv.setViewVisibility(DAY_VIEW_IDS[i], View.GONE)
                }
            }
            // No settings gear: the interface stays uncluttered, and settings open from the app.
            // Gone, so the day columns are tappable across the full width.
            rv.setViewVisibility(R.id.week_settings, View.GONE)
            if (settings.weekShowNavRow) configureNavigation(context, settings, rv, week)
            appWidgetManager.updateAppWidget(widgetId, rv)
            true
        } catch (e: Exception) {
            Log.w(TAG, "$widgetId Unable to update the week widget", e)
            false
        }
    }

    private fun configureNavigation(
        context: Context,
        settings: InstanceSettings,
        rv: RemoteViews,
        week: Week?,
    ) {
        val color = settings.colors().getTextColor(context, TextColorPref.DAY_HEADER_TODAY, R.attr.dayHeaderTitle)
        val subtle = withAlpha(color, 190)
        // A translucent colour filter lets the white icon show through underneath, so tint opaque and fade with image alpha.
        val mics = intArrayOf(R.id.week_quick_add, R.id.week_quick_add_right)
        for (id in intArrayOf(R.id.week_prev, R.id.week_next) + mics) {
            rv.setInt(id, "setColorFilter", withAlpha(color, 255))
            rv.setInt(id, "setImageAlpha", if (id in mics) WeekOptions.micAlpha(settings.micBrightness) else Color.alpha(subtle))
        }
        val micPending = org.andstatus.todoagenda.quickadd.QuickAddActivity.pendingIntent(context, settings.widgetId)
        val micRight = settings.weekMicPosition == "right"
        rv.setViewVisibility(R.id.week_quick_add, if (settings.showMicButton && !micRight) View.VISIBLE else View.GONE)
        rv.setViewVisibility(R.id.week_quick_add_right, if (settings.showMicButton && micRight) View.VISIBLE else View.GONE)
        for (id in mics) rv.setOnClickPendingIntent(id, micPending)
        rv.setTextColor(R.id.week_today, subtle)
        rv.setTextColor(R.id.week_span, subtle)
        rv.setTextViewText(R.id.week_span, week?.let { spanLabel(it) }.orEmpty())
        rv.setOnClickPendingIntent(R.id.week_prev, RemoteViewsFactory.getActionPendingIntent(settings, RemoteViewsFactory.ACTION_WEEK_PREV))
        rv.setOnClickPendingIntent(R.id.week_next, RemoteViewsFactory.getActionPendingIntent(settings, RemoteViewsFactory.ACTION_WEEK_NEXT))
        val today = RemoteViewsFactory.getActionPendingIntent(settings, RemoteViewsFactory.ACTION_WEEK_TODAY)
        rv.setOnClickPendingIntent(R.id.week_center, today)
        // The row is fully covered by its three targets; this only guards against any gap becoming "open calendar"
        rv.setOnClickPendingIntent(R.id.week_nav, today)
    }

    /** "Dec 14 – 20", or "Dec 28 – Jan 3" across months. */
    private fun spanLabel(week: Week): String {
        val locale = org.andstatus.todoagenda.prefs.MyLocale.locale
        val first = week.days.first().date
        val last = week.days.last().date
        val monthDay = DateTimeFormat.forPattern("MMM d").withLocale(locale)
        val end = if (first.monthOfYear == last.monthOfYear) last.dayOfMonth.toString() else monthDay.print(last)
        return monthDay.print(first) + " \u2013 " + end
    }

    private fun dayPendingIntent(
        context: Context,
        widgetId: Int,
        dayMillis: Long,
    ): PendingIntent {
        val action = RemoteViewsFactory.ACTION_OPEN_CALENDAR_DAY
        val intent =
            Intent(context, WidgetClickActivity::class.java)
                .setAction(action)
                .setData("intent:$action:$widgetId:$dayMillis".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .putExtra(RemoteViewsFactory.EXTRA_DAY_MILLIS, dayMillis)
        return PendingIntent.getActivity(
            context,
            (widgetId * 31 + dayMillis).hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun widgetSizePx(
        context: Context,
        appWidgetManager: AppWidgetManager,
        widgetId: Int,
    ): Pair<Int, Int> {
        val options = appWidgetManager.getAppWidgetOptions(widgetId)
        val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val widthDp =
            options.getInt(
                if (landscape) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,
                0,
            )
        val heightDp =
            options.getInt(
                if (landscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,
                0,
            )
        val density = context.resources.displayMetrics.density
        // Launchers sometimes report 0 before the first layout: fall back to the declared minimum size
        return (if (widthDp > 0) widthDp else 250).times(density).roundToInt() to
            (if (heightDp > 0) heightDp else 180).times(density).roundToInt()
    }

    /** A day shown as a column. */
    private class Day(
        val millis: Long,
        val date: DateTime,
        val isToday: Boolean,
    )

    private class Week(
        val days: List<Day>,
        val dayStarts: List<Long>,
        val events: List<CalendarEvent>,
        val weekEvents: List<WeekEvent>,
    )

    /** [days] after [from], at the start of that day (DST-safe, unlike adding 24 hours). */
    private fun dayStart(
        from: DateTime,
        days: Int,
    ): DateTime = from.toLocalDate().plusDays(days).toDateTimeAtStartOfDay(from.zone)

    private fun firstDayIso(): Int {
        val c = Calendar.getInstance(org.andstatus.todoagenda.prefs.MyLocale.locale).firstDayOfWeek
        return if (c == Calendar.SUNDAY) 7 else c - 1
    }

    private fun loadWeek(
        context: Context,
        settings: InstanceSettings,
    ): Week {
        val today = settings.clock.now().withTimeAtStartOfDay()
        val first = firstDayIso()
        val epoch = LocalDate(1970, 1, 1)
        val todayEpochDay = Days.daysBetween(epoch, today.toLocalDate()).days.toLong()
        val weekStartEpochDay = WeekGeometry.weekStartEpochDay(todayEpochDay, first, WeekOffsets[settings.widgetId])
        val weekStart = epoch.plusDays(weekStartEpochDay.toInt()).toDateTimeAtStartOfDay(settings.timeZone)
        val offsets = WeekGeometry.visibleOffsets(WEEKENDS_SHOWN, first)
        val days = offsets.map { Day(dayStart(weekStart, it).millis, dayStart(weekStart, it), dayStart(weekStart, it).millis == today.millis) }
        // Boundaries assume the shown days are consecutive. That holds for the default (all seven) and when the
        // hidden weekend sits at the ends of the week; hiding a weekend in the middle needs per-day end boundaries.
        val dayStarts = days.map { it.millis } + dayStart(days.last().date, 1).millis

        val provider = EventProviderType.CALENDAR.getEventProvider(context, settings.widgetId) as CalendarEventProvider
        provider.timeRangeOverride = weekStart to dayStart(weekStart, 7).minusMillis(1)
        val events =
            provider.queryEvents().filter { it.status != EventStatus.CANCELED }
        val weekEvents = events.map { WeekGeometry.weekEvent(it.eventId, it.startMillis, it.endMillis, it.isAllDay, settings.timeZone) }
        return Week(days, dayStarts, events, weekEvents)
    }

    private fun drawMessage(
        context: Context,
        settings: InstanceSettings,
        message: String,
        widthPx: Int,
        heightPx: Int,
    ): Bitmap {
        val scale = minOf(1f, sqrt(MAX_BITMAP_PIXELS.toFloat() / (widthPx.toFloat() * heightPx)))
        val w = max(1, (widthPx * scale).roundToInt())
        val h = max(1, (heightPx * scale).roundToInt())
        val dp = context.resources.displayMetrics.density * scale
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        paint.textSize = 14 * dp
        paint.color = settings.colors().getTextColor(context, TextColorPref.DAY_HEADER_TODAY, R.attr.dayHeaderTitle)
        val inner = max(1, w - (32 * dp).toInt())
        val layout =
            StaticLayout.Builder
                .obtain(message, 0, message.length, paint, inner)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
        canvas.translate((w - inner) / 2f, (h - layout.height) / 2f)
        layout.draw(canvas)
        return bitmap
    }

    private fun draw(
        context: Context,
        settings: InstanceSettings,
        week: Week,
        widthPxIn: Int,
        heightPxIn: Int,
    ): Bitmap {
        // Shrink everything proportionally when the widget is huge so the bitmap stays small
        val scale = minOf(1f, sqrt(MAX_BITMAP_PIXELS.toFloat() / (widthPxIn.toFloat() * heightPxIn)))
        val widthPx = max(1, (widthPxIn * scale).roundToInt())
        val heightPx = max(1, (heightPxIn * scale).roundToInt())
        val dp = context.resources.displayMetrics.density * scale

        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val colors = settings.colors()
        val textColor = colors.getTextColor(context, TextColorPref.DAY_HEADER_FUTURE, R.attr.dayHeaderTitle)
        val todayTextColor = colors.getTextColor(context, TextColorPref.DAY_HEADER_TODAY, R.attr.dayHeaderTitle)
        val eventTextColor = colors.getTextColor(context, TextColorPref.EVENT_FUTURE, R.attr.eventEntryTitle)

        val axisWidth = context.resources.getDimension(R.dimen.week_axis_width) * scale
        val columnWidth = (widthPx - axisWidth) / week.days.size
        val headerHeight = 38 * dp
        val laneHeight = 16 * dp
        val laneGap = 2 * dp

        val bars = WeekGeometry.allDayBars(week.weekEvents, week.dayStarts)
        val lanes = WeekGeometry.laneCount(bars)
        val allDayHeight = if (lanes == 0) 0f else lanes * (laneHeight + laneGap) + laneGap
        val gridTop = headerHeight + allDayHeight
        val gridHeight = max(1f, heightPx - gridTop)
        val (startHour, endHour) =
            WeekOptions.hourRange(
                settings.weekHoursMode, settings.weekHoursStart, settings.weekHoursEnd,
                WeekGeometry.hourRange(week.weekEvents, week.dayStarts),
            )

        val fillAlpha = WeekOptions.fillAlpha(settings.weekEventFill)
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(textColor, WeekOptions.linesAlpha(settings.weekLinesStrength)); strokeWidth = 1.5f }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
        val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)

        // Day headers: small muted weekday, larger date number beneath; today's number sits on an accent circle
        val locale = org.andstatus.todoagenda.prefs.MyLocale.locale
        week.days.forEachIndexed { i, day ->
            val cx = axisWidth + (i + 0.5f) * columnWidth
            text.textAlign = Paint.Align.CENTER
            text.typeface = Typeface.DEFAULT
            text.textSize = 9 * dp
            text.color = withAlpha(if (day.isToday) todayTextColor else textColor, 153)
            canvas.drawText(day.date.dayOfWeek().getAsShortText(locale).uppercase(locale), cx, 11 * dp, text)
            text.typeface = medium
            text.textSize = 14 * dp
            if (day.isToday) {
                fill.color = NOW_COLOR
                canvas.drawCircle(cx, 24 * dp, 11 * dp, fill)
                text.color = Color.WHITE
            } else {
                text.color = textColor
            }
            canvas.drawText(day.date.dayOfMonth.toString(), cx, 24 * dp + 5 * dp, text)
        }
        text.typeface = Typeface.DEFAULT

        // Hour axis and faint horizontal lines only
        val is24Hour = DateFormat.is24HourFormat(context)
        val step = WeekGeometry.hourLabelStep(gridHeight / (endHour - startHour), 18 * dp)
        text.textAlign = Paint.Align.RIGHT
        text.textSize = 10 * dp
        text.color = withAlpha(textColor, 127)
        for (hour in startHour..endHour) {
            val y = WeekGeometry.minuteToY(hour * 60, startHour, endHour, gridTop, gridHeight) ?: continue
            if (linePaint.alpha > 0) canvas.drawLine(axisWidth, y, widthPx.toFloat(), y, linePaint)
            if (hour < endHour && (hour - startHour) % step == 0) {
                canvas.drawText(hourLabel(hour, is24Hour), axisWidth - 4 * dp, y + text.textSize * 0.35f, text)
            }
        }

        // All-day strip
        val byId = week.events.associateBy { it.eventId }
        for (bar in bars) {
            val event = byId[bar.eventId] ?: continue
            val r =
                AndroidRectF(
                    axisWidth + bar.startDay * columnWidth + 2 * dp,
                    headerHeight + laneGap + bar.lane * (laneHeight + laneGap),
                    axisWidth + bar.endDayExclusive * columnWidth - 2 * dp,
                    headerHeight + laneGap + bar.lane * (laneHeight + laneGap) + laneHeight,
                )
            drawEventPill(context, canvas, r, event, eventTextColor, fill, text, medium, dp, showTime = false, fillAlpha = fillAlpha)
        }

        // Timed events: 1dp between overlap columns and between stacked events
        week.days.forEachIndexed { i, _ ->
            val blocks = WeekGeometry.layoutTimed(week.weekEvents, week.dayStarts[i], week.dayStarts[i + 1])
            for (b in blocks) {
                val event = byId[b.eventId] ?: continue
                val raw =
                    WeekGeometry.blockRectOrNull(
                        b, startHour, endHour, axisWidth + i * columnWidth + dp, columnWidth - 2 * dp,
                        gridTop, gridHeight, 14 * dp,
                    ) ?: continue
                val r = WeekGeometry.inset(raw, 0.5f * dp, 0.5f * dp)
                drawEventPill(context, canvas, AndroidRectF(r.left, r.top, r.right, r.bottom), event, eventTextColor, fill, text, medium, dp, showTime = true, fillAlpha = fillAlpha)
            }
        }

        // Current time: line across today's column with a dot at its left end
        week.days.forEachIndexed { i, day ->
            if (!day.isToday || !settings.weekShowNowLine) return@forEachIndexed
            val now = settings.clock.now()
            val minute = ((now.millis - day.millis) / 60_000L).toInt()
            WeekGeometry.minuteToY(minute, startHour, endHour, gridTop, gridHeight)?.let { y ->
                fill.color = NOW_COLOR
                canvas.drawRect(axisWidth + i * columnWidth, y - 0.75f * dp, axisWidth + (i + 1) * columnWidth, y + 0.75f * dp, fill)
                canvas.drawCircle(axisWidth + i * columnWidth, y, 3 * dp, fill)
            }
        }
        return bitmap
    }

    private const val NOW_COLOR = 0xFFE53935.toInt()

    /** "9 AM" / "12 PM" on a 12-hour clock, "9" / "13" on a 24-hour one. */
    private fun hourLabel(
        hour: Int,
        is24Hour: Boolean,
    ): String {
        if (is24Hour) return hour.toString()
        val h = hour % 12
        return (if (h == 0) 12 else h).toString() + if (hour % 24 < 12) " AM" else " PM"
    }

    /** Rounded tinted block with a solid stripe of the calendar colour on its left edge. */
    private fun drawEventPill(
        context: Context,
        canvas: Canvas,
        r: AndroidRectF,
        event: CalendarEvent,
        textColor: Int,
        fill: Paint,
        text: TextPaint,
        medium: Typeface,
        dp: Float,
        showTime: Boolean,
        fillAlpha: Int,
    ) {
        if (r.width() <= 0f || r.height() <= 0f) return
        val radius = 4 * dp
        val stripe = 3 * dp
        canvas.save()
        val clip = Path().apply { addRoundRect(r, radius, radius, Path.Direction.CW) }
        canvas.clipPath(clip)
        fill.color = withAlpha(event.color, fillAlpha)
        canvas.drawRect(r, fill)
        fill.color = event.color
        canvas.drawRect(r.left, r.top, r.left + stripe, r.bottom, fill)
        canvas.restore()

        val padLeft = stripe + 3 * dp
        val padV = 2 * dp
        val w = (r.width() - padLeft - 2 * dp).toInt()
        if (w <= 0 || r.height() < 8 * dp) return
        text.textAlign = Paint.Align.LEFT
        text.typeface = medium
        text.textSize = 10 * dp
        text.color = textColor
        val lineHeight = text.textSize * 1.2f
        val fitting = max(1, ((r.height() - 2 * padV) / lineHeight).toInt())
        val timeLine = showTime && fitting >= 2
        val titleLines = if (timeLine) fitting - 1 else fitting
        val maxLines = if (showTime) titleLines else 1
        val layout =
            StaticLayout.Builder
                .obtain(event.title, 0, event.title.length, text, w)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setMaxLines(maxLines)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build()
        canvas.save()
        canvas.clipRect(r)
        canvas.translate(r.left + padLeft, r.top + padV)
        layout.draw(canvas)
        if (timeLine) {
            text.typeface = Typeface.DEFAULT
            text.textSize = 9 * dp
            text.color = withAlpha(textColor, 178)
            val time = DateFormat.getTimeFormat(context).format(java.util.Date(event.startMillis))
            canvas.drawText(time, 0f, layout.height + text.textSize, text)
        }
        canvas.restore()
        text.typeface = Typeface.DEFAULT
    }

    private fun isLight(color: Int): Boolean = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) > 150

    private fun withAlpha(color: Int, alpha: Int): Int = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
}

/** The mic in both widgets: about 45%, present but quieter than the events. */
const val QUICK_ADD_ICON_ALPHA = 115
