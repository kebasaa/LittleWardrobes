package io.github.kebasaa.littlewardrobes.data.sync.identity

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.repo.base.LocalDevice
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** work_plan.md B8 "Identity"; WP-9.1. */
@RunWith(RobolectricTestRunner::class)
class DeviceIdentityTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val keyStore = FakeKeyStore()

    /** `noBackupFilesDir` of the phone. */
    private val noBackup: File by lazy { temporary.newFolder("no_backup") }

    private fun identity(keyStore: DeviceKeyStore? = this.keyStore, folder: File = noBackup) =
        DeviceIdentity(folder, keyStore, SoftwareDeviceKeyStore(folder))

    @Test
    fun theDeviceIdIsTheFingerprintOfTheKeystoreCertificate() {
        val identity = identity()
        val id = identity.deviceId()

        assertEquals(keyStore.key!!.fingerprint, id)
        assertEquals(Fingerprints.of(identity.key().certificate.encoded), id)
        assertTrue(Fingerprints.isFingerprint(id))
        assertTrue(Hlc.isValidDeviceId(id))
        assertNull(identity.replacedDeviceId())
        assertSame(keyStore.key, identity.key())
    }

    @Test
    fun theIdStaysAfterARestart() {
        val id = identity().deviceId()

        val restarted = identity()
        assertEquals(id, restarted.deviceId())
        assertEquals(id, restarted.key().fingerprint)
        assertEquals(1, keyStore.created)
        assertNull(restarted.replacedDeviceId())
    }

    @Test
    fun twoPhonesHaveDifferentIds() {
        val other = identity(FakeKeyStore(), temporary.newFolder("other"))

        assertNotEquals(identity().deviceId(), other.deviceId())
    }

    /**
     * A Google backup or a transfer to a new phone brings the database but not the Keystore key.
     * Here even the own-device record came along (a backup tool that copies every folder): the
     * key is missing, so the app is a new device and never uses the old ID again.
     */
    @Test
    fun aRestoredInstallWithoutItsKeyIsANewDevice() {
        val oldId = identity().deviceId()
        val restoredKeyStore = FakeKeyStore()

        val restored = identity(restoredKeyStore)
        val newId = restored.deviceId()

        assertNotEquals(oldId, newId)
        assertEquals(restoredKeyStore.key!!.fingerprint, newId)
        assertEquals(oldId, restored.replacedDeviceId())

        val restarted = identity(restoredKeyStore)
        assertEquals(newId, restarted.deviceId())
        assertEquals(newId, restarted.key().fingerprint)
    }

    /** The usual restore: `noBackupFilesDir` is empty too. */
    @Test
    fun aRestoredInstallWithoutTheRecordIsANewDevice() {
        val oldId = identity().deviceId()
        noBackup.listFiles().orEmpty().forEach { it.delete() }
        val restoredKeyStore = FakeKeyStore()

        val restored = identity(restoredKeyStore)
        val newId = restored.deviceId()

        assertNotEquals(oldId, newId)
        assertEquals(restoredKeyStore.key!!.fingerprint, newId)
        // Nothing says here what it was before: the Household screen sees it in the list of phones.
        assertNull(restored.replacedDeviceId())
    }

    /** A record that is gone or damaged while the key stays: the key is not used again either. */
    @Test
    fun aKeyWithoutItsRecordIsReplaced() {
        val oldKey = identity().key()
        File(noBackup, DeviceIdentity.FILE).writeText("not json")

        val identity = identity()

        assertNotEquals(oldKey.fingerprint, identity.deviceId())
        assertNotSame(oldKey, keyStore.key)
        assertEquals(2, keyStore.created)
        assertNull("The old ID was not readable", identity.replacedDeviceId())
    }

    @Test
    fun anotherKeyUnderTheAliasIsANewDevice() {
        val oldId = identity().deviceId()
        keyStore.key = SelfSignedCertificate.generate()

        val identity = identity()

        assertNotEquals(oldId, identity.deviceId())
        assertEquals(keyStore.key!!.fingerprint, identity.deviceId())
        assertEquals(oldId, identity.replacedDeviceId())
    }

    /** The new ID is the one in every change made afterwards. */
    @Test
    fun aRestoredInstallWritesItsChangesAsTheNewDevice() {
        val oldId = identity().deviceId()
        val restored = identity(FakeKeyStore())

        val device = LocalDevice(temporary.newFolder("clock"), identity = restored::deviceId)
        val change = device.clock.next()

        assertEquals(restored.deviceId(), device.id())
        assertEquals(restored.deviceId(), change.deviceId)
        assertNotEquals(oldId, change.deviceId)
    }

    @Test
    fun withoutAKeystoreTheKeyIsKeptInSoftware() {
        val identity = identity(keyStore = null)
        val id = identity.deviceId()

        assertTrue(File(noBackup, SoftwareDeviceKeyStore.FILE).exists())
        assertEquals(id, identity.key().fingerprint)
        assertEquals(id, identity(keyStore = null).deviceId())
    }

    @Test
    fun aBrokenKeystoreFallsBackToSoftware() {
        keyStore.broken = true
        val id = identity().deviceId()

        assertNull(keyStore.key)
        assertEquals(id, SoftwareDeviceKeyStore(noBackup).load()!!.fingerprint)

        // The record says where the key is: a Keystore that works again later changes nothing.
        keyStore.broken = false
        assertEquals(id, identity().deviceId())
        assertEquals(0, keyStore.created)
    }

    /** A Keystore that fails for a moment keeps the ID; only the key waits. */
    @Test
    fun aKeystoreFailingForAMomentKeepsTheId() {
        val id = identity().deviceId()
        keyStore.failing = true

        val identity = identity()
        assertEquals(id, identity.deviceId())
        assertThrows(IOException::class.java) { identity.key() }

        keyStore.failing = false
        assertEquals(id, identity.key().fingerprint)
        assertEquals(1, keyStore.created)
    }

    @Test
    fun theSoftwareKeyIsStoredAndReadBack() {
        val store = SoftwareDeviceKeyStore(noBackup)
        assertNull(store.load())

        val key = store.create()
        val read = store.load()!!

        assertEquals(key.fingerprint, read.fingerprint)
        assertEquals(key.privateKey.encoded.toList(), read.privateKey.encoded.toList())
        store.delete()
        assertNull(store.load())
    }

    @Test
    fun theCertificateIsSelfSigned() {
        val key = SelfSignedCertificate.generate()
        val certificate = key.certificate

        certificate.verify(certificate.publicKey)
        assertEquals(certificate.subjectX500Principal, certificate.issuerX500Principal)
        assertEquals(3, certificate.version)
        assertEquals("EC", certificate.publicKey.algorithm)
        assertEquals("EC", key.privateKey.algorithm)
        assertNotEquals(key.fingerprint, SelfSignedCertificate.generate().fingerprint)
    }

    /** Robolectric has no Android Keystore: the app's own identity then lives in software. */
    @Test
    fun theAppIdentityWorksWithoutTheAndroidKeystore() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val identity = DeviceIdentity.create(context)
        val device = LocalDevice.create(context, identity)

        assertEquals(identity.deviceId(), device.id())
        assertEquals(identity.deviceId(), device.clock.next().deviceId)
        assertEquals(identity.deviceId(), identity.key().fingerprint)
        assertEquals(identity.deviceId(), DeviceIdentity.create(context).deviceId())
    }
}
