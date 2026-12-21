package io.github.kebasaa.littlewardrobes.data.sync.identity

import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.X509Certificate

/**
 * A device's key pair: the private key (in the Android Keystore on a phone, so it never leaves it)
 * and the self-signed certificate with its public key (work_plan.md B8 "Identity").
 *
 * Never log or show [privateKey]; the certificate and its [fingerprint] are public.
 */
class DeviceKey(
    val privateKey: PrivateKey,
    val certificate: X509Certificate,
) {
    /** SHA-256 of the certificate in lower-case hex: the device ID, and what other phones pin. */
    val fingerprint: String = Fingerprints.of(certificate)

    override fun toString(): String = "DeviceKey($fingerprint)"
}

/** Certificate fingerprints as the app writes them: device IDs and pinned certificates. */
object Fingerprints {
    /** SHA-256 of the DER form of [certificate], 64 lower-case hex digits. */
    fun of(certificate: X509Certificate): String = of(certificate.encoded)

    /** SHA-256 of [encodedCertificate] (DER), 64 lower-case hex digits. */
    fun of(encodedCertificate: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(encodedCertificate)
        val text = StringBuilder(digest.size * 2)
        for (byte in digest) {
            val value = byte.toInt() and 0xff
            text.append(HEX[value ushr 4]).append(HEX[value and 0x0f])
        }
        return text.toString()
    }

    /** Whether [text] has the form of a fingerprint (it may still belong to no device). */
    fun isFingerprint(text: String): Boolean =
        text.length == LENGTH && text.all { it in '0'..'9' || it in 'a'..'f' }

    private const val HEX = "0123456789abcdef"
    private const val LENGTH = 64
}
