package com.example.qr

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class QrConnectMode {
    JOIN,
    LOGIN
}

data class QrConnectPayload(
    val mode: QrConnectMode,
    val serverUrl: String = "",
    val inviteCode: String = "",
    val phone: String = "",
    val password: String = "",
    val buildingName: String = ""
)

object QrInviteHelper {
    private const val SCHEME = "basarmalik"
    private const val HOST = "connect"

    fun buildBuildingJoinPayload(
        serverUrl: String,
        inviteCode: String,
        buildingName: String = ""
    ): String {
        val params = linkedMapOf(
            "mode" to "join",
            "url" to serverUrl.trim().trimEnd('/'),
            "code" to inviteCode.trim().uppercase(),
            "name" to buildingName.trim()
        )
        return buildUri(params)
    }

    fun buildMemberLoginPayload(
        serverUrl: String,
        inviteCode: String,
        phone: String,
        password: String = "",
        buildingName: String = ""
    ): String {
        val params = linkedMapOf(
            "mode" to "login",
            "url" to serverUrl.trim().trimEnd('/'),
            "code" to inviteCode.trim().uppercase(),
            "phone" to phone.trim(),
            "pass" to password,
            "name" to buildingName.trim()
        )
        return buildUri(params)
    }

    private fun buildUri(params: Map<String, String>): String {
        val query = params.entries
            .filter { it.value.isNotBlank() }
            .joinToString("&") { (k, v) ->
                "${enc(k)}=${enc(v)}"
            }
        return "$SCHEME://$HOST?$query"
    }

    private fun enc(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun dec(value: String): String =
        runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8.name()) }.getOrDefault(value)

    fun parsePayload(raw: String): QrConnectPayload? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null

        // 1. Custom basarmalik://connect?... URI
        if (trimmed.startsWith("$SCHEME://", ignoreCase = true)) {
            val parsedUri = runCatching { URI(trimmed) }.getOrNull()
            val query = parsedUri?.rawQuery.orEmpty()
            val map = mutableMapOf<String, String>()
            query.split("&").forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    val k = dec(pair.substring(0, idx))
                    val v = dec(pair.substring(idx + 1))
                    map[k] = v
                }
            }
            val mode = if (map["mode"].equals("login", ignoreCase = true)) {
                QrConnectMode.LOGIN
            } else {
                QrConnectMode.JOIN
            }
            val url = map["url"].orEmpty().trim()
            val code = map["code"].orEmpty().trim().uppercase()
            val phone = map["phone"].orEmpty().trim()
            val pass = map["pass"].orEmpty()
            val name = map["name"].orEmpty().trim()
            if (url.isNotBlank() || code.isNotBlank() || phone.isNotBlank()) {
                return QrConnectPayload(
                    mode = mode,
                    serverUrl = url,
                    inviteCode = code,
                    phone = phone,
                    password = pass,
                    buildingName = name
                )
            }
        }

        // 2. JSON payload fallback
        if (trimmed.startsWith("{")) {
            val json = runCatching { JSONObject(trimmed) }.getOrNull()
            if (json != null) {
                val url = json.optString("url", "").trim()
                val code = json.optString("code", "").trim().uppercase()
                val phone = json.optString("phone", "").trim()
                val pass = json.optString("pass", json.optString("password", ""))
                val name = json.optString("name", "").trim()
                val modeStr = json.optString("mode", "join")
                if (url.isNotBlank() || code.isNotBlank() || phone.isNotBlank()) {
                    return QrConnectPayload(
                        mode = if (modeStr.equals("login", ignoreCase = true)) QrConnectMode.LOGIN else QrConnectMode.JOIN,
                        serverUrl = url,
                        inviteCode = code,
                        phone = phone,
                        password = pass,
                        buildingName = name
                    )
                }
            }
        }

        // 3. Free-form invite text / bare Render URL / bare BM-XXXX code
        val foundUrl = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE).find(trimmed)?.value
            ?.trimEnd(',', '.', ';', ')')
            .orEmpty()
        val foundCode = Regex("\\bBM-\\d{4,6}\\b", RegexOption.IGNORE_CASE).find(trimmed)?.value
            ?.uppercase()
            .orEmpty()
        if (foundUrl.isNotBlank() || foundCode.isNotBlank()) {
            return QrConnectPayload(
                mode = QrConnectMode.JOIN,
                serverUrl = foundUrl,
                inviteCode = foundCode
            )
        }
        return null
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        if (content.isBlank() || sizePx <= 0) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.MARGIN to 1,
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }.getOrNull()
    }

    fun decodeFromYuv(
        yBytes: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int
    ): String? {
        if (width <= 0 || height <= 0) return null
        val tight = if (rowStride == width) {
            yBytes
        } else {
            val out = ByteArray(width * height)
            for (row in 0 until height) {
                val srcOffset = row * rowStride
                val copyLen = minOf(width, yBytes.size - srcOffset)
                if (copyLen > 0) {
                    System.arraycopy(yBytes, srcOffset, out, row * width, copyLen)
                }
            }
            out
        }
        val source = PlanarYUVLuminanceSource(tight, width, height, 0, 0, width, height, false)
        return decodeLuminanceSource(source)
    }

    fun decodeFromBitmap(bitmap: Bitmap): String? {
        val maxDim = maxOf(bitmap.width, bitmap.height)
        val scaled = if (maxDim > 1024) {
            val scale = 1024f / maxDim.toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        return decodeLuminanceSource(source)
    }

    private fun decodeLuminanceSource(source: com.google.zxing.LuminanceSource): String? {
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
        )
        val reader = QRCodeReader()
        runCatching {
            val result = reader.decode(BinaryBitmap(HybridBinarizer(source)), hints)
            if (!result.text.isNullOrBlank()) return result.text
        }
        reader.reset()
        runCatching {
            val result = reader.decode(BinaryBitmap(GlobalHistogramBinarizer(source)), hints)
            if (!result.text.isNullOrBlank()) return result.text
        }
        return null
    }
}
