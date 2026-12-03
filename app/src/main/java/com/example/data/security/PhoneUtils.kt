package com.example.data.security

object PhoneUtils {
    private val bdMobileRegex = Regex("^\\+8801[3-9]\\d{8}$")

    fun normalizeBdPhone(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[\\s\\-()]"), "")
        return when {
            cleaned.startsWith("+880") -> cleaned
            cleaned.startsWith("880") -> "+$cleaned"
            cleaned.startsWith("01") && cleaned.length == 11 -> "+88$cleaned"
            cleaned.startsWith("1") && cleaned.length == 10 -> "+880$cleaned"
            else -> cleaned
        }
    }

    fun isValidBdPhone(raw: String): Boolean {
        return bdMobileRegex.matches(normalizeBdPhone(raw))
    }

    /**
     * Builds https://wa.me/880XXXXXXXXXX by stripping '+' and any leading '0'.
     */
    fun toWhatsAppUrl(phone: String): String {
        val normalized = normalizeBdPhone(phone)
        val digitsOnly = normalized.replace(Regex("[^0-9]"), "")
        val waDigits = when {
            digitsOnly.startsWith("880") -> digitsOnly
            digitsOnly.startsWith("0") -> "880" + digitsOnly.drop(1)
            else -> "880$digitsOnly"
        }
        return "https://wa.me/$waDigits"
    }

    fun toTelUri(phone: String): String {
        return "tel:${normalizeBdPhone(phone)}"
    }
}
