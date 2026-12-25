package com.blacklaunch.qrcodes.share

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Запрошення, яке отримувач показує QR-кодом: за чим шукати його телефон ([id]), куди під'єднатися ([psm]) і
 * одноразовий ключ. Ключ є лише в цьому QR — хто його не бачив, ні прочитати, ні підкинути нічого не зможе.
 */
class Invite(val id: UUID, val psm: Int, val key: ByteArray) {
    val text: String
        get() = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(
            ByteBuffer.allocate(SIZE).putLong(id.mostSignificantBits).putLong(id.leastSignificantBits).putShort(psm.toShort()).put(key).array(),
        )

    companion object {
        const val PREFIX = "GLYPH1:"
        private const val KEY = 32
        private const val SIZE = 16 + 2 + KEY

        fun create(psm: Int): Invite = Invite(UUID.randomUUID(), psm, ByteArray(KEY).also { SecureRandom().nextBytes(it) })

        /** null — це не запрошення Glyph. */
        fun parse(text: String): Invite? = runCatching {
            if (!text.startsWith(PREFIX)) return null
            val b = ByteBuffer.wrap(Base64.getUrlDecoder().decode(text.removePrefix(PREFIX).trim()))
            if (b.remaining() != SIZE) return null
            Invite(UUID(b.getLong(), b.getLong()), b.getShort().toInt() and 0xFFFF, ByteArray(KEY).also { b.get(it) })
        }.getOrNull()
    }
}

/**
 * Зашифрований канал поверх Bluetooth: AES-256-GCM шматками. Номер шматка й напрямок входять у nonce, тож шматок не
 * можна ні підмінити, ні переставити, ні повернути назад; довжина йде першою — обрив видно.
 */
class SealedChannel(input: InputStream, output: OutputStream, key: ByteArray, sender: Boolean) {
    private val from = DataInputStream(input.buffered())
    private val to = DataOutputStream(output.buffered(CHUNK + 64))
    private val secret = SecretKeySpec(key, "AES")
    private val mine = if (sender) 1 else 2
    private val theirs = 3 - mine
    private var sent = 0L
    private var got = 0L

    fun write(data: ByteArray, size: Int = data.size) {
        val sealed = cipher(Cipher.ENCRYPT_MODE, mine, sent++).doFinal(data, 0, size)
        to.writeInt(sealed.size)
        to.write(sealed)
        to.flush()
    }

    fun read(): ByteArray {
        val size = from.readInt()
        if (size !in TAG..CHUNK + TAG) throw IOException("bad frame")
        val sealed = ByteArray(size)
        from.readFully(sealed)
        return cipher(Cipher.DECRYPT_MODE, theirs, got++).doFinal(sealed)
    }

    private fun cipher(mode: Int, side: Int, n: Long): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, secret, GCMParameterSpec(TAG * 8, ByteBuffer.allocate(12).putInt(side).putLong(n).array()))
    }

    companion object {
        const val CHUNK = 8 * 1024
        private const val TAG = 16
    }
}

/** Розмова двох Glyph: довжина → вміст → «отримано». [onProgress] — частка 0…1. */
object Protocol {
    private const val MAGIC = 0x474C5031 // GLP1
    private val OK = byteArrayOf(1)

    fun send(channel: SealedChannel, data: InputStream, size: Long, onProgress: (Float) -> Unit) {
        channel.write(ByteBuffer.allocate(12).putInt(MAGIC).putLong(size).array())
        val buffer = ByteArray(SealedChannel.CHUNK)
        var done = 0L
        while (done < size) {
            val n = data.read(buffer)
            if (n < 0) throw IOException("short data")
            channel.write(buffer, n)
            done += n
            onProgress(done.toFloat() / size)
        }
        if (!channel.read().contentEquals(OK)) throw IOException("no confirmation")
    }

    /** Перший шматок: чи це той, хто бачив наш QR. Повертає розмір того, що прийде. */
    fun greet(channel: SealedChannel, max: Long): Long {
        val b = ByteBuffer.wrap(channel.read())
        if (b.remaining() != 12 || b.getInt() != MAGIC) throw IOException("bad hello")
        return b.getLong().also { if (it !in 1..max) throw IOException("bad size") }
    }

    fun receive(channel: SealedChannel, size: Long, out: OutputStream, onProgress: (Float) -> Unit) {
        var done = 0L
        while (done < size) {
            val part = channel.read()
            if (part.isEmpty() || done + part.size > size) throw IOException("bad part")
            out.write(part)
            done += part.size
            onProgress(done.toFloat() / size)
        }
        out.flush()
        channel.write(OK)
    }
}
