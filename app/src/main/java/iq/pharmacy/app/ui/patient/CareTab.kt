package iq.pharmacy.app.ui.patient

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.Dose
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.Moment
import iq.pharmacy.app.core.ScriptStatus
import iq.pharmacy.app.core.Treatment
import iq.pharmacy.app.core.Treatments
import iq.pharmacy.app.core.Visit
import iq.pharmacy.app.core.activeTreatments
import iq.pharmacy.app.core.dosesOn
import iq.pharmacy.app.core.nextDose
import iq.pharmacy.app.core.pharmaciesFor
import iq.pharmacy.app.core.scriptsOf
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.Avatar
import iq.pharmacy.app.ui.components.Badge
import iq.pharmacy.app.ui.components.CheckCircle
import iq.pharmacy.app.ui.components.ConfirmDialog
import iq.pharmacy.app.ui.components.DividerLine
import iq.pharmacy.app.ui.components.EmptyState
import iq.pharmacy.app.ui.components.IconTile
import iq.pharmacy.app.ui.components.KeyValue
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.PickerField
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.ProgressBar
import iq.pharmacy.app.ui.components.SecondaryButton
import iq.pharmacy.app.ui.components.SectionTitle
import iq.pharmacy.app.ui.components.Segmented
import iq.pharmacy.app.ui.components.TabScreen
import iq.pharmacy.app.ui.components.TabTitle
import iq.pharmacy.app.ui.components.TimeSheet
import iq.pharmacy.app.ui.components.Tone
import iq.pharmacy.app.ui.components.TryDispense
import iq.pharmacy.app.ui.components.TwoLines
import iq.pharmacy.app.ui.components.VisitCard
import iq.pharmacy.app.ui.components.pharmacyChoices
import iq.pharmacy.app.ui.components.visitDetails
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

/** جرعات اليوم وعلاجات المراجع، ثم سجل مراجعاته: كل مراجعة بتشخيصها ووصفتها وما صُرف منها. */
@Composable
fun CareTab(state: AppState) {
    val now = LocalApp.current.store.now()
    var records by rememberSaveable { mutableStateOf(false) }
    TabScreen {
        item { TabTitle("علاجي") }
        item {
            Segmented(listOf(false to "جرعات اليوم", true to "مراجعاتي"), records, { records = it }, Modifier.fillMaxWidth())
        }
        if (records) myVisits(state, now) else treatments(state, now)
    }
}

private fun LazyListScope.treatments(state: AppState, now: Moment) {
    val doses = state.dosesOn(now.day)
    val active = state.activeTreatments(now.day)
    val past = state.treatments - active.toSet()
    if (state.treatments.isEmpty()) {
        item {
            EmptyState(AppIcons.Pill, "لا علاج حالياً", "عندما يكتب لك الطبيب وصفة وتصرفها الصيدلية، تظهر هنا مواعيد كل جرعة.")
        }
        return
    }
    if (active.isNotEmpty() && !state.remindersOn) item { ReminderOffer() }
    if (doses.isNotEmpty()) {
        item { DayProgress(doses.count { it.taken }, doses.size) }
        doses.groupBy { it.minute }.forEach { (minute, group) ->
            item(key = "time-$minute") { DoseCard(minute, group, now) }
        }
        if (doses.any { it.isMissed(now) }) {
            item { NoteBox("فاتتك جرعة؟ اسأل الصيدلي متى تأخذها، ولا تضاعف الجرعة التالية.") }
        }
    } else if (active.isNotEmpty()) {
        item { NoteBox("لا جرعات اليوم. تبدأ جرعاتك غداً.", icon = AppIcons.Clock) }
    }
    if (active.isNotEmpty()) item { SectionTitle("علاجي الحالي") }
    active.forEach { treatment -> item(key = treatment.id) { TreatmentCard(treatment, now.day) } }
    if (past.isNotEmpty()) item { SectionTitle("علاج انتهى أو أوقفته") }
    past.forEach { treatment -> item(key = treatment.id) { TreatmentCard(treatment, now.day) } }
}

@Composable
private fun DayProgress(taken: Int, total: Int) {
    AppCard(padding = 14.dp, spacing = 10.dp) {
        Text(if (taken == total) "أخذت كل جرعات اليوم" else "جرعات اليوم: أخذت $taken من $total", style = AppType.heading)
        ProgressBar(taken / total.toFloat())
    }
}

/** كل ما يؤخذ في وقت واحد. الضغط على السطر يسجّل الجرعة أو يلغي تسجيلها. */
@Composable
private fun DoseCard(minute: Int, doses: List<Dose>, now: Moment) {
    val store = LocalApp.current.store
    AppCard(padding = 14.dp, spacing = 8.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Fmt.time(minute), Modifier.weight(1f), style = AppType.heading)
            when {
                doses.all { it.taken } -> Badge("أخذتها", Tone.OK)
                doses.any { it.isMissed(now) } -> Badge("فاتت", Tone.WARN)
                minute <= now.minute -> Badge("حان وقتها", Tone.INFO)
            }
        }
        doses.forEach { dose ->
            DividerLine()
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .toggleable(value = dose.taken, role = Role.Checkbox) { store.setTaken(dose, it) },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CheckCircle(dose.taken)
                TwoLines(dose.treatment.title(), dose.line(), Modifier.weight(1f))
            }
        }
    }
}

