package iq.pharmacy.app.core

/** يبحث في الاسم التجاري أيضاً، فأغلب الناس يكتبون «بنادول» وليس «باراسيتامول». */
fun Medicine.searchScore(query: String): Int? = ArabicSearch.score(query, nameAr, nameEn, brands, category)

/** بحث في الأسماء وحدها، ويفضّل ما يبدأ اسمه بما كُتب. */
fun Medicine.nameScore(query: String): Int? {
    val score = ArabicSearch.score(query, nameAr, nameEn, brands) ?: return null
    val typed = ArabicSearch.normalize(query)
    val starts = listOf(nameAr, nameEn).any { ArabicSearch.normalize(it).startsWith(typed) } ||
        ArabicSearch.normalize(brands).split(" ").any { it.startsWith(typed) }
    return score * 2 + if (starts) 0 else 1
}

/** بحث يتحمّل اختلاف الكتابة العربية والأخطاء الإملائية الصغيرة. */
object ArabicSearch {
    private val marks = Regex("[\\u064B-\\u0652\\u0670\\u0640]")

    fun normalize(text: String): String {
        val cleaned = marks.replace(text.lowercase().toAsciiDigits(), "")
        val mapped = cleaned.map { char ->
            when (char) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ى', 'ئ' -> 'ي'
                'ؤ' -> 'و'
                'ة' -> 'ه'
                'گ', 'ک' -> 'ك'
                'چ' -> 'ج'
                'پ' -> 'ب'
                'ڤ' -> 'ف'
                'ی' -> 'ي'
                else -> if (char.isLetterOrDigit()) char else ' '
            }
        }.joinToString("")
        return mapped.split(" ").filter { it.isNotEmpty() }.joinToString(" ") { word ->
            if (word.length > 4 && word.startsWith("ال")) word.drop(2) else word
        }
    }

    fun matches(query: String, vararg fields: String): Boolean = score(query, *fields) != null

    /** كلما قل الرقم كانت النتيجة أقرب، و null تعني لا تطابق. كل كلمة في البحث يجب أن تطابق. */
    fun score(query: String, vararg fields: String): Int? {
        val wanted = normalize(query).split(" ").filter { it.isNotEmpty() }
        if (wanted.isEmpty()) return 0
        val words = fields.flatMap { normalize(it).split(" ") }.filter { it.isNotEmpty() }
        return wanted.sumOf { part -> words.mapNotNull { wordScore(part, it) }.minOrNull() ?: return null }
    }

    private fun wordScore(part: String, word: String): Int? {
        if (word.startsWith(part)) return 0
        if (part.length >= 3 && word.contains(part)) return 1
        val allowed = when {
            part.length >= 7 -> 2
            part.length >= 4 -> 1
            else -> return null
        }
        val distance = minOf(distance(part, word), distance(part, word.take(part.length)))
        return if (distance <= allowed) 1 + distance else null
    }

    private fun distance(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1)
            current[0] = i
            for (j in 1..b.length) {
                val change = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + change)
            }
            previous = current
        }
        return previous[b.length]
    }
}
