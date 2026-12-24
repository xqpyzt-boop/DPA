package iq.pharmacy.app.ui.provider

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.Allergies
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.ArabicSearch
import iq.pharmacy.app.core.Booking
import iq.pharmacy.app.core.Diagnoses
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.Food
import iq.pharmacy.app.core.Given
import iq.pharmacy.app.core.Medicine
import iq.pharmacy.app.core.MedicineSuggestion
import iq.pharmacy.app.core.MedicineSuggestions
import iq.pharmacy.app.core.PrescribedMedicine
import iq.pharmacy.app.core.ProviderAccount
import iq.pharmacy.app.core.ScriptStatus
import iq.pharmacy.app.core.Treatments
import iq.pharmacy.app.core.Visit
import iq.pharmacy.app.core.VisitDraft
import iq.pharmacy.app.core.givenIn
import iq.pharmacy.app.core.medicine
import iq.pharmacy.app.core.pharmaciesFor
import iq.pharmacy.app.core.provider
import iq.pharmacy.app.core.scriptsOf
import iq.pharmacy.app.core.visitOf
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.AppTextField
import iq.pharmacy.app.ui.components.Avatar
import iq.pharmacy.app.ui.components.Badge
import iq.pharmacy.app.ui.components.ChipFlow
import iq.pharmacy.app.ui.components.ChoiceChip
import iq.pharmacy.app.ui.components.ConfirmDialog
import iq.pharmacy.app.ui.components.DividerLine
import iq.pharmacy.app.ui.components.EmptyState
import iq.pharmacy.app.ui.components.LinkButton
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.MedicineLine
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.PickerField
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.QuantityStepper
import iq.pharmacy.app.ui.components.SecondaryButton
import iq.pharmacy.app.ui.components.SectionTitle
import iq.pharmacy.app.ui.components.TabScreen
import iq.pharmacy.app.ui.components.TabTitle
import iq.pharmacy.app.ui.components.TimeSheet
import iq.pharmacy.app.ui.components.Tone
import iq.pharmacy.app.ui.components.TryDispense
import iq.pharmacy.app.ui.components.TwoLines
import iq.pharmacy.app.ui.components.VisitCard
import iq.pharmacy.app.ui.components.pharmacyChoices
import iq.pharmacy.app.ui.components.rememberLast
import iq.pharmacy.app.ui.components.visitDetails
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.patient.MissingScreen
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

/** زر «كتابة المراجعة»، أو «إكمال المراجعة» إذا بدأها الطبيب ولم يحفظها. */
@Composable
fun WriteVisitButton(state: AppState, booking: Booking, modifier: Modifier = Modifier, large: Boolean = false) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val started = state.drafts.any { it.bookingId == booking.id }
    PrimaryButton(
        if (started) "إكمال المراجعة" else "كتابة المراجعة",
        {
            store.openDraft(booking.id)
            router.go(Routes.visitEditor(booking.id))
        },
        modifier,
        icon = AppIcons.Document,
        large = large,
    )
}

