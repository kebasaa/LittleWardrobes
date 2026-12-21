package io.github.kebasaa.littlewardrobes.data.sync.discovery

/**
 * What a phone of a household advertises (work_plan.md B8 "Discovery", SYNC-07): the DNS-SD service
 * [SERVICE_TYPE] with a TXT record of its household ID and device ID. Nothing personal: no names of
 * the phone, the parents or the children. The device ID is the fingerprint of the phone's certificate,
 * which is public anyway (it is sent in every TLS handshake).
 *
 * Anyone on the Wi-Fi can advertise anything, so [parse] trusts nothing: a value that is missing, too
 * long or not of the expected form makes the whole record count as not ours. Whether the device may
 * be contacted is decided by `PeerFilter` (paired, not revoked), and whether it is that device by the
 * TLS handshake (`PeerTrust`).
 */
object DiscoveryTxt {
    /** At most 15 characters before `._tcp` (RFC 6763, 7.2): `littlewardrobes` has exactly 15. */
    const val SERVICE_TYPE = "_littlewardrobes._tcp"

    /** The version of this record, so that a later one can be told apart. */
    const val VERSION = 1

    const val KEY_VERSION = "v"
    const val KEY_HOUSEHOLD = "h"
    const val KEY_DEVICE = "d"

    /** A DNS-SD TXT string is at most 255 bytes, key and `=` included. */
    private const val MAX_ENTRY_BYTES = 255

    /** More entries than this: not a record of this app. */
    private const val MAX_ENTRIES = 32

    private const val MAX_HOUSEHOLD_ID_LENGTH = 64
    private const val DEVICE_ID_LENGTH = 64
    private const val MAX_VERSION_LENGTH = 4

    private val householdIdPattern = Regex("[A-Za-z0-9._-]{1,$MAX_HOUSEHOLD_ID_LENGTH}")
    private val deviceIdPattern = Regex("[0-9a-f]{$DEVICE_ID_LENGTH}")
    private val versionPattern = Regex("[0-9]{1,$MAX_VERSION_LENGTH}")

    /** The TXT record of this phone. */
    fun attributes(householdId: String, deviceId: String): Map<String, String> = linkedMapOf(
        KEY_VERSION to VERSION.toString(),
        KEY_HOUSEHOLD to householdId,
        KEY_DEVICE to deviceId,
    )

    /**
     * The household and device of a TXT record, or null if it is not one of this app. Keys are compared
     * without regard to case (RFC 6763, 6.4); of a key given twice, the first one counts. A version
     * that is missing or malformed is null: the rest of the record is still read, and the sync itself
     * (HELLO) tells whether both phones understand each other.
     */
    fun parse(attributes: Map<String, ByteArray?>?): Advertisement? {
        if (attributes == null || attributes.size > MAX_ENTRIES) return null
        val values = HashMap<String, ByteArray?>()
        for ((key, value) in attributes) {
            val name = key.lowercase()
            if (name !in values) values[name] = value
        }
        val householdId = text(values, KEY_HOUSEHOLD)?.takeIf { householdIdPattern.matches(it) } ?: return null
        val deviceId = text(values, KEY_DEVICE)?.lowercase()?.takeIf { deviceIdPattern.matches(it) } ?: return null
        val version = text(values, KEY_VERSION)?.takeIf { versionPattern.matches(it) }?.toInt()
        return Advertisement(householdId = householdId, deviceId = deviceId, version = version)
    }

    /** The value as printable ASCII, or null if it is missing, empty, too long or anything else. */
    private fun text(values: Map<String, ByteArray?>, key: String): String? {
        val bytes = values[key] ?: return null
        if (bytes.isEmpty() || key.length + 1 + bytes.size > MAX_ENTRY_BYTES) return null
        if (bytes.any { it < PRINTABLE_FIRST || it > PRINTABLE_LAST }) return null
        return String(bytes, Charsets.US_ASCII)
    }

    private const val PRINTABLE_FIRST: Byte = 0x21
    private const val PRINTABLE_LAST: Byte = 0x7e
}

/** A TXT record of this app ([DiscoveryTxt.parse]): not yet a peer to trust. */
data class Advertisement(
    val householdId: String,
    val deviceId: String,
    /** Null if it was missing or malformed. */
    val version: Int?,
)
