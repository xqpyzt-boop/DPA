package iq.pharmacy.app.core

import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    // الخميس 24 كانون الأول 2026، الساعة 5:00 م
    private val thursday = LocalDate.of(2026, 12, 24).toEpochDay()
    private val now = Moment(thursday, 17 * 60, 0)
    private val schedule = Schedule(startMinute = 16 * 60, endMinute = 19 * 60)

    @Test
    fun `today shows only times that have not passed`() {
        assertEquals(listOf(17 * 60 + 30, 18 * 60, 18 * 60 + 30), BookingRules.freeSlots(schedule, thursday, now, emptySet()))
    }

    @Test
    fun `booked times and days off are not offered`() {
        val saturday = thursday + 2
        val free = BookingRules.freeSlots(schedule, saturday, now, setOf(16 * 60, 18 * 60))
        assertFalse(16 * 60 in free)
        assertEquals(4, free.size)
        assertTrue(BookingRules.freeSlots(schedule, thursday + 1, now, emptySet()).isEmpty())
        assertTrue(BookingRules.freeSlots(schedule, thursday - 1, now, emptySet()).isEmpty())
        assertFalse(thursday + 1 in BookingRules.bookableDays(schedule, now))
    }

    @Test
    fun `codes have four digits and never repeat a used one`() {
        val used = mutableSetOf<String>()
        repeat(500) {
            val code = BookingRules.newCode(used, Random(it))
            assertEquals(4, code.length)
            assertTrue(used.add(code))
        }
    }

    @Test
    fun `dispute limits warn at three and suspend at five`() {
        assertEquals(Standing.GOOD, BookingRules.standing(2))
        assertEquals(Standing.WARNED, BookingRules.standing(3))
        assertEquals(Standing.WARNED, BookingRules.standing(4))
        assertEquals(Standing.SUSPENDED, BookingRules.standing(5))
    }

    @Test
    fun `free period counts down from ninety days`() {
        assertEquals(90, BillingRules.freeDaysLeft(thursday, thursday))
        assertEquals(64, BillingRules.freeDaysLeft(thursday - 26, thursday))
        assertEquals(0, BillingRules.freeDaysLeft(thursday - 400, thursday))
        assertEquals(100, BillingRules.packSize(ProviderType.PHARMACY))
        assertEquals(10, BillingRules.packSize(ProviderType.LAB))
    }

    @Test
    fun `orders move forward one step at a time`() {
        assertEquals(OrderStatus.ACCEPTED, OrderRules.next(OrderStatus.SENT))
        assertNull(OrderRules.next(OrderStatus.DELIVERED))
        assertNull(OrderRules.next(OrderStatus.REJECTED))
        assertTrue(OrderRules.canCancel(OrderStatus.SENT))
        assertFalse(OrderRules.canCancel(OrderStatus.PREPARING))
    }

    @Test
    fun `iraqi phone numbers are accepted in every common spelling`() {
        listOf("07701234567", "0770 123 4567", "+964 770 123 4567", "00964 7701234567", "7701234567", "٠٧٧٠١٢٣٤٥٦٧")
            .forEach { assertEquals(it, "07701234567", Phone.normalize(it)) }
        listOf("", "0770", "01234567890", "077012345678").forEach { assertNull(it, Phone.normalize(it)) }
        assertEquals("0770 123 4567", Fmt.phone("07701234567"))
    }

    @Test
    fun `search forgives spelling differences`() {
        assertTrue(ArabicSearch.matches("باراستامول", "باراسيتامول 500 ملغم", "Paracetamol"))
        assertTrue(ArabicSearch.matches("الشفاء", "صيدلية الشفاء"))
        assertTrue(ArabicSearch.matches("صيدليه شفاء", "صيدلية الشفاء"))
        assertTrue(ArabicSearch.matches("paracetmol", "باراسيتامول 500 ملغم", "Paracetamol 500 mg"))
        assertTrue(ArabicSearch.matches("أطفال", "طب الأطفال"))
        assertFalse(ArabicSearch.matches("قلبية", "طب الأطفال"))
        assertNotNull(ArabicSearch.score("", "أي شيء"))
    }

    @Test
    fun `everyday brand names find the medicine`() {
        fun first(query: String) = DemoCatalog.medicines
            .mapNotNull { item -> item.searchScore(query)?.let { it to item.id } }
            .minByOrNull { it.first }?.second
        assertEquals("paracetamol", first("بنادول"))
        assertEquals("paracetamol", first("panadol"))
        assertEquals("ibuprofen", first("بروفين"))
        assertEquals("metformin", first("كلوكوفاج"))
        assertEquals("salbutamol", first("فنتولين"))
        assertEquals("ors", first("محلول جفاف"))
        assertNull(first("كرسي متحرك"))
    }

    @Test
    fun `search ranks an exact start above a guess`() {
        val exact = ArabicSearch.score("لوسارتان", "لوسارتان 50 ملغم")!!
        val guess = ArabicSearch.score("لوسرتان", "لوسارتان 50 ملغم")!!
        assertTrue(exact < guess)
    }

    @Test
    fun `dates times and counts read naturally in arabic`() {
        assertEquals("الخميس 24 كانون الأول", Fmt.fullDate(thursday))
        assertEquals("غداً", Fmt.date(thursday + 1, thursday))
        assertEquals("4:30 م", Fmt.time(16 * 60 + 30))
        assertEquals("12:00 ص", Fmt.time(0))
        assertEquals("12:15 م", Fmt.time(12 * 60 + 15))
        assertEquals("18,500 د.ع", Fmt.money(18_500))
        assertEquals("يومان", Fmt.days(2))
        assertEquals("5 أيام", Fmt.days(5))
        assertEquals("64 يوماً", Fmt.days(64))
        assertEquals("100 يوم", Fmt.days(100))
        assertEquals("11 جلسة", Fmt.sessions(11))
        assertEquals("زك", Fmt.initials("د. زينب كريم"))
        assertEquals("كل الأيام عدا الجمعة", Fmt.scheduleDays(Schedule().days))
        assertEquals("السبت، الاثنين، الأربعاء", Fmt.scheduleDays(setOf(6, 1, 3)))
    }
}
