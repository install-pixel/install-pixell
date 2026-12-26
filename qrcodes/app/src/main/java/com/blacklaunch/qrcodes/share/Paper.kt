package com.blacklaunch.qrcodes.share

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater

/** Один код на папері. */
data class PaperCode(val folder: String?, val name: String?, val content: String, val format: String, val enter: Boolean)

/** Усе, що лежить у роздрукованих QR: коди й форми (JSON). */
data class PaperPack(val codes: List<PaperCode>, val forms: List<String>)

/** Одна частина: [id] — спільний для набору, [index] з [total]. */
class PaperPart(val id: Int, val index: Int, val total: Int, val data: ByteArray)

/**
 * «QR для друку»: самі коди — просто в QR, тож їх забирають із паперу без другого телефона й без зв'язку. Стиснене
 * ділиться на частини; кожна — окремий QR. Текст — лише знаки «буквено-цифрового» режиму QR (Base45): так у той самий QR
 * входить на третину більше, ніж із Base64. Формат лишається на папері надовго, тож міняти його — лише з новим номером.
 */
object Paper {
    private const val MARK = "GLYPH-P"
    const val PREFIX = MARK + "1:"
    private const val HEAD = 6

    /** Більше частин сканувати вже марудно — тоді краще файлом. */
    const val MAX_PARTS = 20

    /** Скільки щонайбільше розпакувати: пошкоджений чи підроблений QR не з'їсть пам'ять. */
    private const val MAX_RAW = 2 * 1024 * 1024
    private const val ABC = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:"

    /** Це наш папір (хоч би й новішої версії). */
    fun isPaper(text: String): Boolean = text.startsWith(MARK)

    /** Папір із новішого Glyph: формату ще не знаємо. */
    fun isNewer(text: String): Boolean = isPaper(text) && (text.removePrefix(MARK).substringBefore(':').toIntOrNull() ?: 0) > 1

    // ——— зміст ———

    fun pack(p: PaperPack): ByteArray {
        val out = ByteArrayOutputStream()
        val folders = p.codes.mapNotNull { it.folder }.distinct()
        out.number(folders.size)
        folders.forEach { out.text(it) }
        out.number(p.codes.size)
        var last = ""
        p.codes.forEach { c ->
            val same = c.format == last
            out.write((if (c.enter) ENTER else 0) or (if (c.name != null) NAMED else 0) or (if (same) SAME else 0))
            if (!same) out.text(c.format)
            last = c.format
            out.number(if (c.folder == null) 0 else folders.indexOf(c.folder) + 1)
            c.name?.let { out.text(it) }
            out.text(c.content)
        }
        out.number(p.forms.size)
        p.forms.forEach { out.text(it) }
        return deflate(out.toByteArray())
    }

    /** null — пошкоджено. */
    fun unpack(data: ByteArray): PaperPack? = runCatching {
        val b = ByteArrayInputStream(inflate(data) ?: return null)
        val folders = List(b.count()) { b.text() }
        var format = ""
        val codes = List(b.count()) {
            val flags = b.read().also { require(it >= 0) }
            if (flags and SAME == 0) format = b.text()
            val folder = b.number().let { if (it == 0) null else folders[it - 1] }
            val name = if (flags and NAMED != 0) b.text() else null
            PaperCode(folder, name, b.text(), format, flags and ENTER != 0)
        }
        PaperPack(codes, List(b.count()) { b.text() })
    }.getOrNull()

    // ——— частини ———

    /** Скільки байтів змісту входить у QR, не густіший за [modules] клітинок на сторону (корекція M, як у [com.blacklaunch.qrcodes.qr.QrMatrix]). */
    fun room(modules: Int): Int {
        val number = (modules - 17) / 4
        if (number < 1) return 0
        val v = com.google.zxing.qrcode.decoder.Version.getVersionForNumber(number.coerceAtMost(40))
        val bytes = v.totalCodewords - v.getECBlocksForLevel(com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M).totalECCodewords
        val bits = bytes * 8 - 4 - (if (number < 10) 9 else if (number < 27) 11 else 13)
        val chars = bits / 11 * 2 + (if (bits % 11 >= 6) 1 else 0) - PREFIX.length
        return (chars / 3 * 2 + (if (chars % 3 == 2) 1 else 0) - HEAD).coerceAtLeast(0)
    }

    /** Тексти QR: по змозі порівну, щоб усі були однаково легкі для камери. null — забагато частин або QR замалий. */
    fun split(data: ByteArray, room: Int): List<String>? {
        if (room < MIN_ROOM || data.isEmpty()) return null
        val total = (data.size + room - 1) / room
        if (total > MAX_PARTS) return null
        val id = CRC32().apply { update(data) }.value.toInt()
        return List(total) { i ->
            val from = (data.size.toLong() * i / total).toInt()
            val to = (data.size.toLong() * (i + 1) / total).toInt()
            PREFIX + base45(ByteBuffer.allocate(HEAD + to - from).putInt(id).put(i.toByte()).put(total.toByte()).put(data, from, to - from).array())
        }
    }

