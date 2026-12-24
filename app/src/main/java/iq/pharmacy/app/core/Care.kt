package iq.pharmacy.app.core

import java.time.LocalDate
import kotlin.math.ceil
import kotlinx.serialization.Serializable

/** علاقة الجرعة بالأكل. */
@Serializable
enum class Food(val label: String) {
    ANY("بلا شرط"),
    BEFORE("قبل الأكل"),
    WITH("مع الأكل"),
    AFTER("بعد الأكل"),
}

@Serializable
enum class Given { WAITING, YES, NO }

/** علاج واحد في وصفة الطبيب، بجرعته ومواعيده. */
@Serializable
data class PrescribedMedicine(
    val id: String,
    /** فارغ إذا كتبه الطبيب بيده ولم يختره من القائمة. */
    val medicineId: String = "",
    val name: String,
    val dose: String,
    /** أوقات الجرعات بدقائق اليوم، من الأبكر إلى الأخير. */
    val times: List<Int>,
    /** صفر يعني علاجاً مستمراً. */
    val days: Int,
    val food: Food = Food.ANY,
    val note: String = "",
    val given: Given = Given.WAITING,
    /** ما صرفته الصيدلية: عدد العلب وسعر العلبة. */
    val quantity: Int = 0,
    val price: Int = 0,
    /** أوقفه الطبيب بعد أن صُرف. يبقى في الوصفة لأن المراجع استلمه. */
    val stopped: Boolean = false,
) {
    val schedule: String get() = scheduleText(times, days, food)
}

/** 8:00 ص، 8:00 م · لمدة 5 أيام · بعد الأكل */
private fun scheduleText(times: List<Int>, days: Int, food: Food): String = listOf(
    times.joinToString("، ") { Fmt.time(it) },
    if (days == 0) "مستمر" else "لمدة ${Fmt.days(days)}",
    if (food == Food.ANY) "" else food.label,
).filter { it.isNotEmpty() }.joinToString(" · ")

/** تغيير أجراه الطبيب بعد صرف العلاج، ليبقى واضحاً ما كان وما صار. */
@Serializable
data class VisitChange(val day: Long, val minute: Int, val text: String)

/** المراجعة كما يحفظها الطبيب ويراها المراجع. لا تصل إلى الصيدلية، لأن فيها التشخيص. */
@Serializable
data class Visit(
    val id: String,
    val bookingId: String,
    val doctorId: String,
    val doctorName: String,
    val specialty: String,
    val patientName: String,
    val byMe: Boolean,
    val relative: String = "",
    val day: Long,
    val minute: Int,
    val diagnosis: String,
    val advice: String = "",
    val sample: Boolean = false,
    val changes: List<VisitChange> = emptyList(),
)

@Serializable
enum class ScriptStatus {
    SENT,
    DISPENSED,

    /** دققتها الصيدلية ولم يتوفر عندها شيء منها. */
    UNAVAILABLE,
}

/** ما يصل إلى الصيدلية: العلاجات وحدها، بلا تشخيص ولا ملاحظات الطبيب للمراجع. */
@Serializable
data class DoctorScript(
    val id: String,
    val visitId: String,
    val doctorId: String,
    val doctorName: String,
    val specialty: String,
    val patientName: String,
    val byMe: Boolean,
    val pharmacyId: String,
    val pharmacyName: String,
    val medicines: List<PrescribedMedicine>,
    val status: ScriptStatus = ScriptStatus.SENT,
    val day: Long,
    val minute: Int,
    val sample: Boolean = false,
) {
    val given: List<PrescribedMedicine> get() = medicines.filter { it.given == Given.YES }

    /** ما لم يأخذه المراجع بعد، ويمكن نقله إلى صيدلية أخرى. */
    val notGiven: List<PrescribedMedicine> get() = medicines.filter { it.given != Given.YES }
    val total: Int get() = given.sumOf { it.price * it.quantity }
}

/** مراجعة لم يكملها الطبيب بعد. تبقى إذا قاطعه شيء أو أُغلق التطبيق. */
@Serializable
data class VisitDraft(
    val bookingId: String,
    val diagnosis: String = "",
    val advice: String = "",
    val medicines: List<PrescribedMedicine> = emptyList(),
    val pharmacyId: String = "",
) {
    /** يكفي التشخيص وحده، أما العلاجات فتحتاج صيدلية تصرفها. */
    val ready: Boolean get() = diagnosis.isNotBlank() && (medicines.isEmpty() || pharmacyId.isNotEmpty())
}

