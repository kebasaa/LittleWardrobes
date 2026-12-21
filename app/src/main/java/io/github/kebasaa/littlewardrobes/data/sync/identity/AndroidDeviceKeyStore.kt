package io.github.kebasaa.littlewardrobes.data.sync.identity

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import javax.security.auth.x500.X500Principal

/**
 * The device key in the Android Keystore (work_plan.md B1, B8 "Identity"): an EC P-256 key pair
 * whose private key never leaves the Keystore, with the self-signed certificate that the Keystore
 * makes for it. Keystore keys are never part of a backup or a transfer to a new phone.
 *
 * The key may sign with any digest, and with none: TLS (Conscrypt) signs the handshake with
 * `NONEwithECDSA` on some versions. It needs no screen lock, so a sync in the background works.
 */
class AndroidDeviceKeyStore(private val alias: String = ALIAS) : DeviceKeyStore {

    override fun load(): DeviceKey? {
        val store = keyStore()
        val privateKey = store.getKey(alias, null) as? PrivateKey ?: return null
        val certificate = store.getCertificate(alias) as? X509Certificate ?: return null
        return DeviceKey(privateKey, certificate)
    }

    override fun create(): DeviceKey {
        delete()
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
            .setAlgorithmParameterSpec(ECGenParameterSpec(CURVE))
            .setDigests(
                KeyProperties.DIGEST_NONE,
                KeyProperties.DIGEST_SHA256,
                KeyProperties.DIGEST_SHA384,
                KeyProperties.DIGEST_SHA512,
            )
            .setCertificateSubject(X500Principal(SelfSignedCertificate.SUBJECT))
            .setCertificateSerialNumber(BigInteger(SERIAL_BITS, SecureRandom()).add(BigInteger.ONE))
            .build()
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, PROVIDER)
        generator.initialize(spec)
        generator.generateKeyPair()
        return load() ?: throw IllegalStateException("The Android Keystore did not keep the new key")
    }

    override fun delete() {
        val store = keyStore()
        if (store.containsAlias(alias)) store.deleteEntry(alias)
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    companion object {
        /** The name of the Keystore entry; the app has no other. */
        const val ALIAS = "littlewardrobes_device"
        private const val PROVIDER = "AndroidKeyStore"
        private const val CURVE = "secp256r1"
        private const val SERIAL_BITS = 63
    }
}
