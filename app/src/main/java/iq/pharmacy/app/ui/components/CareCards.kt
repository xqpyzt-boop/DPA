package iq.pharmacy.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.DoctorScript
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.Given
import iq.pharmacy.app.core.Moment
import iq.pharmacy.app.core.PharmacyMatch
import iq.pharmacy.app.core.PrescribedMedicine
import iq.pharmacy.app.core.Provider
import iq.pharmacy.app.core.ProviderType
import iq.pharmacy.app.core.ScriptStatus
import iq.pharmacy.app.core.Visit
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

private class Last<T>(var value: T)

/** يبقي آخر قيمة ظاهرة أثناء إغلاق الصفحة، بعد أن يُحذف العنصر من القائمة. */
@Composable
fun <T : Any> rememberLast(value: T?): T? {
    val last = remember { Last(value) }
    if (value != null) last.value = value
    return last.value
}

fun DoctorScript.label(): String = when (status) {
    ScriptStatus.SENT -> "بانتظار الصيدلية"
    ScriptStatus.DISPENSED -> if (notGiven.isEmpty()) "صُرفت" else "صُرف بعضها"
    ScriptStatus.UNAVAILABLE -> "غير متوفرة"
}

fun DoctorScript.tone(): Tone = when (status) {
    ScriptStatus.SENT -> Tone.INFO
    ScriptStatus.DISPENSED -> if (notGiven.isEmpty()) Tone.OK else Tone.WARN
    ScriptStatus.UNAVAILABLE -> Tone.DANGER
}

/** علاج واحد كما كتبه الطبيب، ومعه رد الصيدلية إن وصل. */
@Composable
fun MedicineLine(medicine: PrescribedMedicine, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(medicine.name, style = AppType.strong)
            Text("${medicine.dose} · ${medicine.schedule}", style = AppType.small, color = colors.muted)
            if (medicine.note.isNotBlank()) Text(medicine.note, style = AppType.small)
        }
        when {
            medicine.stopped -> Badge("أوقفه الطبيب", Tone.DANGER)
            medicine.given == Given.YES -> Badge("صُرف", Tone.OK)
            medicine.given == Given.NO -> Badge("غير متوفر", Tone.WARN)
        }
    }
}

/** بطاقة مراجعة في سجل الطبيب أو في سجل المراجع. */
@Composable
fun VisitCard(visit: Visit, scripts: List<DoctorScript>, today: Long, forDoctor: Boolean, onClick: () -> Unit) {
    val count = scripts.sumOf { it.medicines.size }
    AppCard(onClick = onClick, padding = 14.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(if (forDoctor) visit.patientName else visit.doctorName)
            TwoLines(if (forDoctor) visit.patientName else visit.doctorName, visit.diagnosis, Modifier.weight(1f))
            scripts.firstOrNull()?.let { Badge(it.label(), it.tone()) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            IconLabel(AppIcons.Calendar, Fmt.date(visit.day, today))
            IconLabel(AppIcons.Pill, if (count == 0) "بلا علاج" else Fmt.medicines(count))
        }
    }
}

/** المراجعة كاملة: التشخيص، ثم كل وصفة وما صُرف منها. [actions] أزرار تظهر أسفل الوصفة. */
fun LazyListScope.visitDetails(visit: Visit, scripts: List<DoctorScript>, today: Long, actions: @Composable ColumnScope.(DoctorScript) -> Unit) {
    item {
        AppCard {
            Labelled("التشخيص") { Text(visit.diagnosis, style = AppType.screen) }
            if (visit.advice.isNotBlank()) {
                DividerLine()
                Labelled("ملاحظات الطبيب") { Text(visit.advice, style = AppType.body) }
            }
        }
    }
    if (visit.changes.isNotEmpty()) {
        item {
            AppCard(spacing = 8.dp) {
                Text("تغييرات الطبيب على العلاج", style = AppType.heading)
                visit.changes.forEach { change ->
                    DividerLine()
                    Text(change.text, style = AppType.body)
                    Text("${Fmt.date(change.day, today)}، ${Fmt.time(change.minute)}", style = AppType.small, color = colors.muted)
                }
            }
        }
    }
    if (scripts.isEmpty()) {
        item { NoteBox("لا علاج في هذه المراجعة.", icon = AppIcons.Pill) }
    }
    scripts.forEach { script ->
        item(key = script.id) {
            AppCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(ProviderType.PHARMACY.icon)
                    TwoLines(script.pharmacyName, "أُرسلت ${Fmt.date(script.day, today)} الساعة ${Fmt.time(script.minute)}", Modifier.weight(1f))
                    Badge(script.label(), script.tone())
                }
                script.medicines.forEach { medicine ->
                    DividerLine()
                    MedicineLine(medicine)
                }
                if (script.total > 0) {
                    DividerLine()
                    KeyValue("ما دُفع في الصيدلية", Fmt.money(script.total))
                }
                actions(script)
            }
        }
    }
}

