package app.mend

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.time.LocalDateTime
import java.time.ZoneId

object Alarms {

    const val ACTION_DOSE = "app.mend.DOSE"
    const val ACTION_TAKEN = "app.mend.TAKEN"
    const val ACTION_SNOOZE = "app.mend.SNOOZE"
    const val ACTION_ROLLOVER = "app.mend.ROLLOVER"
    const val ACTION_RESYNC = "app.mend.RESYNC"

    private const val REQ_DOSE = 100_000
    private const val REQ_ROLLOVER = 77

    fun manager(context: Context): AlarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /** Android 12+: exact alarms need the Alarms & reminders special access. */
    fun canScheduleExact(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) manager(context).canScheduleExactAlarms() else true

    /** The exact Settings page for Alarms & reminders, not the app's general page. */
    fun exactAlarmSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName))
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
        }

    private fun millis(at: LocalDateTime): Long =
        at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun doseIntent(context: Context, doseId: Long): PendingIntent {
        val intent = Intent(context, MendReceiver::class.java).apply {
            action = ACTION_DOSE
            putExtra("dose_id", doseId)
            data = Uri.parse("mend://dose/" + doseId)
        }
        return PendingIntent.getBroadcast(
            context,
            REQ_DOSE + doseId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Puts one exact alarm on the system for this dose. */
    fun schedule(context: Context, dose: Dose) {
        val at = Logic.dueAt(dose)
        val whenMillis = millis(at)
        if (whenMillis <= System.currentTimeMillis()) return
        val pi = doseIntent(context, dose.id)
        val am = manager(context)
        try {
            if (canScheduleExact(context)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMillis, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMillis, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMillis, pi)
        }
    }

    fun cancel(context: Context, doseId: Long) {
        val pi = doseIntent(context, doseId)
        manager(context).cancel(pi)
        pi.cancel()
    }

    private fun rolloverIntent(context: Context): PendingIntent {
        val intent = Intent(context, MendReceiver::class.java).apply {
            action = ACTION_ROLLOVER
            data = Uri.parse("mend://rollover")
        }
        return PendingIntent.getBroadcast(
            context,
            REQ_ROLLOVER,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** The alarm that turns the day over at midnight. */
    fun scheduleRollover(context: Context) {
        val at = millis(Logic.nextMidnight(LocalDateTime.now()))
        val pi = rolloverIntent(context)
        val am = manager(context)
        try {
            if (canScheduleExact(context)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    /**
     * The one path everything uses: roll the day over if needed, then rebuild every future
     * alarm from the database. Called on app start, on boot, after an update, after a clock
     * or timezone change, and after any dose is ticked or snoozed.
     */
    fun resync(context: Context) {
        val store = Store.of(context)
        store.reconcile()
        val now = LocalDateTime.now()
        store.pendingDoses().forEach { dose ->
            if (Logic.needsAlarm(dose, now)) {
                schedule(context, dose)
            } else if (dose.snoozedUntil == null) {
                cancel(context, dose.id)
            }
        }
        scheduleRollover(context)
    }
}