private fun Treatment.title(): String = if (person.isEmpty()) name else "$name ($person)"

private fun Dose.line(): String =
    listOf(treatment.dose, if (treatment.food.ordinal == 0) "" else treatment.food.label, treatment.note).filter { it.isNotBlank() }.joinToString(" · ")

@Composable
private fun TreatmentCard(treatment: Treatment, today: Long) {
    val router = LocalRouter.current
    val last = Treatments.lastDay(treatment)
    AppCard(onClick = { router.go(Routes.treatment(treatment.id)) }, padding = 14.dp, spacing = 8.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(AppIcons.Pill)
            TwoLines(treatment.title(), "${treatment.dose} · ${treatment.schedule}", Modifier.weight(1f))
        }
        Text(
            when {
                treatment.stoppedOn != null -> "أوقفته ${Fmt.date(treatment.stoppedOn, today)}"
                last == null -> "علاج مستمر"
                last < today -> "انتهى ${Fmt.date(last, today)}"
                last == today -> "آخر يوم اليوم"
                else -> "ينتهي ${Fmt.date(last, today)}"
            },
            style = AppType.small,
            color = colors.muted,
        )
    }
}

/** بطاقة الرئيسية: أقرب جرعة لم تؤخذ اليوم. */
@Composable
fun TodayDoses(doses: List<Dose>, onOpen: () -> Unit) {
    val store = LocalApp.current.store
    val message = LocalMessage.current
    val now = store.now()
    val next = doses.nextDose(now)
    val missed = doses.count { it.isMissed(now) }
    AppCard(onClick = onOpen, padding = 14.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(AppIcons.Pill)
            TwoLines(
                "علاجك اليوم",
                when {
                    next != null -> "${Fmt.time(next.minute)} · ${next.treatment.title()}، ${next.treatment.dose}"
                    missed > 0 -> "فاتتك ${Fmt.doses(missed)} اليوم"
                    else -> "أخذت كل جرعات اليوم"
                },
                Modifier.weight(1f),
            )
            // لا يظهر الزر قبل وقت الجرعة بأكثر من ساعة، حتى لا تُسجَّل بالخطأ
            if (next != null && next.minute <= now.minute + 60) {
                PrimaryButton(
                    "أخذته",
                    {
                        store.setTaken(next, true)
                        message("سُجّلت جرعة ${Fmt.time(next.minute)}")
                    },
                )
            } else {
                Badge(
                    "${doses.count { it.taken }} من ${doses.size}",
                    if (next != null) Tone.INFO else if (missed > 0) Tone.WARN else Tone.OK,
                )
            }
        }
    }
}

@Composable
fun TreatmentScreen(state: AppState, treatmentId: String) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val today = store.now().day
    val treatment = state.treatments.firstOrNull { it.id == treatmentId } ?: return MissingScreen()
    val visit = state.visits.firstOrNull { it.id == treatment.visitId }
    val active = Treatments.isActive(treatment, today)
    val last = Treatments.lastDay(treatment)
    var changing by remember { mutableIntStateOf(-1) }
    var stopping by remember { mutableStateOf(false) }

    AppScreen(title = treatment.name, onBack = router::back) {
        if (treatment.stoppedOn != null) {
            item {
                val on = Fmt.date(treatment.stoppedOn, today)
                if (treatment.stoppedByDoctor) {
                    NoteBox("أوقفه طبيبك أو غيّر جرعته $on. اتبع ما في «علاجي الحالي».", icon = AppIcons.Info, tone = Tone.WARN)
                } else {
                    NoteBox(
                        "أوقفت هذا العلاج $on، ولا يصلك تذكير به.",
                        icon = AppIcons.Info, tone = Tone.WARN, action = "استئناف العلاج", onAction = { store.resumeTreatment(treatment.id) },
                    )
                }
            }
        }
        item {
            AppCard(spacing = 10.dp) {
                if (treatment.person.isNotEmpty()) KeyValue("لمن", treatment.person)
                KeyValue("الجرعة", treatment.dose)
                if (treatment.food.ordinal > 0) KeyValue("مع الأكل", treatment.food.label)
                if (treatment.note.isNotBlank()) KeyValue("ملاحظة", treatment.note)
                KeyValue("بدأ", Fmt.date(treatment.startDay, today))
                KeyValue("ينتهي", if (last == null) "مستمر" else Fmt.date(last, today))
                KeyValue(
                    "الجرعات التي أخذتها",
                    if (treatment.days == 0) Fmt.number(treatment.taken.size) else "${treatment.taken.size} من ${treatment.days * treatment.times.size}",
                )
            }
        }
        if (active) {
            item { SectionTitle("مواعيد الجرعات") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    treatment.times.forEachIndexed { index, minute ->
                        PickerField(if (treatment.times.size == 1) "وقت الجرعة" else "الجرعة ${index + 1}", Fmt.time(minute), { changing = index })
                    }
                    Text("غيّر الساعة لتناسب يومك. عدد الجرعات يحدده الطبيب.", style = AppType.small, color = colors.muted)
                }
            }
        }
        if (visit != null) {
            item { SectionTitle("من مراجعتك") }
            item { VisitCard(visit, state.scriptsOf(visit.id), today, forDoctor = false) { router.go(Routes.visit(visit.id)) } }
        }
        if (active) {
            item { SecondaryButton("إيقاف العلاج", { stopping = true }, Modifier.fillMaxWidth(), danger = true) }
        }
    }
    if (changing in treatment.times.indices) {
        val index = changing
        TimeSheet("وقت الجرعة", treatment.times[index], { changing = -1 }) { picked ->
            if (picked != treatment.times[index] && picked in treatment.times) {
                message("عندك جرعة أخرى من هذا العلاج في الوقت نفسه")
            } else {
                store.setTimes(treatment.id, treatment.times.mapIndexed { other, minute -> if (other == index) picked else minute })
            }
        }
    }
    if (stopping) {
        ConfirmDialog(
            title = "إيقاف العلاج؟",
            text = "اسأل طبيبك قبل أن توقف علاجاً وصفه لك. يتوقف التذكير، وتستطيع استئنافه من هنا.",
            confirm = "أوقف العلاج",
            onConfirm = { store.stopTreatment(treatment.id) },
            onDismiss = { stopping = false },
            danger = true,
        )
    }
}

