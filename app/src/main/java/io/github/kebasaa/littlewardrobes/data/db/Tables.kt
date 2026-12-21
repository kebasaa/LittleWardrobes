package io.github.kebasaa.littlewardrobes.data.db

/**
 * The table names (work_plan.md B3). They are stored in `MediaLink.ownerTable` and
 * `ChangeLog.tableName`, sent to other phones and used in exports: never rename one.
 */
object Tables {
    const val HOUSEHOLD = "Household"
    const val DEVICE = "Device"
    const val CHILD = "Child"
    const val PREGNANCY = "Pregnancy"
    const val PREGNANCY_ENTRY = "PregnancyEntry"
    const val PREGNANCY_BABY_VALUES = "PregnancyBabyValues"
    const val INVENTORY_CATEGORY = "InventoryCategory"
    const val INVENTORY_ITEM = "InventoryItem"
    const val INVENTORY_LINE = "InventoryLine"
    const val INVENTORY_TRANSFER = "InventoryTransfer"
    const val MEASUREMENT = "Measurement"
    const val CLOTHING_SIZE_RECORD = "ClothingSizeRecord"
    const val SIZE_OVERRIDE = "SizeOverride"
    const val SHOE_SIZE_RECORD = "ShoeSizeRecord"
    const val MILESTONE_DEFINITION = "MilestoneDefinition"
    const val MILESTONE_RECORD = "MilestoneRecord"
    const val TIMELINE_EVENT = "TimelineEvent"
    const val MEDIA_ASSET = "MediaAsset"
    const val MEDIA_LINK = "MediaLink"

    // Only on this phone, without SyncMeta.
    const val CHANGE_LOG = "ChangeLog"
    const val SYNC_PEER = "SyncPeer"
    const val SYNC_CONFLICT = "SyncConflict"
    const val PHOTO_REMINDER = "PhotoReminder"
}
