package com.example

import com.example.qr.QrConnectMode
import com.example.qr.QrInviteHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QrInviteHelperTest {

    @Test
    fun `building join qr round trips through bitmap encode and decode`() {
        val raw = QrInviteHelper.buildBuildingJoinPayload(
            serverUrl = "https://basar-malik-test.onrender.com/",
            inviteCode = "BM-4821",
            buildingName = "Swapno Villa"
        )
        val bitmap = QrInviteHelper.generateQrBitmap(raw, 400)
        assertNotNull(bitmap)

        val decoded = QrInviteHelper.decodeFromBitmap(bitmap!!)
        assertNotNull(decoded)

        val parsed = QrInviteHelper.parsePayload(decoded!!)
        assertNotNull(parsed)
        assertEquals(QrConnectMode.JOIN, parsed!!.mode)
        assertEquals("https://basar-malik-test.onrender.com", parsed.serverUrl)
        assertEquals("BM-4821", parsed.inviteCode)
        assertEquals("Swapno Villa", parsed.buildingName)
    }

    @Test
    fun `member login qr round trips phone and password`() {
        val raw = QrInviteHelper.buildMemberLoginPayload(
            serverUrl = "https://basar-malik.onrender.com",
            inviteCode = "BM-1234",
            phone = "+8801712345678",
            password = "secret99",
            buildingName = "Basar Malik"
        )
        val bitmap = QrInviteHelper.generateQrBitmap(raw, 400)
        assertNotNull(bitmap)

        val decoded = QrInviteHelper.decodeFromBitmap(bitmap!!)
        val parsed = QrInviteHelper.parsePayload(decoded!!)
        assertNotNull(parsed)
        assertEquals(QrConnectMode.LOGIN, parsed!!.mode)
        assertEquals("https://basar-malik.onrender.com", parsed.serverUrl)
        assertEquals("BM-1234", parsed.inviteCode)
        assertEquals("+8801712345678", parsed.phone)
        assertEquals("secret99", parsed.password)
    }

    @Test
    fun `freeform invite text extracts server url and building code`() {
        val text = "Basar Malik — Swapno Villa\nServer URL: https://my-app.onrender.com\nBuilding Code: bm-7788"
        val parsed = QrInviteHelper.parsePayload(text)
        assertNotNull(parsed)
        assertEquals(QrConnectMode.JOIN, parsed!!.mode)
        assertEquals("https://my-app.onrender.com", parsed.serverUrl)
        assertEquals("BM-7788", parsed.inviteCode)
    }
}
