package iq.pharmacy.app.core

import java.time.LocalDate
import java.util.Locale

/** صياغة الأرقام والتواريخ كما تُكتب في العراق. */
object Fmt {
    private val months = listOf(
        "كانون الثاني", "شباط", "آذار", "نيسان", "أيار", "حزيران",
        "تموز", "آب", "أيلول", "تشرين الأول", "تشرين الثاني", "كانون الأول",
    )
    private val weekdays = listOf("الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")

    fun number(value: Int): String = String.format(Locale.US, "%,d", value)

    fun money(amount: Int): String = "${number(amount)} د.ع"

    fun weekday(isoDay: Int): String = weekdays[isoDay - 1]

    fun weekdayOf(day: Long): String = weekday(LocalDate.ofEpochDay(day).dayOfWeek.value)

    fun monthOf(day: Long): Int = LocalDate.ofEpochDay(day).monthValue

    fun dayOfMonth(day: Long): Int = LocalDate.ofEpochDay(day).dayOfMonth

    /** 27 كانون الأول */
    fun shortDate(day: Long): String {
        val date = LocalDate.ofEpochDay(day)
        return "${date.dayOfMonth} ${months[date.monthValue - 1]}"
    }

    /** الأحد 27 كانون الأول، أو «اليوم» و«غداً» و«أمس» عند القرب. */
    fun date(day: Long, today: Long): String = when (day - today) {
        0L -> "اليوم"
        1L -> "غداً"
        -1L -> "أمس"
        else -> fullDate(day)
    }

    fun fullDate(day: Long): String = "${weekdayOf(day)} ${shortDate(day)}"

    /** 4:30 م */
    fun time(minuteOfDay: Int): String = "${clock(minuteOfDay)} ${period(minuteOfDay)}"

    fun clock(minuteOfDay: Int): String {
        val hour = (minuteOfDay / 60) % 24
        val shown = if (hour % 12 == 0) 12 else hour % 12
        return String.format(Locale.US, "%d:%02d", shown, minuteOfDay % 60)
    }

    fun period(minuteOfDay: Int): String = if ((minuteOfDay / 60) % 24 < 12) "ص" else "م"

    fun distance(km: Double?): String =
        if (km == null) "" else String.format(Locale.US, "%.1f كم", km)

    fun metres(n: Int): String = count(n, "متر واحد", "مترين", "أمتار", "متراً")

    fun rating(value: Double): String = String.format(Locale.US, "%.1f", value)

    /** 07701234567 ← 0770 123 4567 */
    fun phone(raw: String): String =
        if (raw.length == 11) "${raw.take(4)} ${raw.substring(4, 7)} ${raw.substring(7)}" else raw

    /** العدد مع المعدود بصيغته الصحيحة: يوم واحد، يومان، 3 أيام، 11 يوماً. */
    fun count(n: Int, one: String, two: String, few: String, many: String): String {
        val rest = n % 100
        return when {
            n == 1 -> one
            n == 2 -> two
            rest in 3..10 -> "$n $few"
            rest in 11..99 -> "$n $many"
            else -> "$n ${one.substringBefore(" ")}"
        }
    }

    fun days(n: Int): String = count(n, "يوم واحد", "يومان", "أيام", "يوماً")

    fun sessions(n: Int): String = count(n, "جلسة واحدة", "جلستان", "جلسات", "جلسة")

    fun medicines(n: Int): String = count(n, "دواء واحد", "دواءان", "أدوية", "دواءً")

    fun doses(n: Int): String = count(n, "جرعة واحدة", "جرعتان", "جرعات", "جرعة")

    fun boxes(n: Int): String = count(n, "علبة واحدة", "علبتان", "علب", "علبة")

    /** شهر انتهاء الصلاحية كما يُطبع على العلبة: 10/2028 */
    fun expiry(day: Long): String = LocalDate.ofEpochDay(day).let { "${it.monthValue}/${it.year}" }

    fun pharmacies(n: Int): String = count(n, "صيدلية واحدة", "صيدليتان", "صيدليات", "صيدلية")

    /** يعزل النص اللاتيني، حتى لا يسحب إليه الأرقام العربية المجاورة: «Amlodipine 5 mg · 30 حبة». */
    fun latin(text: String): String = "\u2066$text\u2069"

    /** أول حرفين يظهران في دائرة الصورة: «د. زينب كريم» ← «زك». */
    fun initials(name: String): String =
        name.split(" ").filter { it.isNotBlank() && it != "د." }.take(2).joinToString("") { it.take(1) }

    fun scheduleDays(days: Set<Int>): String {
        val off = (1..7).filter { it !in days }
        return when (off.size) {
            0 -> "كل الأيام"
            1 -> "كل الأيام عدا ${weekday(off.first())}"
            7 -> "لا يوجد دوام"
            // الأسبوع في العراق يبدأ بالسبت
            else -> listOf(6, 7, 1, 2, 3, 4, 5).filter { it in days }.joinToString("، ") { weekday(it) }
        }
    }
}

/** تحويل الأرقام العربية (٠-٩) والفارسية (۰-۹) إلى 0-9، لأن لوحات المفاتيح تختلف. */
fun String.toAsciiDigits(): String = map { char ->
    when (char) {
        in '\u0660'..'\u0669' -> '0' + (char - '\u0660')
        in '\u06F0'..'\u06F9' -> '0' + (char - '\u06F0')
        else -> char
    }
}.joinToString("")
