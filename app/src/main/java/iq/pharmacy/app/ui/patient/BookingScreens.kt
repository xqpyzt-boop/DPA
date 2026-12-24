package iq.pharmacy.app.ui.patient

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.Booking
import iq.pharmacy.app.core.BookingRules
import iq.pharmacy.app.core.BookingStatus
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.provider
import iq.pharmacy.app.core.scriptsOf
import iq.pharmacy.app.core.takenSlots
import iq.pharmacy.app.core.visitOf
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.Badge
import iq.pharmacy.app.ui.components.BookingTime
import iq.pharmacy.app.ui.components.ChoiceChip
import iq.pharmacy.app.ui.components.ConfirmDialog
import iq.pharmacy.app.ui.components.KeyValue
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.ProviderFace
import iq.pharmacy.app.ui.components.QrCode
import iq.pharmacy.app.ui.components.SecondaryButton
import iq.pharmacy.app.ui.components.SectionTitle
import iq.pharmacy.app.ui.components.SessionProgress
import iq.pharmacy.app.ui.components.SlotPicker
import iq.pharmacy.app.ui.components.StarInput
import iq.pharmacy.app.ui.components.Tone
import iq.pharmacy.app.ui.components.TwoLines
import iq.pharmacy.app.ui.components.VisitCard
import iq.pharmacy.app.ui.components.tone
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

private const val NONE = -1

@Composable
fun BookScreen(state: AppState, providerId: String, serviceId: String) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val provider = state.provider(providerId) ?: return MissingScreen()
    val service = provider.services.firstOrNull { it.id == serviceId }
    val family = state.profile?.family.orEmpty()
    var memberId by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableLongStateOf(NONE.toLong()) }
    var minute by rememberSaveable { mutableIntStateOf(NONE) }
    val member = family.firstOrNull { it.id == memberId }
    val ready = day >= 0 && minute >= 0

    AppScreen(
        title = "حجز موعد",
        onBack = router::back,
        bottom = {
            PrimaryButton(
                if (ready) "تأكيد الحجز" else "اختر اليوم والساعة",
                {
                    val id = store.book(
                        providerId = provider.id,
                        serviceId = service?.id,
                        day = day,
                        minute = minute,
                        patientName = member?.name ?: state.profile?.name.orEmpty(),
                        relative = member?.relation.orEmpty(),
                    )
                    if (id == null) {
                        minute = NONE
                        message("حُجز هذا الموعد قبل قليل، اختر غيره")
                    } else {
                        router.replace(Routes.booking(id))
                        message(if (provider.mine) "وصل حجزك إلى العيادة" else "تم حجز موعدك")
                    }
                },
                Modifier.fillMaxWidth(),
                enabled = ready,
                large = true,
            )
        },
    ) {
        item {
            AppCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProviderFace(provider.type, provider.name)
                    TwoLines(provider.name, "${service?.name ?: provider.specialty} · ${provider.area}", Modifier.weight(1f))
                    Text(Fmt.money(service?.price ?: provider.fee), style = AppType.strong)
                }
            }
        }
        item { SectionTitle("لمن الحجز؟", action = "إضافة فرد", onAction = { router.go(Routes.FAMILY) }) }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip("لي", member == null, { memberId = "" })
                family.forEach { person ->
                    ChoiceChip("${person.name} (${person.relation})", person.id == memberId, { memberId = person.id })
                }
            }
        }
        item { SectionTitle("اليوم والساعة") }
        item {
            SlotPicker(
                schedule = provider.schedule,
                now = store.now(),
                taken = { state.takenSlots(provider.id, it) },
                day = day.takeIf { it >= 0 },
                minute = minute.takeIf { it >= 0 },
            ) { pickedDay, pickedMinute ->
                day = pickedDay
                minute = pickedMinute ?: NONE
            }
        }
        item { NoteBox("الدفع في العيادة، والحجز مجاني. تستطيع إلغاءه أو تغييره في أي وقت قبل الموعد.") }
    }
}

