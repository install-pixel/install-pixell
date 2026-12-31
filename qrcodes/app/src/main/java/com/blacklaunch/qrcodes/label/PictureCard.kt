package com.blacklaunch.qrcodes.label

import com.blacklaunch.qrcodes.qr.CodeKind
import com.blacklaunch.qrcodes.qr.QrMatrix
import com.blacklaunch.qrcodes.qr.Symbol

/**
 * Код картинкою для месенджера: біла картка, код і назва під ним. Її відкриє будь-хто й прочитає будь-яка камера —
 * Glyph для цього не потрібен. Малює її той самий LabelRenderer, тож розміри — у мм, але кожна клітинка — рівно ціле
 * число пікселів: краї лишаються чіткими й після стиснення в месенджері.
 */
object PictureCard {
    private const val PX = LabelRenderer.PNG_PX_PER_MM
    private const val QR_PX = 600
    private const val BARS_PX = 900

    /** Дрібніша клітинка густого QR після стиснення вже розпливається. */
    private const val MIN_MODULE_PX = 7
    private const val MIN_BAR_PX = 4
    private const val EDGE_PX = 48

    fun of(content: String, title: String, kind: String): LabelDesign? {
        val symbol = Symbol.encode(content, CodeKind.of(kind)) ?: return null
        val qr = (symbol as? Symbol.Qr)?.matrix?.size
        val modules = qr ?: ((symbol as Symbol.Bars).modules.size + 2 * Symbol.BAR_QUIET)
        val module = if (qr != null) maxOf(QR_PX / modules, MIN_MODULE_PX) else maxOf(BARS_PX / modules, MIN_BAR_PX)
        // Біле поле довкола QR — чотири клітинки, інакше частина камер його не бачить (у штрихкоду воно всередині).
        val edge = (if (qr != null) maxOf(EDGE_PX, QrMatrix.QUIET_ZONE * module) else EDGE_PX) / PX
        val code = Element.Qr(1, 0f, 0f, content, title, modules * module / PX, caption = title.isNotBlank(), barcode = qr == null, kind = kind)
        val block = qrBlockHeight(code)
        // Під підписом і так є місце на другий рядок — додаткового поля знизу не треба.
        val size = LabelSize(code.side + 2 * edge, edge + block + if (code.caption) 0f else edge, custom = true)
        return LabelDesign(size, listOf(code.copy(cx = size.widthMm / 2, cy = edge + block / 2)))
    }
}
