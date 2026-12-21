package app.mend

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.LocalDateTime

class MendReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val store = Store.of(context)
        val action = intent.action ?: return

        when (action) {
            Alarms.ACTION_DOSE -> {
                val doseId = intent.getLongExtra("dose_id", -1L)
                if (doseId <= 0) return
                val dose = store.dose(doseId) ?: return
                val med = store.med(dose.medId) ?: return
                val now = LocalDateTime.now()
                if (store.effective(dose, now) != DoseStatus.PENDING) {
                    Notifier.clear(context, doseId)
                    return
                }
                Notifier.show(context, dose, med)
            }

            Alarms.ACTION_TAKEN -> {
                val doseId = intent.getLongExtra("dose_id", -1L)
                if (doseId <= 0) return
                store.setStatus(doseId, DoseStatus.TAKEN, LocalDateTime.now())
                Notifier.clear(context, doseId)
                Alarms.cancel(context, doseId)
                Alarms.resync(context)
            }

            Alarms.ACTION_SNOOZE -> {
                val doseId = intent.getLongExtra("dose_id", -1L)
                if (doseId <= 0) return
                val until = LocalDateTime.now().plusMinutes(store.snoozeMinutes.toLong())
                store.setSnooze(doseId, until)
                Notifier.clear(context, doseId)
                store.dose(doseId)?.let { Alarms.schedule(context, it) }
            }

            Alarms.ACTION_ROLLOVER -> {
                // Clear any alert left over from yesterday before the day turns over.
                val yesterday = LocalDate.now().minusDays(1)
                store.dosesOn(yesterday).forEach { dose ->
                    if (store.effective(dose, LocalDateTime.now()) != DoseStatus.PENDING) {
                        Notifier.clear(context, dose.id)
                    }
                }
                Alarms.resync(context)
            }

            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Alarms.ACTION_RESYNC -> Alarms.resync(context)
        }
    }
}
