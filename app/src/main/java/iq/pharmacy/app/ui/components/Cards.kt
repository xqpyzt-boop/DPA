package iq.pharmacy.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import iq.pharmacy.app.core.Booking
import iq.pharmacy.app.core.BookingRules
import iq.pharmacy.app.core.BookingStatus
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.Medicine
import iq.pharmacy.app.core.Moment
import iq.pharmacy.app.core.Order
import iq.pharmacy.app.core.OrderRules
import iq.pharmacy.app.core.OrderStatus
import iq.pharmacy.app.core.Provider
import iq.pharmacy.app.core.ProviderType
import iq.pharmacy.app.core.Schedule
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

val ProviderType.icon: ImageVector
    get() = when (this) {
        ProviderType.DOCTOR -> AppIcons.Stethoscope
        ProviderType.PHARMACY -> AppIcons.Pill
        ProviderType.LAB -> AppIcons.Flask
        ProviderType.RADIOLOGY -> AppIcons.Scan
        ProviderType.HOSPITAL -> AppIcons.Hospital
    }

fun BookingStatus.tone(forProvider: Boolean): Tone = when (this) {
    BookingStatus.NEEDS_PATIENT -> if (forProvider) Tone.INFO else Tone.WARN
    BookingStatus.NEEDS_PROVIDER -> if (forProvider) Tone.WARN else Tone.INFO
    BookingStatus.CONFIRMED -> if (forProvider) Tone.INFO else Tone.OK
    BookingStatus.ATTENDED -> Tone.OK
    BookingStatus.NO_SHOW, BookingStatus.DISPUTED -> Tone.DANGER
    BookingStatus.CANCELLED -> Tone.NEUTRAL
}

fun OrderStatus.tone(): Tone = when (this) {
    OrderStatus.SENT -> Tone.WARN
    OrderStatus.REJECTED -> Tone.DANGER
    OrderStatus.CANCELLED -> Tone.NEUTRAL
    else -> Tone.OK
}

fun isOpenNow(schedule: Schedule, now: Moment): Boolean =
    BookingRules.worksOn(schedule, now.day) && now.minute in schedule.startMinute until schedule.endMinute

/** صورة الطبيب، أو أيقونة نوع الجهة لغيره. */
@Composable
fun ProviderFace(type: ProviderType, name: String) {
    if (type == ProviderType.DOCTOR) Avatar(name) else IconTile(type.icon)
}

@Composable
fun ProviderCard(provider: Provider, now: Moment, onClick: () -> Unit) {
    AppCard(onClick = onClick, padding = 14.dp, spacing = 10.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ProviderFace(provider.type, provider.name)
            TwoLines(
                provider.name,
                listOf(provider.specialty, provider.area, Fmt.distance(provider.distanceKm)).filter { it.isNotBlank() }.joinToString(" · "),
                Modifier.weight(1f),
            )
            Icon(AppIcons.Forward, contentDescription = null, modifier = Modifier.size(20.dp), tint = colors.muted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            RatingLabel(provider.rating, provider.ratingCount)
            when {
                provider.type == ProviderType.DOCTOR ->
                    Text("الكشفية ${Fmt.money(provider.fee)}", style = AppType.captionStrong)
                isOpenNow(provider.schedule, now) -> Text("مفتوح الآن", style = AppType.captionStrong, color = colors.ok)
                else -> Text("مغلق الآن", style = AppType.captionStrong, color = colors.muted)
            }
            if (provider.nightDuty) Text("خافرة ليلاً", style = AppType.captionStrong, color = colors.primaryText)
            if (provider.homeVisit) Text("سحب منزلي", style = AppType.captionStrong, color = colors.primaryText)
        }
    }
}

@Composable
fun MedicineCard(medicine: Medicine, line: String, price: String?, onClick: () -> Unit) {
    AppCard(onClick = onClick, padding = 14.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(AppIcons.Pill)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(medicine.nameAr, style = AppType.heading)
                Text(line, style = AppType.small, color = colors.muted)
                if (medicine.needsPrescription) {
                    Text("يحتاج وصفة", style = AppType.captionStrong, color = colors.warn)
                }
            }
            if (price != null) Text(price, style = AppType.noteStrong, color = colors.primaryText)
        }
    }
}

