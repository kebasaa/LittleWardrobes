package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * What the start screen, the switcher and the top bar show: a child or an ongoing pregnancy (B11).
 */
sealed interface Profile {
    val key: ProfileKey

    /** Null: show the symbol (CHD-08). */
    val picture: MediaAssetEntity?
}

data class ChildProfile(
    val child: ChildEntity,
    override val picture: MediaAssetEntity?,
    /** Tells children without a name apart, null if that is not needed ([childNumbers]). */
    val number: Int? = null,
) : Profile {
    override val key: ProfileKey get() = ProfileKey(ProfileKind.CHILD, child.id)
}

/**
 * A pregnancy with its expected babies, who are no profiles of their own (PREG-10, PREG-14). Only an
 * ongoing one is in [ProfilesState].
 */
data class PregnancyProfile(
    val pregnancy: PregnancyEntity,
    /** One for each baby that is counted, as in [babyNumbers]; null while it has no name. Never empty. */
    val names: List<String?>,
    /** The newest picture of the pregnancy, usually an ultrasound image; never a report. */
    override val picture: MediaAssetEntity?,
    /**
     * Which babies are counted, in order, by the number each one keeps for good (`Child.babyIndex`).
     * There can be gaps: the parents choose which baby is set aside.
     */
    val babyNumbers: List<Int> = names.indices.map { it + 1 },
    /** The names of the babies that are set aside, by number. Entries can still have their values. */
    val otherNames: Map<Int, String> = emptyMap(),
) : Profile {
    override val key: ProfileKey get() = ProfileKey(ProfileKind.PREGNANCY, pregnancy.id)

    /** Also of a baby that is set aside. */
    fun nameOf(number: Int): String? = names.getOrNull(babyNumbers.indexOf(number)) ?: otherNames[number]
}

/** [current] is one of [profiles], or null if there is none or the parents have to choose. */
data class ProfilesState(val profiles: List<Profile>, val current: Profile?)

/**
 * The chosen profile if it is (still) there, else the only one there is, else none. It can be gone
 * because it was archived or removed, e.g. by a sync with the other parent's phone.
 */
fun resolveCurrent(profiles: List<Profile>, chosen: ProfileKey?): ProfilesState =
    ProfilesState(profiles, profiles.firstOrNull { it.key == chosen } ?: profiles.singleOrNull())

/** The profiles of the household and which one this phone shows. */
class ProfileRepository(
    private val repository: ChildRepository,
    pregnancies: PregnancyRepository,
    private val store: CurrentProfileStore,
) {
    /** The children in the parents' order, with what is needed to show them. */
    val children: Flow<List<ChildProfile>> = profilesOf(repository.children)

    val archivedChildren: Flow<List<ChildProfile>> = profilesOf(repository.archivedChildren)

    /**
     * The children, then the ongoing pregnancies. Emits for the first time when everything has been
     * read, never a half-empty list.
     */
    val state: Flow<ProfilesState> =
        combine(children, pregnancies.ongoing, store.key) { children, ongoing, chosen ->
            resolveCurrent(children + ongoing, chosen)
        }.distinctUntilChanged()

    /**
     * The child whose wardrobe, growth, milestones and timeline are shown, always up to date; null
     * if there is none, or if the current profile is a pregnancy. This is what the screens of the
     * main sections observe.
     */
    val currentChild: Flow<ChildEntity?> = state
        .map { (it.current as? ChildProfile)?.child }
        .distinctUntilChanged()

    suspend fun select(key: ProfileKey) = store.set(key)

    private fun profilesOf(list: Flow<List<ChildEntity>>): Flow<List<ChildProfile>> =
        combine(withPictures(list), repository.numbers) { profiles, numbers ->
            profiles.map { it.copy(number = numbers[it.child.id]) }
        }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun withPictures(list: Flow<List<ChildEntity>>): Flow<List<ChildProfile>> =
        list.flatMapLatest { children ->
            if (children.isEmpty()) {
                flowOf(emptyList<ChildProfile>())
            } else {
                combine(children.map { child -> repository.picture(child.id).map { ChildProfile(child, it) } }) {
                    it.toList()
                }
            }
        }
}
