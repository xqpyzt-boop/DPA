package iq.pharmacy.app.ui.provider

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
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
import iq.pharmacy.app.core.AttendanceCheck
import iq.pharmacy.app.core.Booking
import iq.pharmacy.app.core.BookingRules
import iq.pharmacy.app.core.BookingStatus
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.ProviderAccount
import iq.pharmacy.app.core.ProviderType
import iq.pharmacy.app.core.Service
import iq.pharmacy.app.core.Standing
import iq.pharmacy.app.core.scriptsOf
import iq.pharmacy.app.core.takenSlots
import iq.pharmacy.app.core.visitOf
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.Avatar
import iq.pharmacy.app.ui.components.Badge
import iq.pharmacy.app.ui.components.BookingTime
import iq.pharmacy.app.ui.components.CODE_LENGTH
import iq.pharmacy.app.ui.components.CodeInput
import iq.pharmacy.app.ui.components.ConfirmDialog
import iq.pharmacy.app.ui.components.EmptyState
import iq.pharmacy.app.ui.components.IconLabel
import iq.pharmacy.app.ui.components.KeyValue
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.QuantityStepper
import iq.pharmacy.app.ui.components.RoundIconButton
import iq.pharmacy.app.ui.components.SecondaryButton
import iq.pharmacy.app.ui.components.SectionTitle
import iq.pharmacy.app.ui.components.Segmented
import iq.pharmacy.app.ui.components.SessionProgress
import iq.pharmacy.app.ui.components.SlotPicker
import iq.pharmacy.app.ui.components.TabScreen
import iq.pharmacy.app.ui.components.TabTitle
import iq.pharmacy.app.ui.components.Tone
import iq.pharmacy.app.ui.components.TwoLines
import iq.pharmacy.app.ui.components.VisitCard
import iq.pharmacy.app.ui.components.tone
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.patient.MissingScreen
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

private fun AppState.clinicBookings(): List<Booking> =
    bookings.filter { it.providerId == providerAccount?.id }.sortedWith(compareBy({ it.day }, { it.minute }))

private fun Booking.kind(): String = if (sessionsTotal > 1) "الجلسة $session من $sessionsTotal" else detail

@Composable
fun ClinicHomeTab(state: AppState, account: ProviderAccount) {
    val router = LocalRouter.current
    val today = LocalApp.current.store.now().day
    val all = state.clinicBookings()
    val todays = all.filter { it.day == today && it.status != BookingStatus.CANCELLED }
    val later = all.filter { it.day > today && it.status == BookingStatus.NEEDS_PROVIDER }
    val waiting = all.count { it.status == BookingStatus.NEEDS_PROVIDER && it.day >= today }

    TabScreen {
        item { ProviderGreeting(state, account) }
        placeReminder(account)
        item { FreePeriodCard(account) }
        if (BookingRules.standing(account.disputes) != Standing.GOOD) {
            item { StandingNote(account.disputes) }
        }
        item {
            StatRow(
                listOf(
                    StatItem(todays.size.toString(), "مواعيد اليوم"),
                    StatItem(waiting.toString(), "تحتاج تأكيدك", warn = waiting > 0),
                    ratingStat(state),
                ),
            )
        }
        item {
            PrimaryButton(
                "إدخال رمز الحضور", { router.go(Routes.ATTENDANCE_CODE) },
                Modifier.fillMaxWidth(), icon = AppIcons.Hash, large = true,
            )
        }
        if (later.isNotEmpty()) {
            item { SectionTitle("حجوزات جديدة تنتظر تأكيدك") }
            later.forEach { booking -> item(key = booking.id) { AppointmentCard(state, booking, today, showDate = true) } }
        }
        item { SectionTitle("مواعيد اليوم") }
        if (todays.isEmpty()) {
            item { AppCard { EmptyState(AppIcons.Calendar, "لا مواعيد اليوم", "تظهر هنا حجوزات المراجعين حالما تصل.") } }
        }
        todays.forEach { booking -> item(key = booking.id) { AppointmentCard(state, booking, today, showDate = false) } }
    }
}

private enum class Period(val label: String) { TODAY("اليوم"), NEXT("القادمة"), PAST("السابقة") }