@Composable
fun MoveBookingScreen(state: AppState, bookingId: String) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val booking = state.bookings.firstOrNull { it.id == bookingId } ?: return MissingScreen()
    val provider = state.provider(booking.providerId) ?: return MissingScreen()
    var day by rememberSaveable { mutableLongStateOf(NONE.toLong()) }
    var minute by rememberSaveable { mutableIntStateOf(NONE) }

    AppScreen(
        title = "تغيير الموعد",
        onBack = router::back,
        bottom = {
            PrimaryButton(
                "حفظ الموعد الجديد",
                {
                    store.moveBooking(booking.id, day, minute)
                    router.back()
                    message("تغيّر موعدك إلى ${Fmt.fullDate(day)}")
                },
                Modifier.fillMaxWidth(),
                enabled = day >= 0 && minute >= 0,
                large = true,
            )
        },
    ) {
        item {
            AppCard {
                TwoLines(booking.providerName, booking.detail)
                KeyValue("الموعد الحالي", "${Fmt.fullDate(booking.day)}، ${Fmt.time(booking.minute)}")
            }
        }
        item { SectionTitle("الموعد الجديد") }
        item {
            SlotPicker(
                schedule = provider.schedule,
                now = store.now(),
                taken = { state.takenSlots(provider.id, it) },
                day = day.takeIf { it >= 0 },
                minute = minute.takeIf { it >= 0 },
            ) { pickedDay, pickedMinute ->
                day = pickedDay
                minute = pickedMinute ?: NONE
            }
        }
    }
}

@Composable
fun BookingScreen(state: AppState, bookingId: String) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val today = store.now().day
    val booking = state.bookings.firstOrNull { it.id == bookingId } ?: return MissingScreen()
    var cancelling by remember { mutableStateOf(false) }

    AppScreen(title = "تفاصيل الحجز", onBack = router::back) {
        item { BookingSummary(booking, today) }
        state.provider(booking.providerId)?.takeIf { it.point != null || it.landmark.isNotBlank() }?.let { place ->
            item { ProviderPlace(place) }
        }
        if (booking.status == BookingStatus.NEEDS_PATIENT) {
            item {
                PrimaryButton(
                    "تأكيد الموعد",
                    {
                        store.confirmSession(booking.id)
                        message("تأكد موعدك")
                    },
                    Modifier.fillMaxWidth(),
                    large = true,
                )
            }
        }
        if (booking.status == BookingStatus.NEEDS_PROVIDER) {
            item { NoteBox("العيادة لم تؤكد الموعد بعد. يصلك إشعار عند التأكيد.", icon = AppIcons.Clock) }
        }
        if (booking.status == BookingStatus.CONFIRMED && booking.day >= today) {
            item { AttendanceCode(booking, today) }
            if (!state.isMine(booking.providerId)) {
                item {
                    NoteBox(
                        "للتجربة: هذه عيادة مثال، فلا يوجد فيها من يُدخل رمزك.",
                        action = "سجّل حضوري كأن العيادة أدخلته",
                        onAction = { store.tryAttendance(booking.id) },
                    )
                }
            }
        }
        if (BookingRules.shouldAskAttendance(booking, today)) {
            item { AttendanceQuestion(booking) }
        }
        state.visitOf(booking.id)?.let { visit ->
            item { SectionTitle("التشخيص والوصفة") }
            item { VisitCard(visit, state.scriptsOf(visit.id), today, forDoctor = false) { router.go(Routes.visit(visit.id)) } }
        }
        if (booking.status == BookingStatus.DISPUTED) {
            item {
                NoteBox(
                    "سجّلنا أنك حضرت والعيادة لم تثبت حضورك. عند تكرار ذلك تُنبَّه العيادة ثم يُوقف حسابها.",
                    icon = AppIcons.Shield,
                    tone = Tone.DANGER,
                )
            }
        }
        if (booking.stars > 0 || BookingRules.canRate(booking, state.bookings)) {
            item {
                AppCard {
                    Text(
                        if (booking.stars > 0) "تقييمك" else "كيف كانت زيارتك؟",
                        Modifier.fillMaxWidth(),
                        style = AppType.heading,
                        textAlign = TextAlign.Center,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        StarInput(
                            booking.stars,
                            {
                                store.rateBooking(booking.id, it)
                                message("شكراً، وصل تقييمك")
                            },
                            enabled = booking.stars == 0,
                        )
                    }
                }
            }
        }
        if (booking.isOpen && booking.day >= today) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("تغيير الموعد", { router.go(Routes.move(booking.id)) }, Modifier.weight(1f))
                    SecondaryButton("إلغاء الحجز", { cancelling = true }, Modifier.weight(1f), danger = true)
                }
            }
        } else if (state.provider(booking.providerId) != null) {
            item {
                SecondaryButton(
                    "احجز موعداً آخر", { router.go(Routes.profileOf(booking.providerId)) },
                    Modifier.fillMaxWidth(), icon = AppIcons.Repeat,
                )
            }
        }
    }

    if (cancelling) {
        ConfirmDialog(
            title = "إلغاء الحجز؟",
            text = "موعدك عند ${booking.providerName} ${Fmt.fullDate(booking.day)} الساعة ${Fmt.time(booking.minute)}.",
            confirm = "إلغاء الحجز",
            onConfirm = {
                store.cancelBooking(booking.id)
                message("أُلغي الحجز")
            },
            onDismiss = { cancelling = false },
            danger = true,
        )
    }
}

