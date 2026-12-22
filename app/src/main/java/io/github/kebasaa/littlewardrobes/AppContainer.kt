package io.github.kebasaa.littlewardrobes

import android.content.Context
import androidx.work.WorkManager
import coil3.ImageLoader
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportRunner
import io.github.kebasaa.littlewardrobes.data.backup.restore.ImportRunner
import io.github.kebasaa.littlewardrobes.data.backup.system.GoogleBackupStore
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.DatabaseSyncStore
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.media.MediaFiles
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import io.github.kebasaa.littlewardrobes.data.merge.ChangeSource
import io.github.kebasaa.littlewardrobes.data.merge.DeletionQuestionRepository
import io.github.kebasaa.littlewardrobes.data.merge.MergeRepository
import io.github.kebasaa.littlewardrobes.data.repo.CatalogueRepository
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.ClothingSizeRepository
import io.github.kebasaa.littlewardrobes.data.repo.CurrentProfileStore
import io.github.kebasaa.littlewardrobes.data.repo.ErasureRepository
import io.github.kebasaa.littlewardrobes.data.repo.HandDownAnswerStore
import io.github.kebasaa.littlewardrobes.data.repo.HandDownRepository
import io.github.kebasaa.littlewardrobes.data.repo.InventoryRepository
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementRepository
import io.github.kebasaa.littlewardrobes.data.repo.MilestoneRepository
import io.github.kebasaa.littlewardrobes.data.repo.OutgrownAnswerStore
import io.github.kebasaa.littlewardrobes.data.repo.PhotoReminderRepository
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.data.repo.ProfilePictureRepository
import io.github.kebasaa.littlewardrobes.data.repo.ProfileRepository
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeRepository
import io.github.kebasaa.littlewardrobes.data.repo.SizeReminderRepository
import io.github.kebasaa.littlewardrobes.data.repo.SizeReminderStore
import io.github.kebasaa.littlewardrobes.data.repo.SizeRepository
import io.github.kebasaa.littlewardrobes.data.repo.TimelineEventRepository
import io.github.kebasaa.littlewardrobes.data.repo.TimelineRepository
import io.github.kebasaa.littlewardrobes.data.repo.TransferRepository
import io.github.kebasaa.littlewardrobes.data.repo.base.LocalDevice
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.data.sync.discovery.HouseholdDiscovery
import io.github.kebasaa.littlewardrobes.data.sync.access.Access
import io.github.kebasaa.littlewardrobes.data.sync.identity.DeviceIdentity
import io.github.kebasaa.littlewardrobes.data.sync.pairing.DeviceNames
import io.github.kebasaa.littlewardrobes.data.sync.pairing.Pairing
import io.github.kebasaa.littlewardrobes.data.sync.pairing.WifiAddresses
import io.github.kebasaa.littlewardrobes.data.sync.peers.PeerRepository
import io.github.kebasaa.littlewardrobes.data.sync.protocol.DiscoveryNetwork
import io.github.kebasaa.littlewardrobes.data.sync.protocol.HouseholdSync
import io.github.kebasaa.littlewardrobes.data.sync.protocol.MediaArrivals
import io.github.kebasaa.littlewardrobes.data.sync.protocol.SyncConflicts
import io.github.kebasaa.littlewardrobes.data.sync.protocol.SyncSettings
import io.github.kebasaa.littlewardrobes.data.sync.protocol.SyncData
import io.github.kebasaa.littlewardrobes.data.sync.transport.TlsTransport
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.notifications.PhotoReminderWorker
import io.github.kebasaa.littlewardrobes.domain.pregnancy.FetalGrowthReference
import io.github.kebasaa.littlewardrobes.domain.pregnancy.WeekCount
import io.github.kebasaa.littlewardrobes.reference.fetal.FetalGrowthLoader
import io.github.kebasaa.littlewardrobes.reference.growth.GrowthReferenceLoader
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryCatalogue
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryCatalogueLoader
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneCatalogue
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneCatalogueLoader
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.common.media.createMediaImageLoader
import io.github.kebasaa.littlewardrobes.ui.pregnancy.birth.BirthReminderStore
import io.github.kebasaa.littlewardrobes.ui.settings.appearance.AppearanceStore
import io.github.kebasaa.littlewardrobes.ui.settings.pregnancies.WeekCountStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/**
 * Manual dependency injection (work_plan.md B1): the app-wide objects, created once by
 * [LittleWardrobesApp]. Extension point (B2): one line per feature, e.g. WP-1.4 adds
 * the child repository. ViewModels get what they need from here through
 * their factory (see AppearanceViewModel.Factory).
 */
