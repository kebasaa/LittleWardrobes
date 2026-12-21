package io.github.kebasaa.littlewardrobes.data.sync.pairing

import io.github.kebasaa.littlewardrobes.data.db.DeviceRole
import io.github.kebasaa.littlewardrobes.data.sync.identity.Fingerprints
import java.net.InetAddress

/**
 * What the QR code of an invitation says (work_plan.md B8 "Pairing"): only what the joining phone needs to reach
 * the inviting one, to check that it talks to it, and to prove that it scanned the code. Never data of the
 * household (SYNC-05).
 *
 * As text: `littlewardrobes:pair?v=1&h=<household>&d=<device>&a=<IPv4>[,<IPv4>…]&p=<port>&s=<secret>[&r=viewer]`,
 * with the device ID and the secret in lower-case hex.
 *
 * @property deviceId the inviting phone's device ID, which is the fingerprint of its certificate.
 * @property addresses where it listens, its IPv4 addresses in the home network.
 * @property secret [SECRET_BYTES] random bytes for this one invitation. Never sent over the network.
 * @property role what the joining phone may do (SYNC-15). It is in the code so that a phone that cannot join with
 *   viewing only says so before it connects; the inviting phone writes the role itself and does not ask.
 */
class PairingCode(
    val version: Int,
    val householdId: String,
    val deviceId: String,
    val addresses: List<InetAddress>,
    val port: Int,
    val secret: ByteArray,
    val role: DeviceRole = DeviceRole.FULL,
) {
    /** The text of the QR code. */
    fun text(): String = buildString {
        append(PREFIX)
        append("v=").append(version)
        append("&h=").append(householdId)
        append("&d=").append(deviceId)
        append("&a=").append(addresses.joinToString(",") { it.hostAddress.orEmpty() })
        append("&p=").append(port)
        append("&s=").append(Hex.encode(secret))
        if (role == DeviceRole.VIEWER) append("&r=").append(VIEWER)
    }

    override fun equals(other: Any?): Boolean = other is PairingCode && other.text() == text()

    override fun hashCode(): Int = text().hashCode()

    /** Without the secret, which must not end up in a log. */
    override fun toString(): String = "PairingCode(v$version, $deviceId, port $port, $role)"

    companion object {
        /** The version of the pairing protocol that this app speaks. */
        const val VERSION = 1

        /** 128 bits. */
        const val SECRET_BYTES = 16

        private const val PREFIX = "littlewardrobes:pair?"
        private const val VIEWER = "viewer"
        private const val MAX_PORT = 65_535
        private const val MAX_ADDRESSES = 4
        private val householdPattern = Regex("[0-9A-Za-z-]{1,64}")
        private val ipv4Pattern = Regex("(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})")

        /** Whether [text] is the code of an invitation, of this or another version of the app. */
        fun isPairingCode(text: String): Boolean = text.startsWith(PREFIX)

        /** Whether [text] is the code of an invitation from a newer version of the app. */
        fun isNewerVersion(text: String): Boolean =
            isPairingCode(text) && (fieldsOf(text)?.get("v")?.toIntOrNull()?.let { it > VERSION } ?: false)

        /**
         * The code in [text], or null if it is not one of this version, or not complete. No name is looked up:
         * the addresses are numbers.
         */
        fun parse(text: String): PairingCode? {
            if (!isPairingCode(text)) return null
            val fields = fieldsOf(text) ?: return null
            val version = fields["v"]?.toIntOrNull()
            val householdId = fields["h"]?.takeIf { householdPattern.matches(it) }
            val deviceId = fields["d"]?.takeIf { Fingerprints.isFingerprint(it) }
            val addresses = fields["a"]?.split(',')?.map { ipv4(it) ?: return null }
            val port = fields["p"]?.toIntOrNull()?.takeIf { it in 1..MAX_PORT }
            val secret = fields["s"]?.let { Hex.decode(it) }?.takeIf { it.size == SECRET_BYTES }
            val role = when (fields["r"]) {
                null -> DeviceRole.FULL
                VIEWER -> DeviceRole.VIEWER
                else -> return null
            }
            if (version != VERSION || householdId == null || deviceId == null || port == null || secret == null) {
                return null
            }
            if (addresses.isNullOrEmpty() || addresses.size > MAX_ADDRESSES) return null
            return PairingCode(version, householdId, deviceId, addresses, port, secret, role)
        }

        /** The fields after the prefix; null if a field is there twice or has no value. */
        private fun fieldsOf(text: String): Map<String, String>? {
            val fields = mutableMapOf<String, String>()
            for (part in text.removePrefix(PREFIX).split('&')) {
                val name = part.substringBefore('=', missingDelimiterValue = "")
                val value = part.substringAfter('=', missingDelimiterValue = "")
                if (name.isEmpty() || value.isEmpty() || name in fields) return null
                fields[name] = value
            }
            return fields
        }

        private fun ipv4(text: String): InetAddress? {
            val match = ipv4Pattern.matchEntire(text) ?: return null
            val parts = match.groupValues.drop(1).map { it.toInt() }
            if (parts.any { it > MAX_BYTE }) return null
            return InetAddress.getByAddress(ByteArray(parts.size) { parts[it].toByte() })
        }

        private const val MAX_BYTE = 255
    }
}

/** Bytes as lower-case hex, as in fingerprints. */
internal object Hex {
    private const val DIGITS = "0123456789abcdef"

    fun encode(bytes: ByteArray): String {
        val text = StringBuilder(bytes.size * 2)
        for (byte in bytes) {
            val value = byte.toInt() and 0xff
            text.append(DIGITS[value ushr 4]).append(DIGITS[value and 0x0f])
        }
        return text.toString()
    }

    /** Null unless [text] is lower-case hex of whole bytes. */
    fun decode(text: String): ByteArray? {
        if (text.length % 2 != 0) return null
        val bytes = ByteArray(text.length / 2)
        for (index in bytes.indices) {
            val high = DIGITS.indexOf(text[2 * index])
            val low = DIGITS.indexOf(text[2 * index + 1])
            if (high < 0 || low < 0) return null
            bytes[index] = ((high shl 4) or low).toByte()
        }
        return bytes
    }
}