private fun LazyListScope.myVisits(state: AppState, now: Moment) {
    val mine = state.visits.filter { it.byMe }.sortedWith(compareByDescending<Visit> { it.day }.thenByDescending { it.minute })
    if (mine.isEmpty()) {
        item { EmptyState(AppIcons.Document, "لا مراجعات بعد", "يُحفظ هنا كل تشخيص ووصفة يكتبها طبيبك.") }
    }
    mine.forEach { visit ->
        item(key = visit.id) {
            val router = LocalRouter.current
            VisitCard(visit, state.scriptsOf(visit.id), now.day, forDoctor = false) { router.go(Routes.visit(visit.id)) }
        }
    }
}

/** مراجعة واحدة كما يراها المراجع. */
@Composable
fun VisitScreen(state: AppState, visitId: String) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val today = store.now().day
    val visit = state.visits.firstOrNull { it.id == visitId } ?: return MissingScreen()
    AppScreen(title = "مراجعتي", onBack = router::back) {
        item {
            AppCard(padding = 14.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(visit.doctorName)
                    TwoLines(visit.doctorName, "${visit.specialty} · ${Fmt.fullDate(visit.day)}، ${Fmt.time(visit.minute)}", Modifier.weight(1f))
                }
                if (visit.relative.isNotEmpty()) KeyValue("المراجع", "${visit.relative} ${visit.patientName}")
            }
        }
        visitDetails(visit, state.scriptsOf(visit.id), today) { script ->
            if (script.notGiven.isNotEmpty()) {
                SecondaryButton(
                    if (script.status == ScriptStatus.DISPENSED) "أرسل الباقي إلى صيدلية أخرى" else "تغيير الصيدلية",
                    { router.go(Routes.moveScript(script.id)) },
                    Modifier.fillMaxWidth(), icon = AppIcons.Repeat,
                )
            }
            TryDispense(state, script)
        }
    }
}

/** يختار المراجع صيدلية غير التي اختارها الطبيب، لأن الدواء غير متوفر فيها أو لأنها بعيدة. */
@Composable
fun MoveScriptScreen(state: AppState, scriptId: String) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val now = store.now()
    // تبقى الوصفة كما كانت أثناء إغلاق الصفحة، لأنها تنتقل إلى الصيدلية الجديدة
    val script = remember { state.scripts.firstOrNull { it.id == scriptId } } ?: return MissingScreen()
    val wanted = script.notGiven
    val matches = remember { state.pharmaciesFor(wanted, now.day).filter { it.pharmacy.id != script.pharmacyId } }
    AppScreen(title = "اختر صيدلية أخرى", onBack = router::back) {
        item {
            Text(
                "ينتقل إليها ${Fmt.medicines(wanted.size)} من وصفة ${script.doctorName}.",
                style = AppType.body,
                color = colors.muted,
            )
        }
        pharmacyChoices(matches, wanted.size, now, "") { pharmacy ->
            router.back()
            if (store.moveScript(script.id, pharmacy.id) != null) message("وصلت وصفتك إلى ${pharmacy.name}")
        }
    }
}
