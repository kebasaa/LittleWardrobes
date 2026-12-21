package io.github.kebasaa.littlewardrobes.reference.sizes

/**
 * A size an inventory line can be in: a clothing size ([SizeSlot]) or a shoe size (`ShoeSize`). The database
 * stores only the [key]; the keys of the two never look alike (`eu68`, `shoe_eu24`).
 */
interface InventorySize {
    val key: String
}

/** All sizes of one kind, smallest first: [SizeSlots] for clothing, `ShoeSizes` for shoes. */
interface SizeScale {
    val all: List<InventorySize>

    /** Null for a key of the other kind, or of a newer version of the app. */
    operator fun get(key: String): InventorySize?

    operator fun contains(key: String): Boolean

    /** The position of [key] in [all], to compare sizes. Throws for an unknown key. */
    fun indexOf(key: String): Int
}