class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext

    /** This device's key and certificate for sync; its fingerprint is the device ID. Never backed up. */
    val deviceIdentity: DeviceIdentity by lazy { DeviceIdentity.create(appContext) }

    /** This device's ID and clock for synced changes (SyncedWriter). Never backed up. */
    val localDevice: LocalDevice by lazy { LocalDevice.create(appContext, deviceIdentity) }

    /** The database, for the queries of its DAOs. Changes to synced rows go through [writer]. */
    val database: AppDatabase by lazy { AppDatabase.create(appContext) }

    /** The synced tables, as [writer] takes them. */
    val tables: SyncedTables by lazy { SyncedTables(database) }

    /** Makes every change to a synced row. */
    val writer: SyncedWriter by lazy {
        SyncedWriter(DatabaseSyncStore(database, localDevice.clock), localDevice.clock)
    }

    /** The child profiles. */
    val children: ChildRepository by lazy { ChildRepository(database, tables, writer) }

    /** The profiles of the start and the switcher, and the current child of the main sections. */
    val profiles: ProfileRepository by lazy {
        ProfileRepository(children, pregnancies, CurrentProfileStore.create(appContext))
    }

    /** Reads the files of assets/reference: each once, off the main thread, when first needed. */
    private val referenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** All clothing sizes; `await()` them. */
    val sizeSlots: Deferred<SizeSlots> by lazy { referenceScope.async { SizeSlots.load(appContext.assets) } }

    /** All children's shoe sizes; `await()` them. */
    val shoeSizes: Deferred<ShoeSizes> by lazy { referenceScope.async { ShoeSizes.load(appContext.assets) } }

    /** The built-in categories and items; `await()` them. */
    val inventoryCatalogue: Deferred<InventoryCatalogue> by lazy {
        referenceScope.async {
            InventoryCatalogueLoader.load(appContext.assets, sizeSlots.await(), shoeSizes.await())
        }
    }

    /** The WHO growth curves and the calculations with them; `await()` them. */
    val growthReference: Deferred<GrowthReference> by lazy {
        referenceScope.async { GrowthReferenceLoader.load(appContext.assets) }
    }

    /** The WHO's growth curves before the birth; `await()` them. */
    val fetalGrowthReference: Deferred<FetalGrowthReference> by lazy {
        referenceScope.async { FetalGrowthLoader.load(appContext.assets) }
    }

    /** The built-in milestones and their typical ages; `await()` them. */
    val milestoneCatalogue: Deferred<MilestoneCatalogue> by lazy {
        referenceScope.async { MilestoneCatalogueLoader.load(appContext.assets) }
    }

    /** What each child has and what is wanted. */
    val inventory: InventoryRepository by lazy { InventoryRepository(database, tables, writer) }

    /** Choosing, naming, noting and removing items; the built-in ones are in [inventoryCatalogue]. */
    val catalogue: CatalogueRepository by lazy { CatalogueRepository(database, tables, writer, inventory) }

    /** Copying and moving clothes and essentials to another child. */
    val transfers: TransferRepository by lazy {
        TransferRepository(database, tables, writer, children, profiles.children)
    }

    /** Photos and videos: importing, attaching to a record, finding the file. */
    val mediaStore: MediaStore by lazy { MediaStore.create(appContext, database.mediaAssetDao(), tables, writer) }

    /** Height, weight and head circumference, with their photos. */
    val measurements: MeasurementRepository by lazy { MeasurementRepository(database, tables, writer, mediaStore) }

    /** The clothing sizes the parents recorded. */
    val clothingSizes: ClothingSizeRepository by lazy { ClothingSizeRepository(database, tables, writer) }

    /** The size each child wears now and the next one: estimated, or set by the parents. */
    val sizeStatus: SizeRepository by lazy {
        SizeRepository(database, tables, writer, sizeSlots, growthReference, OutgrownAnswerStore.create(appContext))
    }

    /** The shoe size each child wears now: from the foot length, or set by the parents (INV-14). */
    val shoeSizeStatus: ShoeSizeRepository by lazy { ShoeSizeRepository(database, tables, writer, shoeSizes) }

    /** "Next clothing size", only on this phone; shown by `SizeReminderWorker`. */
    val sizeReminders: SizeReminderRepository by lazy {
        SizeReminderRepository(SizeReminderStore.create(appContext), children, sizeStatus, inventory)
    }

    /** Clothes of older siblings to suggest for a younger child, and the answers on this phone. */
    val handDowns: HandDownRepository by lazy {
        HandDownRepository(database, sizeStatus, sizeSlots, HandDownAnswerStore.create(appContext))
    }

    /** What the children reached, and the parents' own milestones. The built-in ones: [milestoneCatalogue]. */
    val milestones: MilestoneRepository by lazy { MilestoneRepository(database, tables, writer, mediaStore) }

    /** Photos of the children and other events. */
    val timelineEvents: TimelineEventRepository by lazy {
        TimelineEventRepository(database, tables, writer, mediaStore)
    }

    /** "Time for a new photo", only on this phone; shown by `PhotoReminderWorker`. */
    val photoReminders: PhotoReminderRepository by lazy { PhotoReminderRepository(database, access::isViewer) }

    /** Everything recorded for a child in one list, read from the records of the features. */
    val timeline: TimelineRepository by lazy {
        TimelineRepository(
            database,
            measurements,
            clothingSizes,
            shoeSizeStatus,
            milestones,
            timelineEvents,
            pregnancies,
        )
    }

    /** The pregnancies with their entries, and the expected babies. */
    val pregnancies: PregnancyRepository by lazy { PregnancyRepository(database, tables, writer, mediaStore) }

    /** Makes a photo of a record the profile picture. */
    val profilePictures: ProfilePictureRepository by lazy { ProfilePictureRepository(database, tables, writer) }

    /** Deletes a child or a pregnancy for good. */
    val erasure: ErasureRepository by lazy { ErasureRepository(database, tables, writer, mediaStore) }

    /** Merges rows from another phone or from a file into the database. */
    val merge: MergeRepository by lazy { MergeRepository(database, tables, writer, localDevice.clock, pregnancies) }

    /** The changes of this phone, for another one. */
    val changes: ChangeSource by lazy { ChangeSource(database, tables) }

    /** Children and pregnancies that another phone deleted: whether to delete them here too. */
    val deletionQuestions: DeletionQuestionRepository by lazy { DeletionQuestionRepository(database, erasure) }

    /** Finding the household's phones on the Wi-Fi, and being found (WP-9.3); started and stopped by the sync. */
    val discovery: HouseholdDiscovery by lazy { HouseholdDiscovery.create(appContext, database, deviceIdentity) }

    /** The phones of the household: who is paired, renaming, removing (WP-9.2). */
    val peers: PeerRepository by lazy {
        PeerRepository(database, tables, writer, DatabaseSyncStore(database, localDevice.clock), merge, localDevice::id)
    }

    /** Full access or viewing only (SYNC-15): one flag for the screens and the sync. */
    val access: Access by lazy { Access(database, localDevice::id) }

    /** Photos and videos that a sync has just brought: a thumbnail shown without its file loads again. */
    val mediaArrivals: MediaArrivals by lazy { MediaArrivals() }

    /** Runs the household sync as long as the app does. */
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The household sync: listening, syncing with the phones found on the Wi-Fi, and what it is doing (WP-9.4). */
    val sync: HouseholdSync by lazy {
        HouseholdSync(
            data = SyncData(
                database = database,
                changes = changes,
                merge = merge,
                deletions = deletionQuestions,
                media = MediaFiles(File(appContext.filesDir, "media")),
                arrivals = mediaArrivals,
                deviceId = localDevice::id,
            ),
            transport = TlsTransport(deviceIdentity::key),
            network = DiscoveryNetwork(discovery),
            peers = peers,
            scope = syncScope,
            // A child whose birth has arrived gets its photo reminder at once.
            afterSync = { PhotoReminderWorker.schedule(appContext) },
        )
    }

    /** What two phones changed at the same time, for the parents to review. */
    val syncConflicts: SyncConflicts by lazy { SyncConflicts(database, tables, writer) }

    /** "Sync once a day", a choice of this phone. */
    val syncSettings: SyncSettings by lazy { SyncSettings.create(appContext) }

    /** Pairing another phone with a QR code. */
    val pairing: Pairing by lazy {
        Pairing(
            transport = TlsTransport(deviceIdentity::key),
            peers = peers,
            deviceId = localDevice::id,
            deviceName = { DeviceNames.of(appContext) },
            lanAddresses = WifiAddresses(appContext),
        )
    }

    /** How the weeks of a pregnancy are counted (Settings > Pregnancies). */
    val weekCountStore: WeekCountStore by lazy { WeekCountStore.create(appContext) }

    /** The choice of [weekCountStore], for `gestationalAgeText`; null until it has been read. */
    val weekCount: StateFlow<WeekCount?> by lazy {
        weekCountStore.weekCount.stateIn(referenceScope, SharingStarted.Eagerly, initialValue = null)
    }

    /** "Later" and "not again" for the reminder around the due date, only on this phone. */
    val birthReminderStore: BirthReminderStore by lazy { BirthReminderStore.create(appContext) }

    /** Writes the export files, and goes on when the user leaves the screen. */
    val exports: ExportRunner by lazy { ExportRunner.create(appContext, this) }

    /** Imports such files, and goes on when the user leaves the screen. */
    val imports: ImportRunner by lazy { ImportRunner.create(appContext, this) }

    /** Shows the photos of [mediaStore]; for the components in `ui/common/media`. */
    val mediaImageLoader: ImageLoader by lazy { createMediaImageLoader(appContext, mediaStore) }

    /** Theme mode and dynamic colour (Settings > Appearance). */
    val appearanceStore: AppearanceStore = AppearanceStore.create(appContext)

    /** Whether Android may back up to the user's Google account (Settings > Google backup). */
    val googleBackupStore: GoogleBackupStore by lazy { GoogleBackupStore(appContext) }

    /**
     * Background work: reminders and opportunistic sync. WorkManager initialises itself on first
     * use (androidx.startup, default configuration).
     */
    val workManager: WorkManager by lazy { WorkManager.getInstance(appContext) }
}
