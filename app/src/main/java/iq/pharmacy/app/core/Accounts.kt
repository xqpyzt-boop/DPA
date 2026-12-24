package iq.pharmacy.app.core

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** أرقام الهاتف العراقية، بكل الصيغ التي يكتبها الناس. */
object Phone {
    /** يعيد الرقم بصيغة 07XXXXXXXXX، أو null إذا لم يكن رقم هاتف عراقي. */
    fun normalize(input: String): String? {
        var digits = input.toAsciiDigits().filter { it.isDigit() }
        if (digits.startsWith("00964")) digits = digits.drop(5)
        if (digits.startsWith("964")) digits = digits.drop(3)
        if (digits.startsWith("7")) digits = "0$digits"
        return digits.takeIf { it.length == 11 && it.startsWith("07") }
    }
}

/** يفحص شكل الإيميل فقط. التأكد من أنه يخص صاحبه يحتاج إلى خادم يرسل رسالة. */
object Email {
    private val pattern = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun isValid(input: String): Boolean = pattern.matches(input.trim())
}

/** كلمة السر لا تُحفظ أبداً، وتُحفظ بصمتها فقط. عند ربط الخادم يتولى هذا Firebase Auth. */
object Passwords {
    const val MIN_LENGTH = 8
    private const val ROUNDS = 120_000

    fun hash(password: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return "${salt.toHex()}:${derive(password, salt).toHex()}"
    }

    fun matches(password: String, stored: String): Boolean {
        val parts = stored.split(":")
        if (parts.size != 2) return false
        return MessageDigest.isEqual(derive(password, parts[0].fromHex()), parts[1].fromHex())
    }

    private fun derive(password: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(password.toCharArray(), salt, ROUNDS, 256))
            .encoded

    private fun ByteArray.toHex(): String = joinToString("") { String.format(Locale.US, "%02x", it) }

    private fun String.fromHex(): ByteArray = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
