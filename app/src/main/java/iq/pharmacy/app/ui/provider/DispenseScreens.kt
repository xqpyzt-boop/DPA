package iq.pharmacy.app.ui.provider

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.AppStore
import iq.pharmacy.app.core.DoctorScript
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.PrescribedMedicine
import iq.pharmacy.app.core.ProviderAccount
import iq.pharmacy.app.core.ScriptStatus
import iq.pharmacy.app.core.StockItem
import iq.pharmacy.app.core.Treatments
import iq.pharmacy.app.core.medicine
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.Avatar
import iq.pharmacy.app.ui.components.Badge
import iq.pharmacy.app.ui.components.ConfirmDialog
import iq.pharmacy.app.ui.components.DividerLine
import iq.pharmacy.app.ui.components.IconTile
import iq.pharmacy.app.ui.components.KeyValue
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.MedicineLine
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.QuantityStepper
import iq.pharmacy.app.ui.components.SwitchLine
import iq.pharmacy.app.ui.components.Tone
import iq.pharmacy.app.ui.components.TwoLines
import iq.pharmacy.app.ui.components.label
import iq.pharmacy.app.ui.components.tone
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.patient.MissingScreen
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

private const val MOST_BOXES = 99

/** الوصفات التي أرسلها الأطباء إلى هذه الصيدلية. */
fun AppState.doctorScripts(account: ProviderAccount): List<DoctorScript> = scripts.filter { it.pharmacyId == account.id }

@Composable
fun ScriptCard(script: DoctorScript, today: Long) {
    val router = LocalRouter.current
    val open = { router.go(Routes.dispense(script.id)) }
    val waiting = script.status == ScriptStatus.SENT
    AppCard(onClick = open) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(AppIcons.Document)
            TwoLines(script.patientName, "${script.doctorName} · ${script.specialty}", Modifier.weight(1f))
            if (waiting) Badge("تنتظر الصرف", Tone.WARN) else Badge(script.label(), script.tone())
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${Fmt.date(script.day, today)}، ${Fmt.time(script.minute)}", style = AppType.small, color = colors.muted)
            Text(Fmt.medicines(script.medicines.size), style = AppType.noteStrong)
        }
        if (waiting) PrimaryButton("دقّق الوصفة", open, Modifier.fillMaxWidth())
    }
}

/** يدقق الصيدلي كل علاج، ويحدد ما يصرفه وعدد العلب، ثم يؤكد مرة واحدة. */
@Composable
fun DispenseScreen(state: AppState, scriptId: String) {
    val script = state.scripts.firstOrNull { it.id == scriptId } ?: return MissingScreen()
    if (script.status == ScriptStatus.SENT) DispenseForm(state, script) else DispensedScript(script)
}

@Composable
private fun DispenseForm(state: AppState, script: DoctorScript) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val today = store.now().day
    val stock = state.account(script.pharmacyId)?.stock.orEmpty().associateBy { it.medicineId }
    fun boxesFor(medicine: PrescribedMedicine): Int? = state.medicine(medicine.medicineId)?.let { Treatments.boxesFor(medicine, it.form) }

    // البداية: يُصرف كل ما هو متوفر، بعدد العلب الذي يكفي العلاج
    var given by rememberSaveable {
        mutableStateOf(script.medicines.filter { stock[it.medicineId]?.canSell(today) == true }.map { it.id })
    }
    var boxes by rememberSaveable { mutableStateOf(script.medicines.associate { it.id to (boxesFor(it) ?: 1) }) }
    var prices by rememberSaveable { mutableStateOf(emptyMap<String, String>()) }
    var confirming by remember { mutableStateOf(false) }

    val decisions = script.medicines.map { medicine ->
        val price = stock[medicine.medicineId]?.price ?: prices[medicine.id]?.toIntOrNull() ?: 0
        AppStore.Decision(medicine.id, medicine.id in given, boxes.getValue(medicine.id), price)
    }
    val chosen = decisions.filter { it.given }
    val total = chosen.sumOf { it.price * it.quantity }

    AppScreen(
        title = "وصفة ${script.patientName}",
        onBack = router::back,
        bottom = {
            PrimaryButton(
                if (chosen.isEmpty()) "أبلغ المراجع أنها غير متوفرة" else "تأكيد الصرف · ${Fmt.money(total)}",
                { confirming = true },
                Modifier.fillMaxWidth(),
                enabled = chosen.all { it.price > 0 },
                large = true,
            )
        },
    ) {
        item { ScriptHeader(script) }
        script.medicines.forEach { medicine ->
            item(key = medicine.id) {
                DispenseCard(
                    medicine = medicine,
                    item = stock[medicine.medicineId],
                    enough = boxesFor(medicine),
                    given = medicine.id in given,
                    boxes = boxes.getValue(medicine.id),
                    price = prices[medicine.id].orEmpty(),
                    onGive = { given = if (it) given + medicine.id else given - medicine.id },
                    onBoxes = { boxes = boxes + (medicine.id to it) },
                    onPrice = { prices = prices + (medicine.id to it) },
                )
            }
        }
    }
    if (confirming) {
        ConfirmDialog(
            title = if (chosen.isEmpty()) "الوصفة غير متوفرة؟" else "تأكيد الصرف؟",
            text = if (chosen.isEmpty()) {
                "يصل إشعار إلى المراجع ليختار صيدلية أخرى."
            } else {
                "تأكد من اسم كل علاج وتركيزه. بعد التأكيد يصل العلاج ومواعيده إلى المراجع، ولا يمكن التراجع."
            },
            confirm = if (chosen.isEmpty()) "أبلغه" else "دققتها، اصرف",
            onConfirm = {
                store.dispense(script.id, decisions)
                message(if (chosen.isEmpty()) "وصل ردك إلى المراجع" else "وصل العلاج ومواعيده إلى ${script.patientName}")
            },
            onDismiss = { confirming = false },
        )
    }
}