/** التشخيص والوصفة والصيدلية في صفحة واحدة. كل ما يُكتب يُحفظ فوراً كمسودة. */
@Composable
fun VisitEditorScreen(state: AppState, bookingId: String) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val booking = state.bookings.firstOrNull { it.id == bookingId } ?: return MissingScreen()
    val draft = rememberLast(state.drafts.firstOrNull { it.bookingId == bookingId }) ?: return MissingScreen()
    // الحقلان يحتفظان بنصهما هنا، حتى لا يضيع حرف عند الكتابة السريعة
    var diagnosis by rememberSaveable { mutableStateOf(draft.diagnosis) }
    var advice by rememberSaveable { mutableStateOf(draft.advice) }
    var deleting by remember { mutableStateOf(false) }
    val pharmacy = state.provider(draft.pharmacyId)
    // ما استلمه المراجع: تغييره يصل إليه مباشرة، ولا يعود إلى الصيدلية
    val given = state.visitOf(bookingId)?.let { state.givenIn(it.id) }.orEmpty().map { it.id }.toSet()
    val before = state.visits.filter { it.doctorId == booking.providerId && it.patientName == booking.patientName && it.bookingId != booking.id }

    fun writeDiagnosis(text: String) {
        diagnosis = text
        store.editDraft(bookingId) { it.copy(diagnosis = text) }
    }

    fun leave() {
        store.leaveDraft(bookingId)
        router.back()
    }
    BackHandler { leave() }

    AppScreen(
        title = "مراجعة ${booking.patientName}",
        onBack = ::leave,
        bottom = {
            missingIn(draft)?.let { Text(it, style = AppType.small, color = colors.warn) }
            PrimaryButton(
                when {
                    given.isNotEmpty() -> "حفظ التعديل"
                    draft.medicines.isEmpty() || pharmacy == null -> "حفظ المراجعة"
                    else -> "حفظ وإرسال الوصفة"
                },
                {
                    val sentBefore = state.scripts.filter { it.status == ScriptStatus.SENT }
                    val id = store.finishVisit(bookingId)
                    if (id == null) {
                        message("اختر الصيدلية التي تصرف العلاج")
                    } else {
                        val sent = store.state.value.scriptsOf(id).firstOrNull { it.status == ScriptStatus.SENT && it !in sentBefore }
                        router.replace(Routes.record(id))
                        message(
                            when {
                                sent == null -> if (given.isEmpty()) "حُفظت المراجعة" else "حُفظ التعديل، ووصل إلى المراجع"
                                state.isMine(sent.pharmacyId) -> "وصلت الوصفة إلى ${sent.pharmacyName}"
                                else -> "أُرسلت إلى ${sent.pharmacyName}، وهي صيدلية مثال"
                            },
                        )
                    }
                },
                Modifier.fillMaxWidth(),
                enabled = draft.ready,
                large = true,
            )
        },
    ) {
        item { PatientStrip(booking, before) }
        item { SectionTitle("التشخيص") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppTextField(diagnosis, ::writeDiagnosis, "ما التشخيص؟", placeholder = "مثال: ارتفاع ضغط الدم", imeAction = ImeAction.Done)
                ChipFlow(Diagnoses.suggest(diagnosis), "", ::writeDiagnosis)
            }
        }
        item { SectionTitle("الوصفة") }
        if (given.isNotEmpty()) {
            item {
                NoteBox("استلم المراجع علاجه. تغيير الجرعة أو الإيقاف يصل إليه عند الحفظ، والعلاج الجديد وحده يذهب إلى الصيدلية.")
            }
        }
        draft.medicines.forEach { medicine ->
            item(key = medicine.id) {
                AppCard(padding = 14.dp, spacing = 8.dp) {
                    MedicineLine(if (medicine.id in given) medicine.copy(given = Given.YES) else medicine)
                    DividerLine()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinkButton(if (medicine.id in given) "تغيير الجرعة أو الدواء" else "تعديل", { router.go(Routes.visitMedicine(bookingId, medicine.id)) })
                        LinkButton(if (medicine.id in given) "إيقاف" else "حذف", { store.removeMedicine(bookingId, medicine.id) }, color = colors.danger)
                    }
                }
            }
        }
        item {
            SecondaryButton(
                if (draft.medicines.isEmpty()) "إضافة علاج" else "إضافة علاج آخر", { router.go(Routes.visitMedicine(bookingId)) },
                Modifier.fillMaxWidth(), icon = AppIcons.Plus,
            )
        }
        if (draft.medicines.any { it.id !in given }) {
            item {
                PickerField(
                    "الصيدلية التي تصرف الوصفة", pharmacy?.name.orEmpty(), { router.go(Routes.visitPharmacy(bookingId)) },
                    placeholder = "اختر الصيدلية",
                )
            }
            item { NoteBox("تصل إلى الصيدلية العلاجات ومواعيدها فقط. التشخيص والملاحظات لك وللمراجع.", icon = AppIcons.Shield) }
        }
        item {
            AppTextField(
                advice,
                { text ->
                    advice = text
                    store.editDraft(bookingId) { it.copy(advice = text) }
                },
                "ملاحظات للمراجع (اختياري)",
                placeholder = "مثال: مراجعة بعد أسبوعين مع التحليل",
                lines = 3,
            )
        }
        item { LinkButton("حذف هذه المسودة", { deleting = true }, color = colors.danger) }
    }
    if (deleting) {
        ConfirmDialog(
            title = "حذف المسودة؟",
            text = "يُمسح ما كتبته الآن ولم تحفظه. المراجعة المحفوظة من قبل لا تتغير.",
            confirm = "احذف المسودة",
            onConfirm = {
                store.dropDraft(bookingId)
                router.back()
            },
            onDismiss = { deleting = false },
            danger = true,
        )
    }
}

