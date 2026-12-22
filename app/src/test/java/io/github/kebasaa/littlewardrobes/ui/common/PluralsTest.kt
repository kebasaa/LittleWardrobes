package io.github.kebasaa.littlewardrobes.ui.common

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Counts go through `plurals`, so that one and several can read differently (GEN-09). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class PluralsTest {
    private val resources = ApplicationProvider.getApplicationContext<Context>().resources

    private fun ofTotal(id: Int, done: Int, total: Int): String = resources.getQuantityString(id, total, done, total)

    @Test
    fun theProgressOfASyncFollowsTheTotal() {
        assertEquals("0 of 1 photo or video", ofTotal(R.plurals.sync_progress_media, 0, 1))
        assertEquals("12 of 40 photos and videos", ofTotal(R.plurals.sync_progress_media, 12, 40))
        assertEquals("1 of 1 change received", ofTotal(R.plurals.sync_progress_changes_of, 1, 1))
        assertEquals("120 of 300 changes received", ofTotal(R.plurals.sync_progress_changes_of, 120, 300))
        assertEquals("30 of 80 changes sent", ofTotal(R.plurals.sync_progress_sending_of, 30, 80))
    }

    @Test
    fun theWardrobeCountsPieces() {
        assertEquals("1 still needed", resources.getQuantityString(R.plurals.inventory_still_needed, 1, 1))
        assertEquals("1 to get", resources.getQuantityString(R.plurals.inventory_to_get, 1, 1))
        assertEquals("4 to get", resources.getQuantityString(R.plurals.inventory_to_get, 4, 4))
        assertEquals(
            "Everything still needed: 1 piece",
            resources.getQuantityString(R.plurals.inventory_needed_button, 1, 1),
        )
        assertEquals(
            "Everything still needed: 4 pieces",
            resources.getQuantityString(R.plurals.inventory_needed_button, 4, 4),
        )
        assertEquals("2 of 3 selected", ofTotal(R.plurals.transfer_selected_of, 2, 3))
    }
}