/** علاج يأخذه المراجع الآن. يبدأ من لحظة صرفه. */
@Serializable
data class Treatment(
    val id: String,
    val visitId: String,
    val name: String,
    val dose: String,
    val times: List<Int>,
    val days: Int,
    val food: Food = Food.ANY,
    val note: String = "",
    val startDay: Long,
    /** ترتيب أول جرعة في اليوم الأول، لأن الصرف قد يكون بعد وقت بعض الجرعات. */
    val firstDose: Int = 0,
    /** لمن العلاج إذا لم يكن لصاحب الهاتف، مثل «ابني يوسف». */
    val person: String = "",
    val stoppedOn: Long? = null,
    /** أوقفه الطبيب أو كتب مكانه جرعة أخرى، فلا يستأنفه المراجع. */
    val stoppedByDoctor: Boolean = false,
    /** الجرعات المأخوذة، بصيغة اليوم:ترتيب الجرعة. */
    val taken: Set<String> = emptySet(),
    val sample: Boolean = false,
    /** العلاج في وصفة الطبيب. فارغ إذا كان هو نفسه [id]. */
    val lineId: String = "",
) {
    val line: String get() = lineId.ifEmpty { id }
    val schedule: String get() = scheduleText(times, days, food)
}

data class Dose(val treatment: Treatment, val day: Long, val index: Int) {
    val minute: Int get() = treatment.times[index]
    val key: String get() = "$day:$index"
    val taken: Boolean get() = key in treatment.taken

    /** مضى وقتها ولم تُسجَّل. لا نقترح أخذها بعد ذلك، حتى لا تقترب من الجرعة التالية. */
    fun isMissed(now: Moment): Boolean = !taken && Treatments.lateBy(day, minute, now) > Treatments.LATE_MINUTES
}

/** أقرب جرعة لم تؤخذ ولم يفت وقتها. */
fun List<Dose>.nextDose(now: Moment): Dose? = firstOrNull { !it.taken && !it.isMissed(now) }

object Treatments {
    const val LATE_MINUTES = 90

    /** كم دقيقة مضت على وقت الجرعة. الرقم السالب يعني أن وقتها لم يحن. */
    fun lateBy(day: Long, minute: Int, now: Moment): Long = (now.day - day) * 24 * 60 + now.minute - minute

    /** مواعيد شائعة يختارها الطبيب بضغطة، ثم يعدّل أي وقت منها. */
    val presets: List<Pair<String, List<Int>>> = listOf(
        "مرة يومياً" to listOf(8 * 60),
        "مرتين" to listOf(8 * 60, 20 * 60),
        "3 مرات" to listOf(8 * 60, 14 * 60, 20 * 60),
        "4 مرات" to listOf(8 * 60, 12 * 60, 16 * 60, 20 * 60),
        "قبل النوم" to listOf(22 * 60),
    )
    val durations = listOf(3, 5, 7, 10, 14, 30, 0)

    /** جرعات شائعة لكل شكل دوائي، مع عدد الحبات في الجرعة إن كانت تُعد. */
    private val dosesByForm: List<Pair<String, Map<String, Double>>> = listOf(
        "قطر" to mapOf("قطرة واحدة" to 0.0, "قطرتان" to 0.0),
        "كبسول" to mapOf("كبسولة واحدة" to 1.0, "كبسولتان" to 2.0),
        "حب" to mapOf("حبة واحدة" to 1.0, "نصف حبة" to 0.5, "حبتان" to 2.0),
        "قرص" to mapOf("قرص واحد" to 1.0, "قرصان" to 2.0),
        "جرعة" to mapOf("بخة واحدة" to 0.0, "بختان" to 0.0),
        "كياس" to mapOf("كيس واحد" to 1.0),
        "غم" to mapOf("طبقة رقيقة" to 0.0),
        "مل" to mapOf("2.5 مل" to 0.0, "5 مل" to 0.0, "7.5 مل" to 0.0, "10 مل" to 0.0),
    )

    /** جرعات تناسب شكل الدواء ليختار الطبيب منها. لا نختار عنه أي جرعة. */
    fun dosesFor(medicine: Medicine?): List<String> {
        if (medicine == null) return listOf("حبة واحدة", "كبسولة واحدة", "5 مل", "10 مل")
        val shape = "${medicine.nameAr.substringBefore(" ")} ${medicine.form}"
        return dosesByForm.firstOrNull { (mark, _) -> mark in shape }?.second?.keys?.toList().orEmpty()
    }