private fun missingIn(draft: VisitDraft): String? = when {
    draft.diagnosis.isBlank() -> "اكتب التشخيص لتحفظ المراجعة"
    draft.medicines.isNotEmpty() && draft.pharmacyId.isEmpty() -> "اختر الصيدلية التي تصرف الوصفة"
    else -> null
}

/** ما يحتاج الطبيب أن يعرفه قبل أن يكتب: الحساسية، وآخر مراجعة عنده. */
@Composable
private fun PatientStrip(booking: Booking, before: List<Visit>) {
    val router = LocalRouter.current
    val last = before.maxByOrNull { it.day }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppCard(padding = 14.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(booking.patientName)
                TwoLines(
                    booking.patientName,
                    if (last == null) "أول مراجعة عندك" else "آخر مراجعة: ${last.diagnosis}، ${Fmt.shortDate(last.day)}",
                    Modifier.weight(1f),
                )
                if (last != null) LinkButton("فتح", { router.go(Routes.record(last.id)) })
            }
        }
        if (booking.allergies.isBlank()) {
            Hint("لم يسجّل المراجع حساسية من دواء. اسأله قبل كتابة الوصفة.")
        } else {
            NoteBox("حساسية مسجّلة: ${booking.allergies}", icon = AppIcons.Alert, tone = Tone.DANGER)
        }
    }
}

/** علاج واحد: يبحث عنه الطبيب، ثم يحدد الجرعة والمواعيد والمدة. لا نختار عنه أياً منها. */
@Composable
fun MedicineEditorScreen(state: AppState, bookingId: String, lineId: String) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val draft = rememberLast(state.drafts.firstOrNull { it.bookingId == bookingId }) ?: return MissingScreen()
    val booking = state.bookings.firstOrNull { it.id == bookingId } ?: return MissingScreen()
    val old = draft.medicines.firstOrNull { it.id == lineId }
    val given = state.visitOf(bookingId)?.let { visit -> state.givenIn(visit.id).any { it.id == lineId } } == true
    var query by rememberSaveable { mutableStateOf("") }
    var medicineId by rememberSaveable { mutableStateOf(old?.medicineId.orEmpty()) }
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    var dose by rememberSaveable { mutableStateOf(old?.dose.orEmpty()) }
    var times by rememberSaveable { mutableStateOf(old?.times.orEmpty()) }
    var days by rememberSaveable { mutableIntStateOf(old?.days ?: NOT_CHOSEN) }
    var food by rememberSaveable { mutableStateOf(old?.food ?: Food.ANY) }
    var note by rememberSaveable { mutableStateOf(old?.note.orEmpty()) }
    val medicine = state.medicine(medicineId)
    val missing = when {
        dose.isBlank() -> "اختر الجرعة"
        times.isEmpty() -> "اختر عدد المرات في اليوم"
        days == NOT_CHOSEN -> "اختر مدة العلاج"
        else -> null
    }

    AppScreen(
        title = if (old == null) "إضافة علاج" else "تعديل العلاج",
        onBack = router::back,
        bottom = if (name.isEmpty()) {
            null
        } else {
            {
                if (missing != null) Text(missing, style = AppType.small, color = colors.warn)
                PrimaryButton(
                    if (old == null) "أضف إلى الوصفة" else "حفظ التعديل",
                    {
                        store.putMedicine(
                            bookingId,
                            PrescribedMedicine(
                                id = old?.id.orEmpty(), medicineId = medicineId, name = name, dose = dose.trim(), times = times,
                                days = days, food = food, note = note.trim(),
                            ),
                        )
                        router.back()
                    },
                    Modifier.fillMaxWidth(),
                    enabled = missing == null,
                    large = true,
                )
            }
        },
    ) {
        if (name.isEmpty()) {
            item {
                AppTextField(
                    query, { query = it }, "اسم العلاج",
                    placeholder = "اكتب أول حرفين، بالعربية أو الإنجليزية",
                    imeAction = ImeAction.Search,
                )
            }
            if (query.trim().length >= MedicineSuggestions.MIN_LETTERS) {
                item {
                    val found = remember(query, draft.diagnosis, state.visits) {
                        MedicineSuggestions.find(state, booking.providerId, draft.diagnosis, query)
                    }
                    Suggestions(found, booking.allergies, query.trim()) { id, chosen ->
                        medicineId = id
                        name = chosen
                    }
                }
            } else if (draft.diagnosis.isNotBlank()) {
                item { Hint("تظهر أولاً الأدوية التي وصفتها من قبل لـ«${draft.diagnosis}»، ثم أدوية صنفه.") }
            }
        } else {
            item {
                ChosenMedicine(name, medicine) {
                    medicineId = ""
                    name = ""
                    dose = ""
                }
            }
            if (given) item { Hint("المراجع يأخذ هذا العلاج الآن. إذا غيّرت الجرعة أو المواعيد أو المدة، تُحسب المدة من اليوم.") }
            val conflict = Allergies.conflict(booking.allergies, medicine ?: Medicine("", name, "", "", ""))
            if (conflict != null) {
                item {
                    NoteBox("انتبه: سجّل المراجع حساسية من $conflict، وهذا الدواء يخصها.", icon = AppIcons.Alert, tone = Tone.DANGER)
                }
            }
            item { SectionTitle("الجرعة") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChipFlow(Treatments.dosesFor(medicine), dose) { dose = it }
                    AppTextField(dose, { dose = it }, "أو اكتبها", placeholder = "مثال: 10 وحدات", imeAction = ImeAction.Done)
                }
            }
            item { SectionTitle("كم مرة في اليوم؟") }
            item { TimesPicker(times) { times = it } }
            item { SectionTitle("مدة العلاج") }
            item { DaysPicker(days) { days = it } }
            item { SectionTitle("مع الأكل") }
            item { ChipFlow(Food.entries.map { it.label }, food.label) { label -> food = Food.entries.first { it.label == label } } }
            item {
                AppTextField(note, { note = it }, "ملاحظة على هذا العلاج (اختياري)", placeholder = "مثال: عند الألم فقط", imeAction = ImeAction.Done)
            }
        }
    }
}

