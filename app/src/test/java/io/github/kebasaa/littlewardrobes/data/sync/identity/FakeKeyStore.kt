package io.github.kebasaa.littlewardrobes.data.sync.identity

import java.security.KeyStoreException
import java.security.ProviderException

/**
 * Stands in for the Android Keystore, which Robolectric does not have: keeps the key in memory,
 * with test certificates from [SelfSignedCertificate]. It can lose its key ([key] = null, as after
 * a restore) or fail ([failing], [broken]).
 */
class FakeKeyStore : DeviceKeyStore {
    var key: DeviceKey? = null

    /** Every call throws, as a Keystore that is busy for a moment. */
    var failing = false

    /** Cannot make keys at all, as a phone with a broken Keystore. */
    var broken = false

    var created = 0
        private set

    override fun load(): DeviceKey? {
        if (failing) throw KeyStoreException("Keystore not available")
        return key
    }

    override fun create(): DeviceKey {
        if (failing) throw KeyStoreException("Keystore not available")
        if (broken) throw ProviderException("Keystore broken")
        created++
        return SelfSignedCertificate.generate().also { key = it }
    }

    override fun delete() {
        if (failing) throw KeyStoreException("Keystore not available")
        key = null
    }
}