    /** null — не частина або пошкоджена. */
    fun parse(text: String): PaperPart? = runCatching {
        if (!text.startsWith(PREFIX)) return null
        val b = ByteBuffer.wrap(unbase45(text.substring(PREFIX.length)))
        val id = b.getInt()
        val index = b.get().toInt() and 0xFF
        val total = b.get().toInt() and 0xFF
        if (total !in 1..MAX_PARTS || index >= total || !b.hasRemaining()) return null
        PaperPart(id, index, total, ByteArray(b.remaining()).also { b.get(it) })
    }.getOrNull()

    private fun base45(data: ByteArray): String = buildString(data.size * 3 / 2 + 2) {
        for (i in data.indices step 2) {
            val a = data[i].toInt() and 0xFF
            if (i + 1 < data.size) {
                val v = a * 256 + (data[i + 1].toInt() and 0xFF)
                append(ABC[v % 45]).append(ABC[v / 45 % 45]).append(ABC[v / 2025])
            } else {
                append(ABC[a % 45]).append(ABC[a / 45])
            }
        }
    }

    private fun unbase45(text: String): ByteArray {
        val out = ByteArrayOutputStream(text.length * 2 / 3 + 1)
        for (i in text.indices step 3) {
            val d = text.substring(i, minOf(i + 3, text.length)).map { c -> ABC.indexOf(c).also { require(it >= 0) } }
            require(d.size > 1)
            val v = d[0] + d[1] * 45 + (d.getOrNull(2) ?: 0) * 2025
            if (d.size == 3) { require(v <= 0xFFFF); out.write(v shr 8) } else require(v <= 0xFF)
            out.write(v and 0xFF)
        }
        return out.toByteArray()
    }

    // ——— дрібниці ———

    private const val ENTER = 1
    private const val NAMED = 2
    private const val SAME = 4

    /** Менше в один QR класти немає сенсу (наклейка замала). */
    private const val MIN_ROOM = 24

    private fun ByteArrayOutputStream.number(n: Int) {
        var v = n
        while (v > 127) { write(v and 127 or 128); v = v ushr 7 }
        write(v)
    }

    private fun ByteArrayOutputStream.text(s: String) = s.toByteArray().let { number(it.size); write(it, 0, it.size) }

    private fun InputStream.number(): Int {
        var v = 0
        var shift = 0
        while (true) {
            val b = read()
            require(b >= 0 && shift < 28)
            v = v or ((b and 127) shl shift)
            if (b < 128) return v
            shift += 7
        }
    }

    /** Скільки записів далі: кожен — щонайменше байт, тож більше, ніж лишилось, бути не може. */
    private fun InputStream.count(): Int = number().also { require(it <= available()) }

    private fun InputStream.text(): String {
        val size = count()
        val b = ByteArray(size)
        require(size == 0 || read(b) == size)
        return String(b)
    }

    private fun deflate(raw: ByteArray): ByteArray {
        val d = Deflater(Deflater.BEST_COMPRESSION, true)
        try {
            d.setInput(raw)
            d.finish()
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            while (!d.finished()) out.write(buffer, 0, d.deflate(buffer))
            return out.toByteArray()
        } finally {
            d.end()
        }
    }

    private fun inflate(data: ByteArray): ByteArray? {
        val i = Inflater(true)
        try {
            // Зайвий байт у кінці: так вимагає Inflater без заголовка.
            i.setInput(data + 0)
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            while (!i.finished()) {
                val n = i.inflate(buffer)
                if (n == 0 || out.size() + n > MAX_RAW) return null
                out.write(buffer, 0, n)
            }
            return out.toByteArray()
        } finally {
            i.end()
        }
    }
}

/** Збирає частини зі сканування: порядок довільний, повтор не шкодить, частини різних наборів не змішуються. */
class PaperStack {
    sealed interface Step {
        /** Є [have] з [total]; [fresh] — ця частина нова. */
        data class More(val have: Int, val total: Int, val fresh: Boolean) : Step
        class Whole(val data: ByteArray) : Step
        data object Broken : Step
    }

    private val sets = HashMap<Pair<Int, Int>, Array<ByteArray?>>()

    fun add(text: String): Step {
        val p = Paper.parse(text) ?: return Step.Broken
        val key = p.id to p.total
        val set = sets.getOrPut(key) { arrayOfNulls(p.total) }
        val fresh = set[p.index] == null
        if (fresh) set[p.index] = p.data
        val have = set.count { it != null }
        if (have < p.total) return Step.More(have, p.total, fresh)
        sets.remove(key)
        val all = ByteArrayOutputStream().also { o -> set.forEach { o.write(it!!, 0, it.size) } }.toByteArray()
        return if (CRC32().apply { update(all) }.value.toInt() == p.id) Step.Whole(all) else Step.Broken
    }

    fun clear() = sets.clear()
}
