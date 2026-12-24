package iq.pharmacy.app.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import iq.pharmacy.app.PharmacyApplication
import iq.pharmacy.app.core.AppStore
import iq.pharmacy.app.core.DoseTime
import iq.pharmacy.app.core.ReminderPlan
import iq.pharmacy.app.core.dosesOn
import java.time.ZoneId

/**
 * يعرض تذكير المواعيد والجرعات في وقته، حتى لو كان التطبيق مغلقاً.
 *
 * نطلب من أندرويد منبهاً لأقرب تذكير فقط. عند وصوله نعرض ما حان وقته منذ آخر فحص، ثم نطلب منبه التذكير الذي بعده.
 * فيبقى التذكير صحيحاً بعد إعادة تشغيل الهاتف، أو تحديث التطبيق، أو تغيير الساعة.
 */
class Reminders(private val context: Context, private val store: AppStore) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val saved = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    /** بلا هذا الإذن قد يتأخر التذكير نحو عشر دقائق. */
    val exact: Boolean
        get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    @Synchronized
    fun sync() {
        val state = store.state.value
        val now = store.now()
        val zone = ZoneId.systemDefault()
        // إذا رجعت ساعة الهاتف إلى الوراء نبدأ من الآن
        val checked = saved.getLong(CHECKED, now.millis).coerceAtMost(now.millis)
        ReminderPlan.between(state, checked, now.millis, zone).distinctBy { it.key }.forEach { reminder ->
            ReminderPlan.text(state, reminder, now)?.let { Notifications.showReminder(context, reminder, it) }
        }
        saved.edit().putLong(CHECKED, now.millis).apply()
        // الجرعة التي أُخذت من داخل التطبيق لا يبقى تذكيرها ظاهراً
        state.dosesOn(now.day).groupBy { it.minute }.forEach { (minute, doses) ->
            if (doses.all { it.taken }) Notifications.hideReminder(context, ReminderPlan.doseKey(now.day, minute))
        }
        setAlarm(ReminderPlan.next(state, now, zone)?.atMillis)
    }

    private fun setAlarm(at: Long?) {
        val first = ReminderReceiver.alarm(context, FIRST)
        val second = ReminderReceiver.alarm(context, SECOND)
        alarms.cancel(first)
        alarms.cancel(second)
        when {
            at == null -> Unit
            exact -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, first)
            else -> {
                // الأول يصل خلال عشر دقائق والهاتف مستيقظ، والثاني يصل حتى لو كان في وضع النوم
                alarms.setWindow(AlarmManager.RTC_WAKEUP, at, TEN_MINUTES, first)
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, second)
            }
        }
    }

    private companion object {
        const val CHECKED = "checked"
        const val TEN_MINUTES = 10 * 60_000L
        const val FIRST = 1
        const val SECOND = 2
    }
}

/** يستيقظ عند المنبه، أو عند زر «أخذته»، أو بعد تشغيل الهاتف وتغيير ساعته. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = (context.applicationContext as PharmacyApplication).container
        if (intent.action == TAKEN) {
            app.store.markTaken(intent.getLongExtra(DAY, 0L), intent.getIntExtra(MINUTE, 0))
            // قد يغلق أندرويد التطبيق بعد هذه اللحظة مباشرة
            app.save()
        }
        app.reminders.sync()
    }

    companion object {
        private const val ALARM = "iq.pharmacy.app.ALARM"
        private const val TAKEN = "iq.pharmacy.app.TAKEN"
        private const val DAY = "day"
        private const val MINUTE = "minute"

        fun alarm(context: Context, code: Int): PendingIntent = broadcast(context, code, Intent(context, ReminderReceiver::class.java).setAction(ALARM))

        fun taken(context: Context, code: Int, dose: DoseTime): PendingIntent = broadcast(
            context,
            code,
            Intent(context, ReminderReceiver::class.java).setAction(TAKEN).putExtra(DAY, dose.day).putExtra(MINUTE, dose.minute),
        )

        private fun broadcast(context: Context, code: Int, intent: Intent): PendingIntent =
            PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
