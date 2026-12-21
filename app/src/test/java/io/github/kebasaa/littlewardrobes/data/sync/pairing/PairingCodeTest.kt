package io.github.kebasaa.littlewardrobes.data.sync.pairing

import java.net.InetAddress
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The text of the pairing QR code (work_plan.md B8 "Pairing"). */
class PairingCodeTest {
    private val fingerprint = "0123456789abcdef".repeat(4)
    private val secret = ByteArray(PairingCode.SECRET_BYTES) { (it * 17).toByte() }
    private val code = PairingCode(
        version = PairingCode.VERSION,
        householdId = "0193f0c4-6d2a-7b1e-9c3d-2f4e5a6b7c8d",
        deviceId = fingerprint,
        addresses = listOf(InetAddress.getByName("192.168.1.23"), InetAddress.getByName("10.0.0.7")),
        port = 41_234,
        secret = secret,
    )

    @Test
    fun theTextHasEverythingAndIsReadBack() {
        val text = code.text()

        assertEquals(
            "littlewardrobes:pair?v=1&h=0193f0c4-6d2a-7b1e-9c3d-2f4e5a6b7c8d&d=$fingerprint" +
                "&a=192.168.1.23,10.0.0.7&p=41234&s=00112233445566778899aabbccddeeff",
            text,
        )
        val read = assertNotNullAndGet(PairingCode.parse(text))
        assertEquals(code, read)
        assertEquals(code.addresses, read.addresses)
        assertArrayEquals(secret, read.secret)
        assertTrue(PairingCode.isPairingCode(text))
        assertFalse(PairingCode.isNewerVersion(text))
    }

    @Test
    fun theSecretIsNeverInTheDescription() {
        assertFalse(code.toString().contains("00112233"))
        assertFalse(code.toString().contains(code.text()))
    }

    @Test
    fun otherCodesAreNotRead() {
        val text = code.text()
        listOf(
            "https://example.org/pair?v=1",
            "",
            text.replace("littlewardrobes:", "otherapp:"),
            text.replace("&s=00112233445566778899aabbccddeeff", ""),
            text.replace("s=00112233445566778899aabbccddeeff", "s=0011"),
            text.replace("s=00112233445566778899aabbccddeeff", "s=00112233445566778899AABBCCDDEEFF"),
            text.replace("d=$fingerprint", "d=${fingerprint.dropLast(2)}"),
            text.replace("p=41234", "p=0"),
            text.replace("p=41234", "p=70000"),
            text.replace("a=192.168.1.23,10.0.0.7", "a=192.168.1.256"),
            // Names are never looked up.
            text.replace("a=192.168.1.23,10.0.0.7", "a=example.org"),
            text.replace("a=192.168.1.23,10.0.0.7", "a=::1"),
            text.replace("h=0193f0c4-6d2a-7b1e-9c3d-2f4e5a6b7c8d", "h=a&b"),
            text + "&p=1",
        ).forEach { assertNull(it, PairingCode.parse(it)) }
    }

    @Test
    fun aCodeOfANewerVersionIsRecognised() {
        val newer = code.text().replace("v=1", "v=2")

        assertNull(PairingCode.parse(newer))
        assertTrue(PairingCode.isNewerVersion(newer))
        assertFalse(PairingCode.isNewerVersion("https://example.org/?v=2"))
    }

    private fun <T> assertNotNullAndGet(value: T?): T {
        assertNotNull(value)
        return value!!
    }
}
