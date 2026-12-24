package iq.pharmacy.app.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** نتيجة إدخال رمز الحضور في العيادة. */
sealed interface AttendanceCheck {
    data class Accepted(val booking: Booking) : AttendanceCheck
    data class WrongDay(val day: Long) : AttendanceCheck
    data object AlreadyUsed : AttendanceCheck
    data object Unknown : AttendanceCheck
}

enum class Standing { GOOD, WARNED, SUSPENDED }

object BookingRules {
    const val WARNING_DISPUTES = 3
    const val SUSPENSION_DISPUTES = 5
    const val DAYS_AHEAD = 21

    fun worksOn(schedule: Schedule, day: Long): Boolean =
        LocalDate.ofEpochDay(day).dayOfWeek.value in schedule.days

    /** مواعيد اليوم المطلوب: لا تشمل ما مضى وقته ولا ما حجزه غيرك. */
    fun freeSlots(schedule: Schedule, day: Long, now: Moment, taken: Set<Int>): List<Int> {
        if (day < now.day || !worksOn(schedule, day)) return emptyList()
        return (schedule.startMinute..schedule.endMinute - schedule.slotMinutes step schedule.slotMinutes)
            .filter { minute -> minute !in taken && (day > now.day || minute > now.minute) }
    }

    fun bookableDays(schedule: Schedule, now: Moment): List<Long> =
        (now.day..now.day + DAYS_AHEAD).filter { day -> freeSlots(schedule, day, now, emptySet()).isNotEmpty() }

    fun newCode(used: Set<String>, random: Random): String {
        while (true) {
            val code = random.nextInt(1000, 10_000).toString()
            if (code !in used) return code
        }
    }

    /** الرمز صالح يوم الموعد فقط، ويُستخدم مرة واحدة. */
    fun checkAttendance(clinicBookings: List<Booking>, code: String, today: Long): AttendanceCheck {
        val matches = clinicBookings.filter { it.code == code && it.status != BookingStatus.CANCELLED }
        val open = matches.filter { it.isOpen }
        open.firstOrNull { it.day == today }?.let { return AttendanceCheck.Accepted(it) }
        if (matches.any { it.day == today && it.status == BookingStatus.ATTENDED }) return AttendanceCheck.AlreadyUsed
        open.minByOrNull { it.day }?.let { return AttendanceCheck.WrongDay(it.day) }
        if (matches.any { it.status == BookingStatus.ATTENDED }) return AttendanceCheck.AlreadyUsed
        return AttendanceCheck.Unknown
    }

    /** تقييم واحد لكل زيارة مثبتة، ومرة واحدة لكل مراجع مع مقدم الخدمة نفسه. */
    fun canRate(booking: Booking, all: List<Booking>): Boolean =
        booking.byMe &&
            booking.status == BookingStatus.ATTENDED &&
            all.none { it.byMe && it.providerId == booking.providerId && it.stars > 0 }

    /** يُسأل المراجع عن الحضور إذا سجّلت العيادة غيابه، أو مضى يوم الموعد دون رمز. */
    fun shouldAskAttendance(booking: Booking, today: Long): Boolean = booking.byMe && !booking.answered && when (booking.status) {
        BookingStatus.NO_SHOW -> true
        BookingStatus.CONFIRMED -> booking.day < today
        else -> false
    }

    fun standing(disputes: Int): Standing = when {
        disputes >= SUSPENSION_DISPUTES -> Standing.SUSPENDED
        disputes >= WARNING_DISPUTES -> Standing.WARNED
        else -> Standing.GOOD
    }

    fun statusLabel(status: BookingStatus, forProvider: Boolean): String = when (status) {
        BookingStatus.NEEDS_PATIENT -> if (forProvider) "بانتظار المراجع" else "بانتظار تأكيدك"
        BookingStatus.NEEDS_PROVIDER -> if (forProvider) "يحتاج تأكيد" else "بانتظار العيادة"
        BookingStatus.CONFIRMED -> "مؤكد"
        BookingStatus.ATTENDED -> "حضر"
        BookingStatus.NO_SHOW -> "لم يحضر"
        BookingStatus.DISPUTED -> "خلاف"
        BookingStatus.CANCELLED -> "ملغي"
    }
}

object OrderRules {
    val track = listOf(
        OrderStatus.SENT,
        OrderStatus.ACCEPTED,
        OrderStatus.PREPARING,
        OrderStatus.ON_THE_WAY,
        OrderStatus.DELIVERED,
    )

    fun next(status: OrderStatus): OrderStatus? {
        val index = track.indexOf(status)
        return if (index < 0) null else track.getOrNull(index + 1)
    }

    fun label(status: OrderStatus, delivery: Boolean): String = when (status) {
        OrderStatus.SENT -> "أُرسل"
        OrderStatus.ACCEPTED -> "قُبل"
        OrderStatus.PREPARING -> "قيد التجهيز"
        OrderStatus.ON_THE_WAY -> if (delivery) "في الطريق" else "جاهز للاستلام"
        OrderStatus.DELIVERED -> if (delivery) "تم التسليم" else "تم الاستلام"
        OrderStatus.REJECTED -> "مرفوض"
        OrderStatus.CANCELLED -> "ملغي"
    }

    /** ما يراه الصيدلي على زر نقل الطلب إلى المرحلة التالية. */
    fun nextAction(status: OrderStatus, delivery: Boolean): String? = when (status) {
        OrderStatus.SENT -> "قبول الطلب"
        OrderStatus.ACCEPTED -> "بدء التجهيز"
        OrderStatus.PREPARING -> if (delivery) "خرج للتوصيل" else "جاهز للاستلام"
        OrderStatus.ON_THE_WAY -> if (delivery) "تم التسليم" else "تم الاستلام"
        else -> null
    }

