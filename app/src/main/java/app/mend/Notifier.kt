package app.mend

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat

object Notifier {

    const val CHANNEL = "doses"

    /** Alarm-category channel: it rings through Do Not Disturb the way an alarm does. */
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val sound: Uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val channel = NotificationChannel(CHANNEL, context.getString(R.string.channel_doses), NotificationManager.IMPORTANCE_HIGH).apply {
            description = context.getString(R.string.channel_doses_desc)
            setSound(sound, attrs)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 400, 600)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
            setShowBadge(true)
        }
        nm.createNotificationChannel(channel)
    }

    private fun actionIntent(context: Context, doseId: Long, action: String, code: Int): PendingIntent {
        val intent = Intent(context, MendReceiver::class.java).apply {
            this.action = action
            putExtra("dose_id", doseId)
            data = Uri.parse("mend://" + action + "/" + doseId)
        }
        return PendingIntent.getBroadcast(
            context,
            code + doseId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun show(context: Context, dose: Dose, med: Med) {
        ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val open = PendingIntent.getActivity(
            context,
            dose.id.toInt(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("dose_id", dose.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val taken = actionIntent(context, dose.id, Alarms.ACTION_TAKEN, 200_000)
        val snooze = actionIntent(context, dose.id, Alarms.ACTION_SNOOZE, 300_000)
        val snoozeMinutes = Store.of(context).snoozeMinutes
        val body = Logic.foodText(med.food) + " · " + Logic.formatTime(dose.minutes)

        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("Time for " + med.name)
            .setContentText(body)
            .setSubText(Logic.formatTime(dose.minutes))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOngoing(false)
            .setOnlyAlertOnce(false)
            .setColor(0xFF0F6B5C.toInt())
            .addAction(R.drawable.ic_notif, "Taken", taken)
            .addAction(R.drawable.ic_notif, "Snooze " + snoozeMinutes + " min", snooze)
            .build()
        nm.notify(notificationId(dose.id), notification)
    }

    fun clear(context: Context, doseId: Long) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(notificationId(doseId))
    }

    fun notificationId(doseId: Long): Int = 400_000 + doseId.toInt()
}