    /** عدد العلب التي تكفي العلاج كله، أو null إذا لم يمكن حسابه من الجرعة والعبوة. */
    fun boxesFor(medicine: PrescribedMedicine, form: String): Int? {
        val inBox = form.takeWhile { it.isDigit() }.toIntOrNull() ?: return null
        val pieces = dosesByForm.firstNotNullOfOrNull { (mark, doses) -> if (mark in form) doses[medicine.dose] else null } ?: return null
        if (pieces == 0.0 || medicine.days == 0) return null
        return ceil(pieces * medicine.times.size * medicine.days / inBox).toInt().coerceAtLeast(1)
    }

    /** أول جرعة هي أول وقت لم يمضِ من يوم الصرف، وإلا فأول جرعة في الغد. */
    fun start(medicine: PrescribedMedicine, visitId: String, person: String, now: Moment, sample: Boolean = false): Treatment {
        val times = medicine.times.distinct().sorted()
        val first = times.indexOfFirst { it > now.minute }
        return Treatment(
            id = medicine.id, visitId = visitId, name = medicine.name, dose = medicine.dose, times = times, days = medicine.days,
            food = medicine.food, note = medicine.note, startDay = if (first < 0) now.day + 1 else now.day,
            firstDose = first.coerceAtLeast(0), person = person, sample = sample,
        )
    }

    /** جرعات يوم واحد. عدد الجرعات كلها هو الأيام × مرات اليوم، حتى لو بدأ العلاج في منتصف النهار. */
    fun dosesOn(treatment: Treatment, day: Long): List<Dose> {
        if (day < treatment.startDay) return emptyList()
        val perDay = treatment.times.size
        val all = treatment.days * perDay
        return treatment.times.indices
            .filter { index ->
                val order = (day - treatment.startDay) * perDay + index - treatment.firstDose
                order >= 0 && (treatment.days == 0 || order < all)
            }
            .map { Dose(treatment, day, it) }
            // يوم الإيقاف تبقى فيه الجرعات التي أُخذت قبله
            .filter { treatment.stoppedOn == null || day < treatment.stoppedOn || (day == treatment.stoppedOn && it.taken) }
    }

    /** آخر يوم في العلاج، أو null إذا كان مستمراً. */
    fun lastDay(treatment: Treatment): Long? {
        if (treatment.stoppedOn != null) return treatment.stoppedOn - 1
        if (treatment.days == 0) return null
        return treatment.startDay + (treatment.firstDose + treatment.days * treatment.times.size - 1) / treatment.times.size
    }

    fun isActive(treatment: Treatment, day: Long): Boolean = lastDay(treatment).let { it == null || it >= day }
}

/** جرعات اليوم لكل العلاجات، من الأبكر إلى الأخير. */
fun AppState.dosesOn(day: Long): List<Dose> =
    treatments.flatMap { Treatments.dosesOn(it, day) }.sortedWith(compareBy({ it.minute }, { it.treatment.name }))

fun AppState.activeTreatments(day: Long): List<Treatment> = treatments.filter { Treatments.isActive(it, day) }

fun AppState.visitOf(bookingId: String): Visit? = visits.firstOrNull { it.bookingId == bookingId }

fun AppState.scriptsOf(visitId: String): List<DoctorScript> = scripts.filter { it.visitId == visitId }

/** ما استلمه المراجع من هذه المراجعة ولم يوقفه الطبيب. */
fun AppState.givenIn(visitId: String): List<PrescribedMedicine> = scriptsOf(visitId).flatMap { it.given }.filter { !it.stopped }

data class PharmacyMatch(val pharmacy: Provider, val available: Int)

/** وصفات كتبها طبيب على هذا الهاتف وأُرسلت إلى صيدلية مثال، فلا يستلمها أحد. للتجربة فقط. */
fun AppState.scriptsAtExamples(): List<DoctorScript> =
    scripts.filter { !it.sample && it.status == ScriptStatus.SENT && isMine(it.doctorId) && !isMine(it.pharmacyId) }

/** الصيدليات مرتبة حسب ما يتوفر عندها من الوصفة، ثم الأقرب. لا نقدّم صيدلية لأي سبب آخر. */
fun AppState.pharmaciesFor(medicines: List<PrescribedMedicine>, today: Long): List<PharmacyMatch> = providers()
    .filter { it.type == ProviderType.PHARMACY }
    .map { pharmacy ->
        val ready = pharmacy.stock.filter { it.canSell(today) }.map { it.medicineId }.toSet()
        PharmacyMatch(pharmacy, medicines.count { it.medicineId in ready })
    }
    .sortedWith(compareBy({ -it.available }, { it.pharmacy.distanceKm ?: 0.0 }))