@Composable
fun ClinicBookingsTab(state: AppState) {
    val today = LocalApp.current.store.now().day
    var period by rememberSaveable { mutableStateOf(Period.TODAY) }
    val all = state.clinicBookings()
    val shown = when (period) {
        Period.TODAY -> all.filter { it.day == today }
        Period.NEXT -> all.filter { it.day > today }
        Period.PAST -> all.filter { it.day < today }.reversed()
    }
    TabScreen {
        item { TabTitle("المواعيد") }
        item { Segmented(Period.entries.map { it to it.label }, period, { period = it }, Modifier.fillMaxWidth()) }
        if (shown.isEmpty()) {
            item { EmptyState(AppIcons.Calendar, "لا مواعيد هنا", "تظهر حجوزات المراجعين حالما تصل.") }
        }
        shown.forEach { booking ->
            item(key = booking.id) { AppointmentCard(state, booking, today, showDate = period != Period.TODAY) }
        }
    }
}

@Composable
private fun AppointmentCard(state: AppState, booking: Booking, today: Long, showDate: Boolean) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    AppCard(onClick = { router.go(Routes.clinicBooking(booking.id)) }, padding = 14.dp) {
        Row(
            Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.widthIn(min = 44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Fmt.clock(booking.minute), style = AppType.strong)
                Text(Fmt.period(booking.minute), style = AppType.caption, color = colors.muted)
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(colors.border))
            TwoLines(
                booking.patientName,
                if (showDate) "${booking.kind()} · ${Fmt.date(booking.day, today)}" else booking.kind(),
                Modifier.weight(1f),
            )
            Badge(BookingRules.statusLabel(booking.status, forProvider = true), booking.status.tone(forProvider = true))
        }
        if (booking.status == BookingStatus.NEEDS_PROVIDER) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(
                    "تأكيد",
                    {
                        store.acceptBooking(booking.id)
                        message("تأكد حجز ${booking.patientName}")
                    },
                    Modifier.weight(1f),
                )
                SecondaryButton("اعتذار", { router.go(Routes.clinicBooking(booking.id)) }, Modifier.weight(1f))
            }
        }
        if (booking.status == BookingStatus.ATTENDED && booking.providerType == ProviderType.DOCTOR) {
            val visit = state.visitOf(booking.id)
            if (visit == null) WriteVisitButton(state, booking, Modifier.fillMaxWidth()) else IconLabel(AppIcons.Document, visit.diagnosis)
        }
    }
}