@Composable
private fun ScriptHeader(script: DoctorScript) {
    AppCard(padding = 14.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(script.patientName)
            TwoLines(script.patientName, "كتبها ${script.doctorName} · ${script.specialty}", Modifier.weight(1f))
        }
    }
}

@Composable
private fun DispenseCard(
    medicine: PrescribedMedicine,
    item: StockItem?,
    enough: Int?,
    given: Boolean,
    boxes: Int,
    price: String,
    onGive: (Boolean) -> Unit,
    onBoxes: (Int) -> Unit,
    onPrice: (String) -> Unit,
) {
    val today = LocalApp.current.store.now().day
    AppCard(padding = 14.dp) {
        MedicineLine(medicine)
        when {
            item == null -> Hint("ليس في قائمة أدويتك. إذا كان عندك، شغّل «يُصرف» واكتب سعره.")
            item.isExpired(today) -> Hint("انتهت صلاحية ما عندك منه، فلا يُصرف.", colors.danger)
            item.quantity == 0 -> Hint("نفدت كميته في قائمة أدويتك.", colors.danger)
            else -> Hint(
                listOfNotNull(
                    Fmt.money(item.price),
                    item.quantity?.let { "بقي $it" },
                    item.expiresOn?.let { "ينتهي ${Fmt.expiry(it)}" },
                ).joinToString(" · "),
            )
        }
        if (item?.isExpired(today) != true) {
            DividerLine()
            SwitchLine("يُصرف", given, onGive)
            if (given) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("عدد العلب", style = AppType.body)
                        if (enough != null) Hint("يلزم للعلاج كله ${Fmt.boxes(enough)}")
                    }
                    QuantityStepper(boxes, { onBoxes(it.coerceIn(1, MOST_BOXES)) }, "عدد علب ${medicine.name}", removable = false)
                }
                if (item == null) PriceField(price, onPrice, "سعر العلبة")
            }
        }
    }
}

@Composable
private fun DispensedScript(script: DoctorScript) {
    val router = LocalRouter.current
    AppScreen(title = "وصفة ${script.patientName}", onBack = router::back) {
        item { ScriptHeader(script) }
        item {
            if (script.status == ScriptStatus.UNAVAILABLE) {
                NoteBox("أبلغت المراجع أن الوصفة غير متوفرة عندك.", icon = AppIcons.Info, tone = Tone.WARN)
            } else {
                NoteBox("صُرفت هذه الوصفة، ووصلت مواعيد العلاج إلى المراجع.", icon = AppIcons.Check, tone = Tone.OK)
            }
        }
        item {
            AppCard {
                script.medicines.forEachIndexed { index, medicine ->
                    if (index > 0) DividerLine()
                    MedicineLine(medicine)
                    if (medicine.quantity > 0) {
                        KeyValue(Fmt.boxes(medicine.quantity), Fmt.money(medicine.price * medicine.quantity))
                    }
                }
                if (script.total > 0) {
                    DividerLine()
                    KeyValue("المجموع", Fmt.money(script.total), strong = true)
                }
            }
        }
    }
}