@Composable
private fun BookingSummary(booking: Booking, today: Long) {
    AppCard {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ProviderFace(booking.providerType, booking.providerName)
            TwoLines(booking.providerName, "${booking.detail} · ${booking.area}", Modifier.weight(1f))
            Badge(BookingRules.statusLabel(booking.status, forProvider = false), booking.status.tone(forProvider = false))
        }
        if (booking.sessionsTotal > 1) SessionProgress(booking.session, booking.sessionsTotal)
        BookingTime(booking.day, booking.minute, today)
        KeyValue("المراجع", if (booking.relative.isBlank()) booking.patientName else "${booking.patientName} (${booking.relative})")
        KeyValue("السعر، يُدفع في العيادة", Fmt.money(booking.price))
    }
}

@Composable
private fun AttendanceCode(booking: Booking, today: Long) {
    if (booking.day != today) {
        NoteBox("يظهر رمز الحضور هنا يوم الموعد.", icon = AppIcons.Qr)
        return
    }
    AppCard {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("أظهر هذا الرمز في الاستقبال", style = AppType.heading)
            QrCode("pharmacy:${booking.id}:${booking.code}", Modifier.widthIn(max = 200.dp))
            Text(booking.code, style = AppType.hero, color = colors.primaryText)
            Text("يصلح اليوم فقط، ومرة واحدة", style = AppType.small, color = colors.muted)
        }
    }
}

@Composable
private fun AttendanceQuestion(booking: Booking) {
    val store = LocalApp.current.store
    val message = LocalMessage.current
    AppCard {
        TwoLines(
            "هل حضرت هذا الموعد؟",
            if (booking.status == BookingStatus.NO_SHOW) "سجّلت العيادة أنك لم تحضر." else "مضى الموعد ولم تسجّل العيادة حضورك.",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(
                "نعم، حضرت",
                {
                    store.answerAttendance(booking.id, attended = true)
                    message("شكراً، سنراجع الأمر مع العيادة")
                },
                Modifier.weight(1f),
            )
            SecondaryButton("لا، لم أحضر", { store.answerAttendance(booking.id, attended = false) }, Modifier.weight(1f))
        }
    }
}