@Composable
fun ClinicBookingScreen(state: AppState, bookingId: String) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val today = store.now().day
    val booking = state.bookings.firstOrNull { it.id == bookingId } ?: return MissingScreen()
    var declining by remember { mutableStateOf(false) }

    AppScreen(title = "تفاصيل الموعد", onBack = router::back) {
        item {
            AppCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(booking.patientName)
                    TwoLines(booking.patientName, booking.detail, Modifier.weight(1f))
                    Badge(BookingRules.statusLabel(booking.status, forProvider = true), booking.status.tone(forProvider = true))
                }
                if (booking.sessionsTotal > 1) SessionProgress(booking.session, booking.sessionsTotal)
                BookingTime(booking.day, booking.minute, today)
                KeyValue("السعر، يُدفع في العيادة", Fmt.money(booking.price))
            }
        }
        when (booking.status) {
            BookingStatus.NEEDS_PROVIDER -> item {
                PrimaryButton(
                    "تأكيد الموعد",
                    {
                        store.acceptBooking(booking.id)
                        message("تأكد الموعد")
                    },
                    Modifier.fillMaxWidth(),
                    large = true,
                )
            }
            BookingStatus.NEEDS_PATIENT -> item { NoteBox("بانتظار أن يؤكد المراجع هذا الموعد أو يغيّره.", icon = AppIcons.Clock) }
            BookingStatus.CONFIRMED -> {
                if (booking.day == today) {
                    item {
                        PrimaryButton(
                            "إدخال رمز الحضور", { router.go(Routes.ATTENDANCE_CODE) },
                            Modifier.fillMaxWidth(), icon = AppIcons.Hash, large = true,
                        )
                    }
                }
                if (booking.day <= today) {
                    item {
                        SecondaryButton(
                            "المراجع لم يحضر",
                            {
                                store.markNoShow(booking.id)
                                message("سُجّل الغياب، وسنسأل المراجع")
                            },
                            Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            BookingStatus.ATTENDED -> afterAttendance(state, booking, today)
            BookingStatus.NO_SHOW -> item { NoteBox("لا يُخصم من رصيدك حجز لم يحضره المراجع.") }
            BookingStatus.DISPUTED -> item {
                NoteBox("قال المراجع إنه حضر هذا الموعد. سُجّل خلاف على حسابك.", icon = AppIcons.Alert, tone = Tone.DANGER)
            }
            BookingStatus.CANCELLED -> Unit
        }
        if (booking.isOpen && booking.day >= today) {
            item { SecondaryButton("الاعتذار عن الموعد", { declining = true }, Modifier.fillMaxWidth(), danger = true) }
        }
    }
    if (declining) {
        ConfirmDialog(
            title = "الاعتذار عن الموعد؟",
            text = "يصل إشعار إلى ${booking.patientName} ليختار موعداً آخر.",
            confirm = "اعتذر",
            onConfirm = {
                store.declineBooking(booking.id)
                message("أُلغي الموعد")
            },
            onDismiss = { declining = false },
            danger = true,
        )
    }
}

/** بعد حضور المراجع: كتابة مراجعته، ثم موعد جلسته التالية. للطبيب فقط. */
private fun LazyListScope.afterAttendance(state: AppState, booking: Booking, today: Long) {
    if (booking.providerType != ProviderType.DOCTOR) return
    item {
        val router = LocalRouter.current
        val visit = state.visitOf(booking.id)
        if (visit == null) {
            WriteVisitButton(state, booking, Modifier.fillMaxWidth(), large = true)
        } else {
            VisitCard(visit, state.scriptsOf(visit.id), today, forDoctor = true) { router.go(Routes.record(visit.id)) }
        }
    }
    item {
        val router = LocalRouter.current
        val hasNext = state.bookings.any {
            it.providerId == booking.providerId && it.patientName == booking.patientName && it.session > booking.session &&
                it.sessionsTotal > 1 && it.status != BookingStatus.CANCELLED
        }
        if (hasNext) {
            NoteBox("حددت الجلسة التالية لهذا المراجع.", icon = AppIcons.CalendarCheck, tone = Tone.OK)
        } else {
            SecondaryButton(
                "تحديد الجلسة التالية", { router.go(Routes.nextSession(booking.id)) },
                Modifier.fillMaxWidth(), icon = AppIcons.CalendarCheck,
            )
        }
    }
}

@Composable
fun AttendanceCodeScreen(state: AppState) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val today = store.now().day
    var code by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<AttendanceCheck?>(null) }
    // يبقى بعد الرجوع من كتابة المراجعة
    var acceptedId by rememberSaveable { mutableStateOf("") }
    val accepted = state.bookings.firstOrNull { it.id == acceptedId }
    val samples = state.clinicBookings().filter { it.sample && it.day == today && it.status == BookingStatus.CONFIRMED }

    AppScreen(title = "إدخال رمز الحضور", onBack = router::back) {
        if (accepted != null) {
            item {
                AppCard {
                    EmptyState(AppIcons.Check, "تم تسجيل حضور ${accepted.patientName}", "${accepted.kind()} · ${Fmt.time(accepted.minute)}")
                }
            }
            afterAttendance(state, accepted, today)
            item {
                SecondaryButton(
                    "إدخال رمز آخر",
                    {
                        code = ""
                        result = null
                        acceptedId = ""
                    },
                    Modifier.fillMaxWidth(),
                )
            }
        } else {
            item {
                Text(
                    "اطلب من المراجع الرمز المكوّن من 4 أرقام في تطبيقه.",
                    Modifier.fillMaxWidth(),
                    style = AppType.body,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                )
            }
            item {
                CodeInput(
                    code,
                    { typed ->
                        code = typed
                        result = if (typed.length == CODE_LENGTH) store.enterAttendanceCode(typed) else null
                        acceptedId = (result as? AttendanceCheck.Accepted)?.booking?.id.orEmpty()
                    },
                    "رمز الحضور",
                    Modifier.fillMaxWidth(),
                    error = result != null,
                )
            }
            result?.let { failed ->
                item {
                    Text(
                        when (failed) {
                            is AttendanceCheck.WrongDay -> "هذا الرمز لموعد ${Fmt.fullDate(failed.day)}، ويصلح في يومه فقط."
                            AttendanceCheck.AlreadyUsed -> "استُخدم هذا الرمز من قبل."
                            else -> "لا يوجد موعد بهذا الرمز."
                        },
                        Modifier.fillMaxWidth(),
                        style = AppType.noteStrong,
                        color = colors.danger,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            if (samples.isNotEmpty()) {
                item { NoteBox("رموز المراجعين المثال اليوم:\n" + samples.joinToString("\n") { "${it.patientName}: ${it.code}" }) }
            }
        }
    }
}

@Composable
fun NextSessionScreen(state: AppState, bookingId: String) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val account = state.providerAccount ?: return MissingScreen()
    val booking = state.bookings.firstOrNull { it.id == bookingId } ?: return MissingScreen()
    var total by rememberSaveable { mutableIntStateOf(maxOf(booking.sessionsTotal, booking.session + 1)) }
    var day by rememberSaveable { mutableLongStateOf(-1L) }
    var minute by rememberSaveable { mutableIntStateOf(-1) }

    AppScreen(
        title = "الجلسة التالية",
        onBack = router::back,
        bottom = {
            PrimaryButton(
                "أرسل الموعد إلى المراجع",
                {
                    store.planNextSession(booking.id, total, day, minute)
                    router.back()
                    message("وصل الموعد إلى ${booking.patientName} ليؤكده")
                },
                Modifier.fillMaxWidth(),
                enabled = day >= 0 && minute >= 0,
                large = true,
            )
        },
    ) {
        item {
            AppCard {
                TwoLines(booking.patientName, "أكمل الجلسة ${booking.session}")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("عدد الجلسات كلها", Modifier.weight(1f), style = AppType.body)
                    QuantityStepper(total, { total = it.coerceIn(booking.session + 1, 40) }, "عدد الجلسات")
                }
            }
        }
        item { SectionTitle("موعد الجلسة ${booking.session + 1}") }
        item {
            SlotPicker(
                schedule = account.schedule,
                now = store.now(),
                taken = { state.takenSlots(booking.providerId, it) },
                day = day.takeIf { it >= 0 },
                minute = minute.takeIf { it >= 0 },
                firstDay = maxOf(store.now().day, booking.day) + 1,
            ) { pickedDay, pickedMinute ->
                day = pickedDay
                minute = pickedMinute ?: -1
            }
        }
    }
}

@Composable
fun ServicesTab(account: ProviderAccount) {
    val store = LocalApp.current.store
    var editing by remember { mutableStateOf<Service?>(null) }
    var adding by remember { mutableStateOf(false) }
    TabScreen {
        item { TabTitle("خدماتي وأسعارها", "يراها المراجع قبل الحجز") }
        item { PrimaryButton("إضافة خدمة", { adding = true }, Modifier.fillMaxWidth(), icon = AppIcons.Plus, large = true) }
        if (account.services.isEmpty()) {
            item { EmptyState(AppIcons.Document, "لا توجد خدمات", "أضف خدماتك بأسعارها حتى يحجزها المراجعون.") }
        }
        account.services.forEach { service ->
            item(key = service.id) {
                AppCard(onClick = { editing = service }, padding = 14.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        TwoLines(service.name, Fmt.money(service.price), Modifier.weight(1f))
                        RoundIconButton(AppIcons.Edit, "تعديل ${service.name}", { editing = service })
                        RoundIconButton(AppIcons.Trash, "حذف ${service.name}", { store.removeService(service.id) }, tint = colors.danger)
                    }
                }
            }
        }
    }
    val service = editing
    if (adding || service != null) {
        NamePriceDialog(
            title = if (service == null) "خدمة جديدة" else "تعديل الخدمة",
            name = service?.name.orEmpty(),
            price = service?.price,
            onDismiss = {
                adding = false
                editing = null
            },
        ) { name, price -> store.putService(service?.id, name, price) }
    }
}
