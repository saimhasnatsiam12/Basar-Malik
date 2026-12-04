package com.example

import com.example.data.security.DateUtils
import com.example.data.security.PasswordHasher
import com.example.data.security.PhoneUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BasarMalikLogicTest {
    @Test
    fun phoneNormalizationAndWhatsAppUrl_stripsLeadingZero() {
        assertEquals("+8801712345678", PhoneUtils.normalizeBdPhone("01712345678"))
        assertEquals("+8801712345678", PhoneUtils.normalizeBdPhone("+880 1712-345678"))
        assertTrue(PhoneUtils.isValidBdPhone("01812345678"))
        assertFalse(PhoneUtils.isValidBdPhone("12345"))
        assertEquals("https://wa.me/8801712345678", PhoneUtils.toWhatsAppUrl("01712345678"))
        assertEquals("https://wa.me/8801712345678", PhoneUtils.toWhatsAppUrl("+8801712345678"))
        assertEquals("tel:+8801712345678", PhoneUtils.toTelUri("01712345678"))
    }

    @Test
    fun passwordHasher_verifiesCorrectAndRejectsWrongPassword() {
        val hash = PasswordHasher.hash("Dhaka@2026")
        assertTrue(PasswordHasher.verify("Dhaka@2026", hash))
        assertFalse(PasswordHasher.verify("wrongpass", hash))
    }

    @Test
    fun dateAndBdtFormatting_worksCorrectly() {
        assertEquals("৳15,500", DateUtils.formatBdt(15500L))
        assertEquals("৳1,25,000", DateUtils.formatBdt(125000L))
        assertEquals("-৳5,000", DateUtils.formatBdt(-5000L))
        assertEquals("2026-12-05", DateUtils.defaultDueDateForMonth("2026-12"))
        assertTrue(DateUtils.isPastDue("2026-12-05", "2026-12-06"))
        assertFalse(DateUtils.isPastDue("2026-12-05", "2026-12-05"))
    }

    @Test
    fun defaultBackendUrl_isPreconfigured() {
        assertEquals("https://basar-malik.onrender.com", BuildConfig.DEFAULT_BACKEND_URL)
    }
}
