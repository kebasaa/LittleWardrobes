package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.db.InventoryTransferEntity
import io.github.kebasaa.littlewardrobes.domain.prediction.SizeBasis
import io.github.kebasaa.littlewardrobes.domain.transfer.suggestions.HandDown
import io.github.kebasaa.littlewardrobes.domain.transfer.suggestions.PastTransfer
import io.github.kebasaa.littlewardrobes.domain.transfer.suggestions.Sibling
import io.github.kebasaa.littlewardrobes.domain.transfer.suggestions.SiblingClothes
import io.github.kebasaa.littlewardrobes.domain.transfer.suggestions.SiblingSize
import io.github.kebasaa.littlewardrobes.domain.transfer.suggestions.handDownSuggestions
import io.github.kebasaa.littlewardrobes.domain.transfer.suggestions.isOlderThan
import io.github.kebasaa.littlewardrobes.domain.transfer.suggestions.transferScopeOf
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.time.LocalDate
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn

/** Clothes of an older sibling that could be handed down, with what is needed to show them. */
data class HandDownOffer(
    val handDown: HandDown,
    val from: ChildEntity,
    val to: ChildEntity,
    val size: SizeSlot,
    /** How many pieces the family has. */
    val pieces: Int,
    /** The lines they are in. */
    val lineIds: List<String>,
    /** Only the neutral pieces of these lines are meant. */
    val neutralOnly: Boolean,
)

/**
 * Which clothes of older siblings to suggest for a younger child (XFER-08), and the parents' answers. It only
 * reads the wardrobes: copying and moving is up to [TransferRepository]. The rules are in
 * [handDownSuggestions].
 */
class HandDownRepository(
    database: AppDatabase,
    private val sizes: SizeRepository,
    private val sizeSlots: Deferred<SizeSlots>,
    private val answers: HandDownAnswerStore,
) {
    private val childDao = database.childDao()
    private val lineDao = database.inventoryLineDao()
    private val transferDao = database.inventoryTransferDao()

    /** The suggestions for a child or an expected baby, the most useful first. Worked out off the main thread. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun offers(childId: String, today: LocalDate): Flow<List<HandDownOffer>> =
        // Neither archived children nor the babies of closed pregnancies.
        combine(childDao.observeChildren(), childDao.observeExpectedBabies()) { born, expected -> born + expected }
            .distinctUntilChanged()
            .flatMapLatest { family -> offersIn(family, childId, today) }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    private fun offersIn(family: List<ChildEntity>, childId: String, today: LocalDate): Flow<List<HandDownOffer>> {
        val child = family.firstOrNull { it.id == childId } ?: return flowOf(emptyList())
        val older = family.filter { it.asSibling().isOlderThan(child.asSibling()) }
        if (older.isEmpty()) return flowOf(emptyList())
        return combine(
            sizes.status(childId, today),
            combine(older.map { sourceOf(it, today) }) { it.toList() },
            answers.answers,
        ) { status, sources, answers ->
            val slots = sizeSlots.await()
            val known = sources.map { it.sibling } + child.asSibling(status)
            val knownIds = known.map { it.id }.toSet()
            handDownSuggestions(
                childId = childId,
                family = known + family.filter { it.id !in knownIds }.map { it.asSibling() },
                slots = slots,
                transfers = sources.flatMap { it.transfers },
                answers = answers,
                today = today,
            ).map { (handDown, pieces, lineIds, neutralOnly) ->
                HandDownOffer(
                    handDown = handDown,
                    from = older.first { it.id == handDown.fromChildId },
                    to = child,
                    size = checkNotNull(slots[handDown.sizeKey]),
                    pieces = pieces,
                    lineIds = lineIds,
                    neutralOnly = neutralOnly,
                )
            }
        }
    }

    private class Source(val sibling: Sibling, val transfers: List<PastTransfer>)

    private fun sourceOf(child: ChildEntity, today: LocalDate): Flow<Source> = combine(
        sizes.status(child.id, today),
        lineDao.observeByKind(child.id, InventoryKind.CLOTHING),
        transferDao.observeByChild(child.id),
    ) { status, lines, transfers ->
        Source(
            sibling = child.asSibling(status, lines),
            transfers = transfers.filter { it.fromChildId == child.id }.mapNotNull { it.asPastTransfer() },
        )
    }

    /** "Later", answered [today]. */
    suspend fun postpone(handDown: HandDown, today: LocalDate) = answers.postpone(handDown, today)

    suspend fun dismiss(handDown: HandDown) = answers.dismiss(handDown)

    /** For a transfer that was undone: its clothes can be suggested again. */
    suspend fun onUndone(transfer: CompletedTransfer) = answers.addUndoneTransfer(transfer.historyId)
}

private fun ChildEntity.asSibling(
    status: SizeStatus? = null,
    lines: List<InventoryLineDetails> = emptyList(),
) = Sibling(
    id = id,
    birthDate = birthDate,
    pregnancyId = pregnancyId,
    gender = gender,
    size = status?.let { SiblingSize(it.current.key, it.next?.key, it.prediction?.basis == SizeBasis.Age) },
    clothes = lines.mapNotNull { details ->
        val sizeKey = details.line.sizeKey
        val season = details.line.season
        if (sizeKey == null || season == null) {
            null
        } else {
            SiblingClothes(
                lineId = details.line.id,
                sizeKey = sizeKey,
                season = season,
                itemKey = details.itemBuiltInKey,
                itemName = details.itemCustomName,
                have = details.line.haveCount,
                neutral = details.line.neutralMark.piecesOf(details.line.haveCount),
            )
        }
    },
)

private fun InventoryTransferEntity.asPastTransfer(): PastTransfer? =
    transferScopeOf(scope)?.let { PastTransfer(id, fromChildId, toChildId, date, it) }
