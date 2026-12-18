package io.github.kebasaa.littlewardrobes.domain.ids

import org.junit.Assert.assertEquals
import org.junit.Test

class FixedIdsTest {
    /**
     * Known values, computed outside the app (MD5 in Node.js). If this fails, the IDs no longer
     * match the rows on other phones and in exports: undo the change, do not edit the values.
     */
    @Test
    fun theIdsNeverChange() {
        assertEquals(
            "9b084c35-e25a-36c1-b476-872503fddbe4",
            FixedIds.inventoryCategory("child-1", "bodysuits"),
        )
        assertEquals(
            "1dc8122e-bac6-393e-9d60-1d3b9a5b8f09",
            FixedIds.inventoryItem("child-1", "bodysuits"),
        )
        assertEquals(
            "918f37cb-1a51-382c-902d-6e70dc9f99b0",
            FixedIds.inventoryLine("item-1", "eu68", "SUMMER"),
        )
        assertEquals(
            "858029a9-25c1-30e9-8a42-04b220541f06",
            FixedIds.inventoryLine("item-1", null, null),
        )
        assertEquals(
            "2d4cc2b9-9858-32c5-abc9-2844ce9f28c0",
            FixedIds.pregnancyBabyValues("entry-1", 1),
        )
        assertEquals(
            "ea3ee887-637a-37e6-8f74-288b29f32312",
            FixedIds.expectedBaby("pregnancy-1", 2),
        )
        assertEquals(
            "6500f5d7-534c-3c89-b443-17a800e4777f",
            FixedIds.milestoneRecord("child-1", "builtin:gross.walk_alone"),
        )
        // The SHA-256 of an empty file.
        assertEquals(
            "d5470bce-0390-3076-a543-00624de86b9c",
            FixedIds.mediaAsset("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"),
        )
    }

    @Test
    fun differentContentGivesDifferentIds() {
        val ids = listOf(
            FixedIds.inventoryLine("i", "eu68", "SUMMER"),
            FixedIds.inventoryLine("i", "eu68", "WINTER"),
            FixedIds.inventoryLine("i", "eu74", "SUMMER"),
            FixedIds.inventoryLine("j", "eu68", "SUMMER"),
            FixedIds.inventoryLine("i", null, "SUMMER"),
            FixedIds.inventoryLine("i", "", "SUMMER"),
            FixedIds.inventoryLine("i", "SUMMER", null),
            FixedIds.inventoryCategory("ab", "c"),
            FixedIds.inventoryCategory("a", "bc"),
            FixedIds.inventoryItem("a", "bc"),
        )
        assertEquals(ids.size, ids.toSet().size)
    }
}
