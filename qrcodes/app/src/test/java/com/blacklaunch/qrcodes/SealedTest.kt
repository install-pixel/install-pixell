package com.blacklaunch.qrcodes

import com.blacklaunch.qrcodes.share.Invite
import com.blacklaunch.qrcodes.share.Protocol
import com.blacklaunch.qrcodes.share.SealedChannel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** Передавання напряму: доходить цілим, без ключа з QR не читається й не підробляється. */
class SealedTest {
    @Test
    fun inviteFitsQrAndComesBack() {
        val a = Invite.create(0x00C1)
        val b = Invite.parse(a.text)!!
        assertEquals(a.id, b.id)
        assertEquals(a.psm, b.psm)
        assertArrayEquals(a.key, b.key)
        assertTrue(a.text.length < 90)
        assertNull(Invite.parse("https://example.com"))
        assertNull(Invite.parse(Invite.PREFIX + "abc"))
    }

    @Test
    fun wholePackageArrives() {
        val invite = Invite.create(1)
        val data = ByteArray(300_001) { (it * 31).toByte() }
        val out = ByteArrayOutputStream()
        ServerSocket(0).use { door ->
            val sender = thread {
                Socket("127.0.0.1", door.localPort).use { s ->
                    Protocol.send(SealedChannel(s.getInputStream(), s.getOutputStream(), invite.key, sender = true), data.inputStream(), data.size.toLong()) {}
                }
            }
            door.accept().use { s ->
                val c = SealedChannel(s.getInputStream(), s.getOutputStream(), invite.key, sender = false)
                Protocol.receive(c, Protocol.greet(c, 1_000_000), out) {}
                s.getInputStream().read()
            }
            sender.join()
        }
        assertArrayEquals(data, out.toByteArray())
    }

    private fun sealed(key: ByteArray, vararg parts: String): ByteArray = ByteArrayOutputStream().also { o ->
        SealedChannel(ByteArrayInputStream(ByteArray(0)), o, key, sender = true).let { c -> parts.forEach { c.write(it.toByteArray()) } }
    }.toByteArray()

    private fun reader(bytes: ByteArray, key: ByteArray) = SealedChannel(bytes.inputStream(), ByteArrayOutputStream(), key, sender = false)

    @Test
    fun strangerCannotReadOrForge() {
        val key = Invite.create(1).key
        val wire = sealed(key, "PASSWORD", "SECOND")
        assertFalse(String(wire, Charsets.ISO_8859_1).contains("PASSWORD"))
        assertEquals("PASSWORD", String(reader(wire, key).read()))
        assertThrows(Exception::class.java) { reader(wire, Invite.create(1).key).read() }
        assertThrows(Exception::class.java) { reader(wire.copyOf().also { it[10] = (it[10] + 1).toByte() }, key).read() }
        // Той самий шматок удруге (повтор) не приймається.
        val first = wire.copyOf(4 + 8 + 16)
        val twice = reader(first + first, key)
        twice.read()
        assertThrows(Exception::class.java) { twice.read() }
    }
}