private const val NOT_CHOSEN = -1

@Composable
private fun Suggestions(found: List<MedicineSuggestion>, allergies: String, typed: String, onPick: (String, String) -> Unit) {
    AppCard(padding = 0.dp, spacing = 0.dp) {
        found.forEachIndexed { index, item ->
            val medicine = item.medicine
            if (index > 0) DividerLine()
            SuggestionRow(
                medicine.nameAr,
                medicine.details,
                when {
                    Allergies.conflict(allergies, medicine) != null -> "حساسية" to Tone.DANGER
                    item.before > 0 -> "وصفته من قبل" to Tone.OK
                    item.related -> medicine.category to Tone.INFO
                    else -> null
                },
            ) { onPick(medicine.id, medicine.nameAr) }
        }
        if (found.isNotEmpty()) DividerLine()
        SuggestionRow("استخدم «$typed» كما كتبته", "إذا لم تجده في القائمة", null) { onPick("", typed) }
    }
}

@Composable
private fun SuggestionRow(title: String, line: String, badge: Pair<String, Tone>?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = AppType.strong)
            Text(line, style = AppType.small, color = colors.muted)
        }
        if (badge != null) Badge(badge.first, badge.second)
    }
}

@Composable
private fun ChosenMedicine(name: String, medicine: Medicine?, onChange: () -> Unit) {
    AppCard(padding = 14.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            TwoLines(
                name,
                medicine?.details ?: "كتبته بنفسك",
                Modifier.weight(1f),
            )
            LinkButton("تغيير", onChange)
        }
    }
}

@Composable
private fun TimesPicker(times: List<Int>, onChange: (List<Int>) -> Unit) {
    val message = LocalMessage.current
    var changing by remember { mutableIntStateOf(NOT_CHOSEN) }
    val preset = Treatments.presets.firstOrNull { it.second.size == times.size && (times.size > 1 || it.second == times) }
        ?: Treatments.presets.firstOrNull { it.second.size == times.size }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ChipFlow(Treatments.presets.map { it.first }, preset?.first.orEmpty()) { label ->
            onChange(Treatments.presets.first { it.first == label }.second)
        }
        if (times.isNotEmpty()) {
            Hint("مواعيد الجرعات، اضغط على الوقت لتغييره:")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                times.forEachIndexed { index, minute -> ChoiceChip(Fmt.time(minute), selected = false, onClick = { changing = index }) }
            }
        }
    }
    val index = changing
    if (index in times.indices) {
        TimeSheet("وقت الجرعة", times[index], { changing = NOT_CHOSEN }) { picked ->
            val others = times.filterIndexed { other, _ -> other != index }
            // وقتان متساويان ينقصان عدد الجرعات من دون أن ينتبه الطبيب
            if (picked in others) message("توجد جرعة أخرى في هذا الوقت") else onChange((others + picked).sorted())
        }
    }
}

