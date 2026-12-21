package io.github.kebasaa.littlewardrobes.data.sync.identity

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec

/**
 * Makes an EC P-256 key pair with a self-signed X.509 certificate in software, for
 * [SoftwareDeviceKeyStore] and for tests. On a phone the Android Keystore makes both
 * ([AndroidDeviceKeyStore]); the JDK and Android have no public API for a certificate, so this
 * writes its DER form itself (RFC 5280): version 3, a random serial number, ECDSA with SHA-256,
 * the same name as issuer and subject, valid from 2000 to 2049, no extensions. Nobody checks the
 * dates or the name: other phones pin the certificate's fingerprint.
 */
object SelfSignedCertificate {
    /** The name in the certificates of all devices: nothing about the user. */
    const val SUBJECT = "CN=Little Wardrobes"

    /** A new key pair and its certificate. */
    fun generate(random: SecureRandom = SecureRandom()): DeviceKey {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"), random)
        val pair = generator.generateKeyPair()
        return DeviceKey(pair.private, certificate(pair, random))
    }

    private fun certificate(pair: KeyPair, random: SecureRandom): X509Certificate {
        val serial = BigInteger(SERIAL_BITS, random).add(BigInteger.ONE)
        val toBeSigned = sequence(
            tagged(0xA0, integer(BigInteger.valueOf(2))), // version 3
            integer(serial),
            ECDSA_WITH_SHA256,
            NAME,
            sequence(utcTime(NOT_BEFORE), utcTime(NOT_AFTER)),
            NAME,
            pair.public.encoded, // SubjectPublicKeyInfo, already DER
        )
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(pair.private, random)
        signer.update(toBeSigned)
        val signature = signer.sign() // DER: SEQUENCE { r, s }
        val der = sequence(toBeSigned, ECDSA_WITH_SHA256, tagged(BIT_STRING, byteArrayOf(0) + signature))
        return CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(der)) as X509Certificate
    }

    private fun sequence(vararg parts: ByteArray): ByteArray = tagged(SEQUENCE, concat(parts))

    private fun integer(value: BigInteger): ByteArray = tagged(INTEGER, value.toByteArray())

    private fun utcTime(text: String): ByteArray = tagged(UTC_TIME, text.toByteArray(Charsets.US_ASCII))

    private fun concat(parts: Array<out ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        parts.forEach { out.write(it) }
        return out.toByteArray()
    }

    /** One DER element: tag, length (short or long form), content. */
    private fun tagged(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val length = content.size
        when {
            length < 0x80 -> out.write(length)
            length < 0x100 -> {
                out.write(0x81)
                out.write(length)
            }
            else -> {
                out.write(0x82)
                out.write(length ushr 8)
                out.write(length and 0xff)
            }
        }
        out.write(content)
        return out.toByteArray()
    }

    private const val SEQUENCE = 0x30
    private const val SET = 0x31
    private const val INTEGER = 0x02
    private const val BIT_STRING = 0x03
    private const val UTF8_STRING = 0x0C
    private const val UTC_TIME = 0x17
    private const val SERIAL_BITS = 63
    private const val NOT_BEFORE = "000101000000Z"
    private const val NOT_AFTER = "491231235959Z"

    /** AlgorithmIdentifier ecdsa-with-SHA256 (1.2.840.10045.4.3.2), without parameters. */
    private val ECDSA_WITH_SHA256: ByteArray =
        sequence(byteArrayOf(0x06, 0x08, 0x2A, 0x86.toByte(), 0x48, 0xCE.toByte(), 0x3D, 0x04, 0x03, 0x02))

    /** Name with one common name (2.5.4.3), the text of [SUBJECT]. */
    private val NAME: ByteArray = sequence(
        tagged(
            SET,
            sequence(
                byteArrayOf(0x06, 0x03, 0x55, 0x04, 0x03),
                tagged(UTF8_STRING, SUBJECT.removePrefix("CN=").toByteArray(Charsets.UTF_8)),
            ),
        ),
    )
}
