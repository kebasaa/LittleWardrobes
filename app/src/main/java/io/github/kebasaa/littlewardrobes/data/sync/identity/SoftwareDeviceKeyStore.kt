package io.github.kebasaa.littlewardrobes.data.sync.identity

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The device key as a file in `noBackupFilesDir`, for where the Android Keystore does not exist
 * (Robolectric) or fails on a phone ([DeviceIdentity] decides). Like the Keystore, that folder is
 * never part of a backup or a transfer; unlike it, the key is readable by the app.
 */
class SoftwareDeviceKeyStore(directory: File) : DeviceKeyStore {
    private val file = File(directory, FILE)

    override fun load(): DeviceKey? {
        val stored = try {
            Json.decodeFromString<Stored>(file.readText())
        } catch (e: IOException) {
            return null
        } catch (e: SerializationException) {
            return null
        } catch (e: IllegalArgumentException) {
            return null
        }
        return try {
            val decoder = Base64.getDecoder()
            val privateKey = KeyFactory.getInstance("EC")
                .generatePrivate(PKCS8EncodedKeySpec(decoder.decode(stored.privateKey)))
            val certificate = CertificateFactory.getInstance("X.509")
                .generateCertificate(ByteArrayInputStream(decoder.decode(stored.certificate))) as X509Certificate
            DeviceKey(privateKey, certificate)
        } catch (e: GeneralSecurityException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    override fun create(): DeviceKey {
        val key = SelfSignedCertificate.generate()
        val encoder = Base64.getEncoder()
        val stored = Stored(
            privateKey = encoder.encodeToString(key.privateKey.encoded),
            certificate = encoder.encodeToString(key.certificate.encoded),
        )
        IdentityFiles.write(file, Json.encodeToString(stored))
        return key
    }

    override fun delete() {
        file.delete()
    }

    @Serializable
    private data class Stored(
        /** PKCS#8, Base64. */
        val privateKey: String,
        /** X.509 DER, Base64. */
        val certificate: String,
    )

    companion object {
        const val FILE = "device_key.json"
    }
}
