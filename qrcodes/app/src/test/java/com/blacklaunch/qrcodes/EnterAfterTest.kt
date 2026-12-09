package com.blacklaunch.qrcodes

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitArray
import com.google.zxing.common.BitMatrix
import com.google.zxing.oned.Code128Reader
import com.google.zxing.oned.Code128Writer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * «Enter після коду»: сканер, що читає такий код, отримує текст і одразу Enter (символ CR) — як людина, що набрала
 * логін і натиснула Enter. Перевіряємо тим самим розпізнавачем, що в багатьох сканерах (ZXing).
 */
class EnterAfterTest {
    @Test
    fun code128CarriesEnter() {
        val text = "LOGIN42AB" + "\r"
        val bars = Code128Writer().encode(text)
        val row = BitArray(bars.size + 40).apply { bars.forEachIndexed { i, b -> if (b) set(i + 20) } }
        val read = Code128Reader().decodeRow(0, row, null).text
        assertEquals(text, read)
    }

    @Test
    fun qrCarriesEnter() {
        val text = "LOGIN42AB" + "\r"
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 200, 200, mapOf(EncodeHintType.MARGIN to 4))
        val source = object : com.google.zxing.LuminanceSource(m.width, m.height) {
            override fun getRow(y: Int, row: ByteArray?): ByteArray = ByteArray(width) { x -> if (m[x, y]) 0 else -1 }
            override fun getMatrix(): ByteArray = ByteArray(width * height) { i -> if (m[i % width, i / width]) 0 else -1 }
        }
        val read = QRCodeReader().decode(BinaryBitmap(com.google.zxing.common.HybridBinarizer(source))).text
        assertEquals(text, read)
    }
}