    /** يُلغي المراجع طلبه قبل أن تقبله الصيدلية فقط. */
    fun canCancel(status: OrderStatus): Boolean = status == OrderStatus.SENT
}

object BillingRules {
    const val FREE_DAYS = 90
    const val PACK_PRICE = 10_000

    fun packSize(type: ProviderType): Int = if (type == ProviderType.PHARMACY) 100 else 10

    fun packLine(type: ProviderType): String =
        if (type == ProviderType.PHARMACY) {
            "${Fmt.money(PACK_PRICE)} لكل 100 طلب مقبول"
        } else {
            "${Fmt.money(PACK_PRICE)} لكل 10 حجوزات مكتملة"
        }

    fun freeDaysLeft(freeFromDay: Long, today: Long): Int =
        (freeFromDay + FREE_DAYS - today).coerceIn(0, FREE_DAYS.toLong()).toInt()
}

/** وقت تذكير بموعد أو بجرعة. نصه لا يُكتب إلا عند وصوله، لأن الحجز قد يُلغى والجرعة قد تُؤخذ قبله. */
data class Reminder(val key: String, val atMillis: Long, val dose: DoseTime? = null)

data class DoseTime(val day: Long, val minute: Int)

data class ReminderText(val title: String, val text: String)

/** تذكير لكل موعد مؤكد قبله بيوم وقبله بساعتين، وتذكير عند وقت كل جرعة. */
object ReminderPlan {
    private const val MINUTE = 60_000L
    private const val TWO_HOURS = 120 * MINUTE
    private const val ONE_DAY = 24 * 60 * MINUTE

    /** بعد هذا التأخر لا نذكّر بجرعة فائتة، حتى لا يأخذها المراجع قرب الجرعة التالية. */
    private const val LATE_DOSE_MINUTES = 90

    /** ما حان وقته بعد [after] وحتى [until]. إذا بقي الهاتف مطفأً أياماً نكتفي بآخر يومين. */
    fun between(state: AppState, after: Long, until: Long, zone: ZoneId): List<Reminder> {
        val today = dayAt(until, zone)
        return all(state, maxOf(dayAt(after, zone), today - 2)..today, zone).filter { it.atMillis in (after + 1)..until }
    }

    /** أقرب تذكير قادم، وهو الوحيد الذي نطلب له منبهاً من أندرويد. */
    fun next(state: AppState, now: Moment, zone: ZoneId): Reminder? =
        all(state, now.day..now.day + 2, zone).firstOrNull { it.atMillis > now.millis }

    private fun dayAt(millis: Long, zone: ZoneId): Long = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toEpochDay()

    private fun millisAt(day: Long, minute: Int, zone: ZoneId): Long =
        LocalDate.ofEpochDay(day).atStartOfDay(zone).toInstant().toEpochMilli() + minute * MINUTE

    private fun all(state: AppState, days: LongRange, zone: ZoneId): List<Reminder> {
        if (!state.remindersOn) return emptyList()
        val visits = state.bookings.filter { it.isExpected }.flatMap { booking ->
            val start = millisAt(booking.day, booking.minute, zone)
            listOf(Reminder(keyOf(booking), start - ONE_DAY), Reminder(keyOf(booking), start - TWO_HOURS))
        }
        val doses = days.flatMap { day ->
            state.dosesOn(day).filterNot { it.taken }.map { it.minute }.distinct().map { minute ->
                Reminder(doseKey(day, minute), millisAt(day, minute, zone), DoseTime(day, minute))
            }
        }
        return (visits + doses).sortedBy { it.atMillis }
    }

    /** نص التذكير لحظة وصوله، أو null إذا لم يعد له معنى: أُلغي الحجز أو تغيّر أو فات، أو أُخذت الجرعة. */
    fun text(state: AppState, reminder: Reminder, now: Moment): ReminderText? =
        if (!state.remindersOn) null else if (reminder.dose == null) visitText(state, reminder.key, now) else doseText(state, reminder.dose, now)

    private fun visitText(state: AppState, key: String, now: Moment): ReminderText? {
        val booking = state.bookings.firstOrNull { it.isExpected && keyOf(it) == key } ?: return null
        if (booking.day < now.day || (booking.day == now.day && booking.minute <= now.minute)) return null
        return ReminderText(
            title = "موعدك ${Fmt.date(booking.day, now.day)} الساعة ${Fmt.time(booking.minute)}",
            text = listOf(booking.providerName, booking.area, booking.person).filter { it.isNotBlank() }.joinToString(" · "),
        )
    }

    private fun doseText(state: AppState, dose: DoseTime, now: Moment): ReminderText? {
        val late = (now.day - dose.day) * 24 * 60 + now.minute - dose.minute
        val waiting = state.dosesOn(dose.day).filter { it.minute == dose.minute && !it.taken }
        if (waiting.isEmpty() || late > LATE_DOSE_MINUTES) return null
        return ReminderText(
            title = "موعد العلاج، ${Fmt.time(dose.minute)}",
            text = waiting.joinToString("\n") { (treatment) ->
                val food = if (treatment.food == Food.ANY) "" else "، ${treatment.food.label}"
                val person = if (treatment.person.isEmpty()) "" else " (${treatment.person})"
                "${treatment.name}$person: ${treatment.dose}$food"
            },
        )
    }

    fun doseKey(day: Long, minute: Int): String = "dose@$day:$minute"

    /** الحجز الذي يخصه هذا التذكير، ليُفتح عند الضغط عليه. */
    fun bookingId(reminder: Reminder): String = reminder.key.substringBeforeLast("@")

    private val Booking.isExpected: Boolean get() = byMe && status == BookingStatus.CONFIRMED

    private fun keyOf(booking: Booking): String = "${booking.id}@${booking.day}:${booking.minute}"
}
