package io.github.kebasaa.littlewardrobes.data.sync.discovery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** SYNC-07: the TXT record is read defensively; anything odd is not a record of this app. */
class DiscoveryTxtTest {
    private val household = "0193d9e4-8a4f-7c3e-9b1a-2f4e6d8c0a1b"
    private val device = "0123456789abcdef".repeat(4)

    private fun record(vararg entries: Pair<String, String?>): Map<String, ByteArray?> =
        entries.associate { (key, value) -> key to value?.toByteArray(Charsets.UTF_8) }

    private fun valid(): Map<String, ByteArray?> = record("v" to "1", "h" to household, "d" to device)

    @Test
    fun whatAPhoneAdvertisesIsReadBack() {
        val attributes = DiscoveryTxt.attributes(household, device)
        assertEquals(mapOf("v" to "1", "h" to household, "d" to device), attributes)
        val parsed = DiscoveryTxt.parse(attributes.mapValues { it.value.toByteArray(Charsets.UTF_8) })
        assertEquals(Advertisement(household, device, version = 1), parsed)
    }

    @Test
    fun theServiceTypeHasAtMostFifteenCharacters() {
        val name = DiscoveryTxt.SERVICE_TYPE.removePrefix("_").substringBefore("._tcp")
        assertEquals(15, name.length)
    }

    @Test
    fun missingValuesAreNotARecordOfThisApp() {
        assertNull(DiscoveryTxt.parse(null))
        assertNull(DiscoveryTxt.parse(emptyMap()))
        assertNull(DiscoveryTxt.parse(record("v" to "1", "d" to device)))
        assertNull(DiscoveryTxt.parse(record("v" to "1", "h" to household)))
        assertNull(DiscoveryTxt.parse(record("h" to null, "d" to device)))
        assertNull(DiscoveryTxt.parse(record("h" to household, "d" to null)))
        assertNull(DiscoveryTxt.parse(record("h" to "", "d" to device)))
        assertNull(DiscoveryTxt.parse(record("h" to household, "d" to "")))
    }

    @Test
    fun malformedDeviceIdsAreIgnored() {
        listOf(
            device.dropLast(1), // too short
            device + "0", // too long
            device.dropLast(1) + "g", // not hex
            device.dropLast(1) + " ",
            "../" + device.drop(3),
        ).forEach { assertNull(it, DiscoveryTxt.parse(record("h" to household, "d" to it))) }
    }

    @Test
    fun malformedHouseholdIdsAreIgnored() {
        listOf(
            "a".repeat(65),
            "home sweet home",
            "household\n",
            "Müller",
            "a;DROP TABLE",
        ).forEach { assertNull(it, DiscoveryTxt.parse(record("h" to it, "d" to device))) }
    }

    @Test
    fun oversizedAndNonAsciiValuesAreIgnored() {
        val huge = ByteArray(10_000) { 'a'.code.toByte() }
        assertNull(DiscoveryTxt.parse(mapOf("h" to huge, "d" to device.toByteArray())))
        val notText = byteArrayOf(0x61, 0x00, 0x62)
        assertNull(DiscoveryTxt.parse(mapOf("h" to notText, "d" to device.toByteArray())))
        val highBytes = byteArrayOf(0xc3.toByte(), 0xa9.toByte())
        assertNull(DiscoveryTxt.parse(mapOf("h" to highBytes, "d" to device.toByteArray())))
    }

    @Test
    fun tooManyEntriesAreNotARecordOfThisApp() {
        val crowded = valid() + (1..40).associate { "x$it" to byteArrayOf(0x31) }
        assertNull(DiscoveryTxt.parse(crowded))
    }

    @Test
    fun keysAreReadWithoutRegardToCaseAndOtherKeysDoNotMatter() {
        val parsed = DiscoveryTxt.parse(record("V" to "1", "H" to household, "D" to device.uppercase(), "other" to "x"))
        assertEquals(Advertisement(household, device, version = 1), parsed)
    }

    @Test
    fun aMissingOrMalformedVersionLeavesTheRestReadable() {
        assertEquals(null, DiscoveryTxt.parse(record("h" to household, "d" to device))?.version)
        assertEquals(Advertisement(household, device, null), DiscoveryTxt.parse(record("v" to "one", "h" to household, "d" to device)))
        assertEquals(Advertisement(household, device, null), DiscoveryTxt.parse(record("v" to "12345", "h" to household, "d" to device)))
        assertEquals(2, DiscoveryTxt.parse(record("v" to "2", "h" to household, "d" to device))?.version)
    }
}