@Composable
private fun Labelled(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = AppType.smallStrong, color = colors.muted)
        content()
    }
}

/** للتجربة فقط: الصيدليات المثال لا يوجد فيها من يستلم الوصفة. ننقلها إلى صيدلية هذا الهاتف، أو نصرفها كأن الصيدلية فعلت. */
@Composable
fun TryDispense(state: AppState, script: DoctorScript) {
    val store = LocalApp.current.store
    if (script.status != ScriptStatus.SENT || state.isMine(script.pharmacyId)) return
    val mine = state.accounts.firstOrNull { it.type == ProviderType.PHARMACY }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        NoteBox(
            "للتجربة: ${script.pharmacyName} صيدلية مثال، فلا يوجد فيها من يستلم الوصفة.",
            action = "اصرفها كأن الصيدلية فعلت",
            onAction = { store.tryDispense(script.id) },
        )
        if (mine != null) {
            SecondaryButton("أرسلها إلى صيدليتي", { store.moveScript(script.id, mine.id) }, Modifier.fillMaxWidth())
        }
    }
}

/** الصيدليات مرتبة حسب ما يتوفر عندها من الوصفة. يختار منها الطبيب، أو المراجع إذا أراد تغييرها. */
fun LazyListScope.pharmacyChoices(matches: List<PharmacyMatch>, wanted: Int, now: Moment, selected: String, onPick: (Provider) -> Unit) {
    // في التجربة: صيدلية هذا الهاتف هي الوحيدة التي تستلم فعلاً، فنفصلها عن الأمثلة
    val (mine, examples) = matches.partition { it.pharmacy.mine }
    fun choices(group: List<PharmacyMatch>) = group.forEach { match ->
        item(key = match.pharmacy.id) {
            PharmacyChoice(match, wanted, isOpenNow(match.pharmacy.schedule, now), match.pharmacy.id == selected) { onPick(match.pharmacy) }
        }
    }
    if (mine.isNotEmpty()) {
        item { SectionTitle("صيدليتك") }
        choices(mine)
    }
    item { SectionTitle("صيدليات مثال") }
    item {
        Text(
            "للتجربة فقط: لا يوجد فيها من يستلم الوصفة." + if (mine.isEmpty()) " لتستلمها بنفسك، أضف صيدلية من «حسابي»." else "",
            style = AppType.small,
            color = colors.muted,
        )
    }
    choices(examples)
}

@Composable
private fun PharmacyChoice(match: PharmacyMatch, wanted: Int, open: Boolean, selected: Boolean, onClick: () -> Unit) {
    val pharmacy = match.pharmacy
    AppCard(onClick = onClick, padding = 14.dp, spacing = 10.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(ProviderType.PHARMACY.icon)
            TwoLines(
                pharmacy.name,
                listOf(pharmacy.area, Fmt.distance(pharmacy.distanceKm)).filter { it.isNotBlank() }.joinToString(" · "),
                Modifier.weight(1f),
            )
            if (selected) {
                CheckCircle(checked = true)
            } else {
                Icon(AppIcons.Forward, contentDescription = null, modifier = Modifier.size(20.dp), tint = colors.muted)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            when (match.available) {
                wanted -> Badge("كل الأدوية متوفرة", Tone.OK)
                0 -> Badge("لا يتوفر منها شيء", Tone.DANGER)
                else -> Badge("يتوفر ${match.available} من $wanted", Tone.WARN)
            }
            Text(if (open) "مفتوح الآن" else "مغلق الآن", style = AppType.captionStrong, color = if (open) colors.ok else colors.muted)
        }
    }
}