/** بطاقة الحجز كما يراها المراجع. */
@Composable
fun BookingCard(
    booking: Booking,
    today: Long,
    onClick: () -> Unit,
    actions: (@Composable ColumnScope.() -> Unit)? = null,
) {
    AppCard(onClick = onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ProviderFace(booking.providerType, booking.providerName)
            TwoLines(
                booking.providerName,
                if (booking.relative.isBlank()) "${booking.detail} · ${booking.area}" else "${booking.detail} · ${booking.relative} ${booking.patientName}",
                Modifier.weight(1f),
            )
            Badge(BookingRules.statusLabel(booking.status, forProvider = false), booking.status.tone(forProvider = false))
        }
        if (booking.sessionsTotal > 1) SessionProgress(booking.session, booking.sessionsTotal)
        BookingTime(booking.day, booking.minute, today)
        if (actions != null) actions()
    }
}

@Composable
fun SessionProgress(session: Int, total: Int) {
    val left = total - session
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("الجلسة $session من $total", style = AppType.noteStrong)
            Text(
                when (left) {
                    0 -> "الجلسة الأخيرة"
                    else -> "تبقّى بعدها ${Fmt.sessions(left)}"
                },
                style = AppType.small,
                color = colors.muted,
            )
        }
        ProgressBar(session / total.toFloat())
    }
}

@Composable
fun BookingTime(day: Long, minute: Int, today: Long) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        IconLabel(AppIcons.Calendar, Fmt.date(day, today))
        IconLabel(AppIcons.Clock, Fmt.time(minute))
    }
}

@Composable
fun OrderCard(
    order: Order,
    onClick: () -> Unit,
    forProvider: Boolean = false,
    actions: (@Composable ColumnScope.() -> Unit)? = null,
) {
    AppCard(onClick = onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(if (order.prescriptionImage != null) AppIcons.Document else AppIcons.Pill)
            TwoLines(
                if (forProvider) order.customerName else order.pharmacyName,
                "طلب رقم ${order.number} · ${Fmt.medicines(order.lines.size)}",
                Modifier.weight(1f),
            )
            Badge(OrderRules.label(order.status, order.delivery), order.status.tone())
        }
        if (order.isOpen && !forProvider) OrderTrack(order)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (order.delivery) "توصيل · الدفع عند الاستلام" else "استلام من الصيدلية",
                style = AppType.small,
                color = colors.muted,
            )
            Text(Fmt.money(order.total), style = AppType.heading)
        }
        if (actions != null) actions()
    }
}

/** أربعة خطوط تمتلئ مع تقدم الطلب. */
@Composable
private fun OrderTrack(order: Order) {
    val steps = OrderRules.track.dropLast(1)
    val reached = steps.indexOf(order.status)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            steps.forEachIndexed { index, _ ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(6.dp)
                        .background(if (index <= reached) colors.primary else colors.soft, CircleShape),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            steps.forEachIndexed { index, status ->
                Text(
                    OrderRules.label(status, order.delivery),
                    style = if (index == reached) AppType.captionStrong else AppType.caption,
                    color = if (index == reached) colors.text else colors.muted,
                )
            }
        }
    }
}

/** رمز الحضور الكبير. يظهر يوم الموعد فقط. */
@Composable
fun AttendanceCodeBox(code: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .background(colors.soft, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("رمز الحضور · أظهره في الاستقبال", style = AppType.small)
            // تباعد بين الأرقام وليس مسافات، لأن المسافات تعكس ترتيبها في السطر العربي
            Text(code, style = AppType.hero.copy(letterSpacing = 8.sp), color = colors.primaryText)
        }
        Icon(AppIcons.Qr, contentDescription = null, modifier = Modifier.size(28.dp), tint = colors.primaryText)
    }
}
