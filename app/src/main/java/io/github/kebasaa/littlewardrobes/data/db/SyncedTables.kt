package io.github.kebasaa.littlewardrobes.data.db

import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedTable

/** The synced tables of [db], for `SyncedWriter` and the merge engine (AppContainer.tables). */
class SyncedTables(db: AppDatabase) {
    val households = SyncedTable(Tables.HOUSEHOLD, db.householdDao(), HouseholdEntity.serializer())
    val devices = SyncedTable(Tables.DEVICE, db.deviceDao(), DeviceEntity.serializer())
    val children = SyncedTable(Tables.CHILD, db.childDao(), ChildEntity.serializer())
    val pregnancies = SyncedTable(Tables.PREGNANCY, db.pregnancyDao(), PregnancyEntity.serializer())
    val pregnancyEntries =
        SyncedTable(Tables.PREGNANCY_ENTRY, db.pregnancyEntryDao(), PregnancyEntryEntity.serializer())
    val pregnancyBabyValues =
        SyncedTable(Tables.PREGNANCY_BABY_VALUES, db.pregnancyBabyValuesDao(), PregnancyBabyValuesEntity.serializer())
    val inventoryCategories =
        SyncedTable(Tables.INVENTORY_CATEGORY, db.inventoryCategoryDao(), InventoryCategoryEntity.serializer())
    val inventoryItems = SyncedTable(Tables.INVENTORY_ITEM, db.inventoryItemDao(), InventoryItemEntity.serializer())
    val inventoryLines = SyncedTable(Tables.INVENTORY_LINE, db.inventoryLineDao(), InventoryLineEntity.serializer())
    val inventoryTransfers =
        SyncedTable(Tables.INVENTORY_TRANSFER, db.inventoryTransferDao(), InventoryTransferEntity.serializer())
    val measurements = SyncedTable(Tables.MEASUREMENT, db.measurementDao(), MeasurementEntity.serializer())
    val clothingSizeRecords =
        SyncedTable(Tables.CLOTHING_SIZE_RECORD, db.clothingSizeRecordDao(), ClothingSizeRecordEntity.serializer())
    val sizeOverrides = SyncedTable(Tables.SIZE_OVERRIDE, db.sizeOverrideDao(), SizeOverrideEntity.serializer())
    val shoeSizeRecords =
        SyncedTable(Tables.SHOE_SIZE_RECORD, db.shoeSizeRecordDao(), ShoeSizeRecordEntity.serializer())
    val milestoneDefinitions =
        SyncedTable(Tables.MILESTONE_DEFINITION, db.milestoneDefinitionDao(), MilestoneDefinitionEntity.serializer())
    val milestoneRecords =
        SyncedTable(Tables.MILESTONE_RECORD, db.milestoneRecordDao(), MilestoneRecordEntity.serializer())
    val timelineEvents = SyncedTable(Tables.TIMELINE_EVENT, db.timelineEventDao(), TimelineEventEntity.serializer())
    val mediaAssets = SyncedTable(Tables.MEDIA_ASSET, db.mediaAssetDao(), MediaAssetEntity.serializer())
    val mediaLinks = SyncedTable(Tables.MEDIA_LINK, db.mediaLinkDao(), MediaLinkEntity.serializer())

    /** All of them, each after the tables it refers to. */
    val all: List<SyncedTable<*>> = listOf(
        households,
        devices,
        mediaAssets,
        pregnancies,
        children,
        pregnancyEntries,
        pregnancyBabyValues,
        inventoryCategories,
        inventoryItems,
        inventoryLines,
        inventoryTransfers,
        measurements,
        clothingSizeRecords,
        sizeOverrides,
        shoeSizeRecords,
        milestoneDefinitions,
        milestoneRecords,
        timelineEvents,
        mediaLinks,
    )
}
