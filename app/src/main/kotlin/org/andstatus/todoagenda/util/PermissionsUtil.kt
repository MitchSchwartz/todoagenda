package org.andstatus.todoagenda.util

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import org.andstatus.todoagenda.prefs.ApplicationPreferences
import org.andstatus.todoagenda.provider.EventProviderType

/**
 * @author yvolk@yurivolkov.com
 */
object PermissionsUtil {
    fun mustRequestPermissions(context: Context): Boolean =
        PermissionDecision.mustRequest(
            calendarGranted = isPermissionGranted(context, android.Manifest.permission.READ_CALENDAR),
            askForPermissions = ApplicationPreferences.isAskForPermissions(context),
            hasAvailableSources = EventProviderType.availableSources.isNotEmpty(),
            isTestMode = isTestMode,
        )

    /** The week widget reads calendars only, so task-app permissions must not block it. */
    fun mustRequestCalendarPermission(context: Context): Boolean =
        !isPermissionGranted(context, android.Manifest.permission.READ_CALENDAR)

    fun isPermissionGranted(context: Context, permission: String): Boolean =
        isTestMode ||
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    val isTestMode: Boolean by lazy {
        /*
         * Based on
         * http://stackoverflow.com/questions/21367646/how-to-determine-if-android-application-is-started-with-junit-testing-instrument
         */
        try {
            Class.forName("org.andstatus.todoagenda.provider.FakeCalendarContentProvider")
            true
        } catch (e: ClassNotFoundException) {
            false
        }
    }
}

/** Task-app permissions are optional: only the calendar permission decides whether to ask. */
object PermissionDecision {
    fun mustRequest(
        calendarGranted: Boolean,
        askForPermissions: Boolean,
        hasAvailableSources: Boolean,
        isTestMode: Boolean,
    ): Boolean {
        if (isTestMode || calendarGranted) return false
        return askForPermissions || !hasAvailableSources
    }
}
