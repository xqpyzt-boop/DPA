package iq.pharmacy.app.data

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import iq.pharmacy.app.MainActivity
import iq.pharmacy.app.R
import iq.pharmacy.app.core.Reminder
import iq.pharmacy.app.core.ReminderPlan
import iq.pharmacy.app.core.ReminderText

object Notifications {
    /** ما يفتحه التطبيق عند الضغط على التذكير: صفحة العلاج، أو معرّف الحجز. */
    const val OPEN = "open"
    const val OPEN_CARE = "care"

    private const val REMINDERS = "reminders"
    private const val DOSES = "doses"
    private const val EMERGENCY = "emergency"
    private const val EMERGENCY_ID = 911

    fun createChannels(context: Context) {
        NotificationManagerCompat.from(context).createNotificationChannelsCompat(
            listOf(
                NotificationChannelCompat.Builder(REMINDERS, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName("تذكير المواعيد")
                    .build(),
                NotificationChannelCompat.Builder(DOSES, NotificationManagerCompat.IMPORTANCE_HIGH)
                    .setName("تذكير العلاج")
                    .build(),
                NotificationChannelCompat.Builder(EMERGENCY, NotificationManagerCompat.IMPORTANCE_HIGH)
                    .setName("موقعك أثناء مكالمة الطوارئ")
                    .build(),
            ),
        )
    }

    fun allowed(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** الرقم من مفتاح التذكير، فيحل التذكير الثاني بالموعد محل الأول ولا يتكرران. */
    fun showReminder(context: Context, reminder: Reminder, content: ReminderText) {
        val id = reminder.key.hashCode()
        val dose = reminder.dose
        val notification = builder(context, if (dose == null) REMINDERS else DOSES, content.title, content.text)
            .setContentIntent(open(context, id, if (dose == null) ReminderPlan.bookingId(reminder) else OPEN_CARE))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
        if (dose != null) {
            notification
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .addAction(R.drawable.ic_notification, "أخذته", ReminderReceiver.taken(context, id, dose))
        }
        show(context, id, notification)
    }

    fun hideReminder(context: Context, key: String) = NotificationManagerCompat.from(context).cancel(key.hashCode())

    /** يبقى ظاهراً أثناء المكالمة، ليقرأ المتصل موقعه لموظف الطوارئ. */
    fun showEmergencyLocation(context: Context, text: String) = show(
        context,
        EMERGENCY_ID,
        builder(context, EMERGENCY, "اقرأ موقعك للموظف", text)
            .setContentIntent(open(context, EMERGENCY_ID, ""))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true),
    )

    fun hideEmergencyLocation(context: Context) = NotificationManagerCompat.from(context).cancel(EMERGENCY_ID)

    private fun builder(context: Context, channel: String, title: String, text: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(context.getColor(R.color.brand))
        .setContentTitle(title)
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))

    private fun open(context: Context, id: Int, target: String): PendingIntent = PendingIntent.getActivity(
        context,
        id,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(OPEN, target),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    @SuppressLint("MissingPermission")
    private fun show(context: Context, id: Int, notification: NotificationCompat.Builder) {
        if (allowed(context)) NotificationManagerCompat.from(context).notify(id, notification.build())
    }
}
