package io.github.kebasaa.littlewardrobes.data.sync.identity

/**
 * Keeps this device's one [DeviceKey]. On a phone: [AndroidDeviceKeyStore]. Where the Android
 * Keystore does not exist (Robolectric) or fails: [SoftwareDeviceKeyStore].
 *
 * Only [DeviceIdentity] calls these; everything else asks it for the key.
 */
interface DeviceKeyStore {
    /** The stored key, or null if there is none (a new install, or one restored from a backup). */
    fun load(): DeviceKey?

    /** Makes a new key, in place of any stored one, and returns it. */
    fun create(): DeviceKey

    /** Removes the stored key, if any. */
    fun delete()
}
