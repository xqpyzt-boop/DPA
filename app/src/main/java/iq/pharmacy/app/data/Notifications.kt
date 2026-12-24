package iq.pharmacy.app.data

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import iq.pharmacy.app.MainActivity
import iq.pharmacy.app.R
import iq.pharmacy.app.core.Reminder
import java.util.concurrent.TimeUnit

object Notifications {
    private const val REMINDERS = "reminders"
    private const val EMERGENCY = "emergency"
    private const val EMERGENCY_ID = 911

    fun createChannels(context: Context) {
        NotificationManagerCompat.from(context).createNotificationChannelsCompat(
            listOf(
                NotificationChannelCompat.Builder(REMINDERS, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName("تذكير المواعيد")
                    .build(),
                NotificationChannelCompat.Builder(EMERGENCY, NotificationManagerCompat.IMPORTANCE_HIGH)
                    .setName("موقعك أثناء مكالمة الطوارئ")
                    .build(),
            ),
        )
    }

    fun allowed(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun showReminder(context: Context, id: Int, title: String, text: String) =
        show(context, id, REMINDERS, title, text, ongoing = false)

    /** يبقى ظاهراً أثناء المكالمة، ليقرأ المتصل موقعه لموظف الطوارئ. */
    fun showEmergencyLocation(context: Context, text: String) =
        show(context, EMERGENCY_ID, EMERGENCY, "اقرأ موقعك للموظف", text, ongoing = true)

    fun hideEmergencyLocation(context: Context) = NotificationManagerCompat.from(context).cancel(EMERGENCY_ID)

    @SuppressLint("MissingPermission")
    private fun show(context: Context, id: Int, channel: String, title: String, text: String, ongoing: Boolean) {
        if (!allowed(context)) return
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.brand))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(if (ongoing) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(open)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }
}

/** يسلّم مواعيد التذكير إلى أندرويد، فتصل حتى لو كان التطبيق مغلقاً. */
class ReminderScheduler(private val context: Context) {
    fun apply(reminders: List<Reminder>, nowMillis: Long) {
        val work = WorkManager.getInstance(context)
        work.cancelAllWorkByTag(TAG)
        reminders.forEach { reminder ->
            work.enqueue(
                OneTimeWorkRequestBuilder<ReminderWorker>()
                    .setInitialDelay(reminder.atMillis - nowMillis, TimeUnit.MILLISECONDS)
                    .setInputData(workDataOf(ReminderWorker.TITLE to reminder.title, ReminderWorker.TEXT to reminder.text))
                    .addTag(TAG)
                    .build(),
            )
        }
    }

    private companion object {
        const val TAG = "booking-reminder"
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val title = inputData.getString(TITLE) ?: return Result.failure()
        Notifications.showReminder(applicationContext, id.hashCode(), title, inputData.getString(TEXT).orEmpty())
        return Result.success()
    }

    companion object {
        const val TITLE = "title"
        const val TEXT = "text"
    }
}