@Composable
private fun DaysPicker(days: Int, onChange: (Int) -> Unit) {
    val labels = Treatments.durations.associateWith { if (it == 0) "مستمر" else Fmt.days(it) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ChipFlow(labels.values.toList(), labels[days].orEmpty()) { label -> onChange(labels.entries.first { it.value == label }.key) }
        if (days > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("عدد الأيام", Modifier.weight(1f), style = AppType.body)
                QuantityStepper(days, { onChange(it.coerceIn(1, 365)) }, "عدد الأيام", removable = false)
            }
        }
    }
}

@Composable
fun VisitPharmacyScreen(state: AppState, bookingId: String) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val now = store.now()
    val draft = rememberLast(state.drafts.firstOrNull { it.bookingId == bookingId }) ?: return MissingScreen()
    val matches = remember(draft.medicines, now.day) { state.pharmaciesFor(draft.medicines, now.day) }
    AppScreen(title = "الصيدلية التي تصرف الوصفة", onBack = router::back) {
        pharmacyChoices(matches, draft.medicines.size, now, draft.pharmacyId) { pharmacy ->
            store.editDraft(bookingId) { it.copy(pharmacyId = pharmacy.id) }
            router.back()
        }
    }
}

/** سجل الطبيب: كل مراجعة بتشخيصها ووصفتها وما صُرف منها. */
@Composable
fun RecordsTab(state: AppState, account: ProviderAccount) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val today = store.now().day
    var query by rememberSaveable { mutableStateOf("") }
    val mine = state.visits.filter { it.doctorId == account.id }.sortedWith(compareByDescending<Visit> { it.day }.thenByDescending { it.minute })
    val shown = mine.filter { ArabicSearch.matches(query, it.patientName, it.diagnosis) }
    val started = state.drafts.mapNotNull { draft -> state.bookings.firstOrNull { it.id == draft.bookingId } }

    TabScreen {
        item { TabTitle("المراجعات", "كل مراجعة بتشخيصها ووصفتها وما صُرف منها") }
        if (started.isNotEmpty()) {
            item { SectionTitle("لم تكتمل بعد") }
            started.forEach { booking ->
                item(key = "draft-${booking.id}") {
                    AppCard(padding = 14.dp) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(booking.patientName)
                            TwoLines(booking.patientName, Fmt.date(booking.day, today), Modifier.weight(1f))
                        }
                        WriteVisitButton(state, booking, Modifier.fillMaxWidth())
                    }
                }
            }
        }
        if (mine.isEmpty()) {
            item { EmptyState(AppIcons.Document, "لا مراجعات محفوظة", "بعد تسجيل حضور المراجع، اكتب التشخيص والوصفة وستجدهما هنا.") }
        } else {
            item { AppTextField(query, { query = it }, "ابحث باسم المراجع أو التشخيص", imeAction = ImeAction.Search) }
            if (shown.isEmpty()) item { EmptyState(AppIcons.Search, "لا نتائج", "جرّب اسماً أو تشخيصاً آخر.") }
        }
        shown.forEach { visit ->
            item(key = visit.id) {
                VisitCard(visit, state.scriptsOf(visit.id), today, forDoctor = true) { router.go(Routes.record(visit.id)) }
            }
        }
    }
}

/** مراجعة محفوظة كما يراها الطبيب، مع رد الصيدلية. */
@Composable
fun RecordScreen(state: AppState, visitId: String) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val today = store.now().day
    val visit = state.visits.firstOrNull { it.id == visitId } ?: return MissingScreen()
    val scripts = state.scriptsOf(visit.id)
    AppScreen(
        title = "مراجعة ${visit.patientName}",
        onBack = router::back,
        bottom = if (state.bookings.none { it.id == visit.bookingId }) {
            null
        } else {
            {
                PrimaryButton(
                    "تعديل التشخيص أو العلاج",
                    {
                        store.openDraft(visit.bookingId)
                        router.go(Routes.visitEditor(visit.bookingId))
                    },
                    Modifier.fillMaxWidth(),
                    icon = AppIcons.Edit,
                    large = true,
                )
            }
        },
    ) {
        item {
            AppCard(padding = 14.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(visit.patientName)
                    TwoLines(visit.patientName, "${Fmt.fullDate(visit.day)}، ${Fmt.time(visit.minute)}", Modifier.weight(1f))
                }
            }
        }
        visitDetails(visit, scripts, today) { TryDispense(state, it) }
    }
}