data class MedicineSuggestion(
    val medicine: Medicine,
    /** كم مرة وصفه هذا الطبيب للتشخيص نفسه. */
    val before: Int,
    /** من صنف الأدوية المرتبط بالتشخيص. */
    val related: Boolean,
)

/**
 * اقتراحات تظهر للطبيب بعد أن يكتب أول حرفين من اسم العلاج. ترتّب الأسماء فقط، ولا تضيف دواءً ولا جرعة.
 *
 * الترتيب: ما وصفه هذا الطبيب للتشخيص نفسه من قبل، ثم أدوية الصنف المرتبط بالتشخيص، ثم الأقرب كتابةً.
 */
object MedicineSuggestions {
    const val MIN_LETTERS = 2
    private const val DEVICES = "أجهزة طبية"

    fun find(state: AppState, doctorId: String, diagnosis: String, query: String, limit: Int = 7): List<MedicineSuggestion> {
        if (query.trim().length < MIN_LETTERS) return emptyList()
        val before = timesPrescribed(state, doctorId, diagnosis)
        val related = Diagnoses.categoriesFor(diagnosis)
        return state.medicines()
            .filter { it.category != DEVICES }
            .mapNotNull { medicine ->
                val score = medicine.nameScore(query) ?: return@mapNotNull null
                MedicineSuggestion(medicine, before[medicine.id] ?: 0, medicine.category in related) to score
            }
            .sortedWith(
                compareBy(
                    { (found, _) -> -found.before },
                    { (found, _) -> !found.related },
                    { (_, score) -> score },
                    { (found, _) -> found.medicine.nameAr },
                ),
            )
            .take(limit)
            .map { it.first }
    }

    private fun timesPrescribed(state: AppState, doctorId: String, diagnosis: String): Map<String, Int> {
        val wanted = ArabicSearch.normalize(diagnosis)
        if (wanted.isEmpty()) return emptyMap()
        val same = state.visits
            .filter { it.doctorId == doctorId && ArabicSearch.normalize(it.diagnosis) == wanted }
            .map { it.id }
            .toSet()
        return state.scripts.filter { it.visitId in same }
            .flatMap { it.medicines }
            .filter { it.medicineId.isNotEmpty() }
            .groupingBy { it.medicineId }
            .eachCount()
    }
}

/**
 * تشخيصات شائعة لتسريع الكتابة، وأصناف الأدوية التي تُذكر معها عادةً.
 * تُستعمل لترتيب الأسماء فقط، ويراجعها طبيب وصيدلي قبل الإطلاق.
 */
object Diagnoses {
    private class Entry(val name: String, val english: String, vararg val categories: String)

    private val entries = listOf(
        Entry("ارتفاع ضغط الدم", "Hypertension", "الضغط والقلب"),
        Entry("السكري النوع الثاني", "Type 2 diabetes", "السكري"),
        Entry("السكري النوع الأول", "Type 1 diabetes", "السكري"),
        Entry("ارتفاع الكوليسترول", "Hyperlipidemia", "الضغط والقلب"),
        Entry("التهاب اللوزتين البكتيري", "Bacterial tonsillitis", "مضادات حيوية", "مسكنات"),
        Entry("التهاب البلعوم الفيروسي", "Viral pharyngitis", "مسكنات"),
        Entry("التهاب الأذن الوسطى", "Otitis media", "مضادات حيوية", "مسكنات"),
        // أغلب حالات الجيوب والقصبات فيروسية، فلا نقدّم لها المضادات الحيوية في الترتيب
        Entry("التهاب الجيوب الأنفية", "Sinusitis", "الربو والحساسية", "مسكنات"),
        Entry("التهاب القصبات", "Bronchitis", "الربو والحساسية", "مسكنات"),
        Entry("التهاب رئوي", "Pneumonia", "مضادات حيوية"),
        Entry("التهاب المسالك البولية", "Urinary tract infection", "مضادات حيوية"),
        Entry("الربو", "Asthma", "الربو والحساسية"),
        Entry("حساسية الأنف", "Allergic rhinitis", "الربو والحساسية"),
        Entry("ارتجاع المريء", "Reflux disease", "المعدة"),
        Entry("التهاب المعدة", "Gastritis", "المعدة"),
        Entry("إسهال حاد", "Acute gastroenteritis", "المعدة"),
        Entry("القولون العصبي", "Irritable bowel syndrome", "المعدة"),
        Entry("صداع نصفي", "Migraine", "مسكنات"),
        Entry("ألم أسفل الظهر", "Low back pain", "مسكنات"),
        Entry("خشونة الركبة", "Knee osteoarthritis", "مسكنات"),
        Entry("إنفلونزا", "Influenza", "مسكنات"),
        Entry("نقص فيتامين د", "Vitamin D deficiency", "فيتامينات"),
        Entry("فقر الدم بنقص الحديد", "Iron deficiency anemia", "فيتامينات"),
        Entry("قصور الغدة الدرقية", "Hypothyroidism", "الغدة الدرقية"),
        Entry("أكزيما", "Eczema", "الجلدية", "الربو والحساسية"),
        Entry("التهاب فطري في الجلد", "Fungal skin infection", "الجلدية"),
        Entry("جفاف العين", "Dry eye", "العناية"),
    )

