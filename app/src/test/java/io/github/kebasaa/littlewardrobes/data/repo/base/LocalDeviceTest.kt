package io.github.kebasaa.littlewardrobes.data.repo.base

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.domain.hlc.FakeWallClock
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LocalDeviceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val wall = FakeWallClock(1_000_000)

    private fun folder(name: String) = File(context.cacheDir, name).apply { mkdirs() }

    @Test
    fun theIdStaysAfterARestart() {
        val id = LocalDevice(folder("phone")).id()

        assertTrue(Hlc.isValidDeviceId(id))
        assertEquals(id, LocalDevice(folder("phone")).id())
    }

    @Test
    fun twoPhonesHaveDifferentIds() {
        assertNotEquals(LocalDevice(folder("one")).id(), LocalDevice(folder("two")).id())
    }

    @Test
    fun theClockGoesOnAfterARestart() {
        val before = LocalDevice(folder("phone"), wall).clock.next()
        wall.now -= 500_000
        val device = LocalDevice(folder("phone"), wall)
        val after = device.clock.next()

        assertTrue("$after after $before", after > before)
        assertEquals(before.deviceId, after.deviceId)
        assertEquals(device.id(), after.deviceId)
    }

    /** The whole identity is in the folder that Android never copies to another phone. */
    @Test
    fun everythingIsKeptOutOfBackups() {
        val device = LocalDevice.create(context)
        val id = device.id()
        device.clock.next()
        val files = context.noBackupFilesDir.listFiles().orEmpty().filter { id in it.readText() }
        assertEquals(1, files.size)

        // A restored app has everything but that folder.
        files.forEach { it.delete() }
        assertNotEquals(id, LocalDevice.create(context).id())
    }

    @Test
    fun anUnreadableFileGivesANewDevice() {
        val id = LocalDevice(folder("phone")).id()
        folder("phone").listFiles().orEmpty().forEach { it.writeText("not json") }

        val newId = LocalDevice(folder("phone")).id()
        assertNotEquals(id, newId)
        assertEquals(newId, LocalDevice(folder("phone")).id())
    }
}
