package com.blacklaunch.qrcodes.ui

import com.blacklaunch.qrcodes.qr.CodeKind
import com.blacklaunch.qrcodes.qr.Symbol
import com.blacklaunch.qrcodes.qr.codeKind

/** Розумні межі вводу — щоб мільйон символів не гальмував і не ламав вигляд. */
object Limits {
    /** Назва коду, папки, форми. */
    const val NAME = 80

    /** Назва поля форми. */
    const val FIELD_LABEL = 40

    /** Зміст коду: більше не вміщає жоден QR (найбільший — 7089 цифр). У файлі від іншого трапляється що завгодно. */
    const val CONTENT = 8_000

    /** Форма з файлу, знаків (звичайна — кілька тисяч). */
    const val FORM = 400_000

    /** Текст на наклейці. */
    const val LABEL_TEXT = 200

    /** Варіанти вибору в полі форми (рядків). */
    const val OPTIONS = 100

    /** Скільки тексту взагалі можна вставити в поле «Зі списку». */
    const val LIST_TEXT = 200_000

    /** Від скількох кодів попереджаємо, що список може гальмувати. */
    const val MANY_CODES = 20_000
}

/**
 * Готові коди для маленьких картинок у списку й вибраному: рядок зник за край і з'явився знову — код береться з
 * пам'яті, а не рахується заново (легше для процесора під час гортання).
 */
object SymbolCache {
    private class Entry(val symbol: Symbol?)

    private val cache = android.util.LruCache<String, Entry>(400)

    /** Код запису так, як його сканують з екрана: з «Enter після коду», якщо це ввімкнено для нього. */
    fun forCode(code: com.blacklaunch.qrcodes.data.QrCode): Symbol? {
        val kind = code.codeKind
        val enter = EnterWay.text
        if (!EnterAfter.isOn(code.id) || enter.isEmpty() || !Symbol.supportsEnter(kind)) return get(code.content, kind)
        val key = "enter\u0000" + EnterWay.mode + "\u0000" + kind.storage + "\u0000" + code.content
        cache.get(key)?.let { return it.symbol }
        val s = Symbol.encodeWithEnter(code.content, kind, enter) ?: Symbol.encode(code.content, kind)
        cache.put(key, Entry(s))
        return s
    }

    /** Чи справді в коді є Enter: увімкнено, спосіб — не «Тисну сам», і він уміщається. Лише тоді це й пишемо. */
    fun hasEnter(code: com.blacklaunch.qrcodes.data.QrCode): Boolean {
        if (code.isForm || !EnterAfter.isOn(code.id)) return false
        return Symbol.encodeWithEnter(code.content, code.codeKind, EnterWay.text) != null
    }

    fun get(content: String, kind: CodeKind): Symbol? {
        val key = kind.storage + "\u0000" + content
        cache.get(key)?.let { return it.symbol }
        val s = Symbol.encode(content, kind)
        cache.put(key, Entry(s))
        return s
    }
}