    fun suggest(query: String, limit: Int = 4): List<String> {
        if (query.trim().length < 2) return emptyList()
        return entries
            .mapNotNull { entry -> ArabicSearch.score(query, entry.name, entry.english)?.let { it to entry.name } }
            .sortedBy { it.first }
            .map { it.second }
            .filter { it != query.trim() }
            .take(limit)
    }

    /** الطبيب قد يكتب التشخيص أطول أو أقصر، مثل «ضغط» أو «ارتفاع ضغط الدم منذ سنتين». */
    fun categoriesFor(diagnosis: String): Set<String> {
        if (diagnosis.isBlank()) return emptySet()
        val typed = ArabicSearch.normalize(diagnosis).split(" ").toSet()
        val inside = entries.filter { entry ->
            ArabicSearch.normalize(entry.name).split(" ").all { it in typed } ||
                ArabicSearch.normalize(entry.english).split(" ").all { it in typed }
        }
        val best = inside.ifEmpty {
            val scored = entries.mapNotNull { entry -> ArabicSearch.score(diagnosis, entry.name, entry.english)?.let { it to entry } }
            val lowest = scored.minOfOrNull { it.first }
            scored.filter { it.first == lowest }.map { it.second }
        }
        return best.flatMap { it.categories.toList() }.toSet()
    }
}

/**
 * يقارن الحساسية التي سجّلها المراجع بالدواء الذي يكتبه الطبيب. تنبيه فقط، والقرار للطبيب.
 * قائمة العائلات قصيرة، ويراجعها صيدلي قبل الإطلاق.
 */
object Allergies {
    private class Family(val label: String, val words: Set<String>, val medicines: Set<String>)

    private val families = listOf(
        Family(
            "البنسلين",
            setOf("بنسلين", "البنسلين", "penicillin", "أموكسيسيلين", "amoxicillin", "أوغمنتين", "augmentin").normalized(),
            setOf("amoxicillin", "amoxicillinsyrup", "coamoxiclav"),
        ),
        Family(
            "الأسبرين ومضادات الالتهاب",
            setOf("أسبرين", "aspirin", "إيبوبروفين", "ibuprofen", "بروفين", "ديكلوفيناك", "فولتارين", "diclofenac").normalized(),
            setOf("aspirin", "ibuprofen", "ibuprofensyrup", "diclofenac", "mefenamic"),
        ),
    )

    private fun Set<String>.normalized(): Set<String> = map { ArabicSearch.normalize(it) }.toSet()

    /** اسم الحساسية التي تخص هذا الدواء، أو null. */
    fun conflict(allergies: String, medicine: Medicine): String? {
        val typed = ArabicSearch.normalize(allergies).split(" ").filter { it.length >= 4 }
        if (typed.isEmpty()) return null
        families.firstOrNull { family -> medicine.id in family.medicines && typed.any { it in family.words } }?.let { return it.label }
        val names = ArabicSearch.normalize("${medicine.nameAr} ${medicine.nameEn} ${medicine.brands}").split(" ")
        return typed.firstOrNull { it in names }
    }
}

/** ما ينتبه إليه الصيدلي في أدويته: كمية قاربت على النفاد، أو صلاحية قاربت على الانتهاء. */
object StockRules {
    private const val FEW = 5
    private const val SOON_DAYS = 90

    /** ما يُطبع على العلبة شهر وسنة، والدواء صالح حتى آخر يوم في ذلك الشهر. */
    fun lastDayOf(year: Int, month: Int): Long = LocalDate.of(year, month, 1).plusMonths(1).toEpochDay() - 1

    fun isLow(item: StockItem): Boolean = item.quantity != null && item.quantity <= FEW

    fun expiresSoon(item: StockItem, today: Long): Boolean = item.expiresOn != null && item.expiresOn <= today + SOON_DAYS
}
