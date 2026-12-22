package io.github.kebasaa.littlewardrobes.data.sync.identity

import android.content.Context
import java.io.File
import java.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * This installation's identity in the household (work_plan.md B8 "Identity"): its [DeviceKey]
 * and the device ID, which is the fingerprint of the key's certificate.
 *
 * The ID that this installation uses is written to a file in `noBackupFilesDir` (the own-device
 * record). On the first use after each start it is checked against the key:
 * - the key is there and has that fingerprint: the device goes on as before;
 * - there is no record, or no key, or another one: a **new** device, with a new key and a new ID.
 *   That is a new install, or one restored from a Google backup or a transfer to a new phone,
 *   which bring the database but never the Keystore key (nor that folder); or a key that the
 *   Keystore lost. The old ID is never used again: the old phone may still use it, and the
 *   other phones would take the two for one and miss changes. The new device must be paired with the
 *   household again; `HouseholdViewModel` says so. The old ID is [replacedDeviceId] only if the record
 *   came along, which a backup or a transfer by Android does not do.
 *
 * The key is kept in [keyStore] (the Android Keystore). If that does not exist (Robolectric) or
 * fails to make one, in [softwareStore]; the record says which. If the stored key cannot be read
 * for a moment, the recorded ID is still used and [key] fails until it can.
 *
 * Nothing is read before the first use. Thread-safe. One per app (AppContainer.deviceIdentity).
 */
class DeviceIdentity(
    directory: File,
    private val keyStore: DeviceKeyStore?,
    private val softwareStore: DeviceKeyStore,
) {
    private val file = File(directory, FILE)
    private var cached: Loaded? = null

    /** This device's ID: the fingerprint of its certificate, 64 lower-case hex digits. */
    fun deviceId(): String = loaded().record.deviceId

    /** The ID this installation had before it became a new device, or null. */
    fun replacedDeviceId(): String? = loaded().record.replacedDeviceId

    /**
     * The key and certificate for TLS. Throws [IOException] if the key store cannot give it now
     * (try again later); never makes a new one while the app runs, since the ID stays.
     */
    @Synchronized
    fun key(): DeviceKey {
        val current = loaded()
        current.key?.let { return it }
        val store = storeNamed(current.record.store)
            ?: throw IOException("The device key store is not available")
        val key = try {
            store.load()
        } catch (e: Exception) {
            throw IOException("The device key cannot be read", e)
        }
        if (key == null || key.fingerprint != current.record.deviceId) {
            throw IOException("The device key is missing; a new device is made at the next start")
        }
        cached = current.copy(key = key)
        return key
    }

    @Synchronized
    private fun loaded(): Loaded = cached ?: load().also { cached = it }

    private fun load(): Loaded {
        val record = readRecord()
        if (record != null) {
            val store = storeNamed(record.store)
            if (store != null) {
                val key = try {
                    store.load()
                } catch (e: Exception) {
                    // The key store fails for now: keep the ID, the key comes later (see key()).
                    return Loaded(record, key = null)
                }
                if (key != null && key.fingerprint == record.deviceId) return Loaded(record, key)
            }
        }
        return replace(record?.deviceId)
    }

    /** A new key and ID; [oldId] is never used again. */
    private fun replace(oldId: String?): Loaded {
        keyStore?.let { quietly { it.delete() } }
        quietly { softwareStore.delete() }
        val fromKeyStore = keyStore?.let { quietly { it.create() } }
        val (storeName, key) = if (fromKeyStore != null) {
            KEY_STORE to fromKeyStore
        } else {
            SOFTWARE to softwareStore.create()
        }
        val record = Record(deviceId = key.fingerprint, store = storeName, replacedDeviceId = oldId)
        IdentityFiles.write(file, Json.encodeToString(record))
        return Loaded(record, key)
    }

    private fun storeNamed(name: String): DeviceKeyStore? = when (name) {
        KEY_STORE -> keyStore
        SOFTWARE -> softwareStore
        else -> null
    }

    /** Null on a new install. An unreadable record counts as none: a new device is always safe. */
    private fun readRecord(): Record? = try {
        Json.decodeFromString<Record>(file.readText()).takeIf { Fingerprints.isFingerprint(it.deviceId) }
    } catch (e: IOException) {
        null
    } catch (e: SerializationException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    /** The Android Keystore fails in many ways (also with runtime exceptions): any of them means "not now". */
    private inline fun <T> quietly(block: () -> T): T? = try {
        block()
    } catch (e: Exception) {
        null
    }

    private data class Loaded(val record: Record, val key: DeviceKey?)

    /** The own-device record. */
    @Serializable
    private data class Record(
        val deviceId: String,
        /** Where the key is: [KEY_STORE] or [SOFTWARE]. */
        val store: String,
        val replacedDeviceId: String? = null,
    )

    companion object {
        const val FILE = "device_identity.json"
        private const val KEY_STORE = "androidKeyStore"
        private const val SOFTWARE = "software"

        /** The app's identity: the key in the Android Keystore, the record in `noBackupFilesDir`. */
        fun create(context: Context): DeviceIdentity = DeviceIdentity(
            directory = context.noBackupFilesDir,
            keyStore = AndroidDeviceKeyStore(),
            softwareStore = SoftwareDeviceKeyStore(context.noBackupFilesDir),
        )
    }
}
