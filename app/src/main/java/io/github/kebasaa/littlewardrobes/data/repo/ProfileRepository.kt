package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * What the start screen, the switcher and the top bar show: a child, later also an ongoing
 * pregnancy (B11). WP-5.3 adds `PregnancyProfile` here and to [ProfileRepository.state]; the
 * compiler then points to every `when` that has to know it.
 */
sealed interface Profile {
    val key: ProfileKey

    /** Null: show the symbol (CHD-08). */
    val picture: MediaAssetEntity?
}

data class ChildProfile(
    val child: ChildEntity,
    override val picture: MediaAssetEntity?,
    /** How many babies the linked pregnancy has; 1 without a pregnancy. */
    val babyCount: Int = 1,
) : Profile {
    override val key: ProfileKey get() = ProfileKey(ProfileKind.CHILD, child.id)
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
    private val store: CurrentProfileStore,
) {
    /** The children in the parents' order, with what is needed to show them. */
    val children: Flow<List<ChildProfile>> = profilesOf(repository.children)

    val archivedChildren: Flow<List<ChildProfile>> = profilesOf(repository.archivedChildren)

    /** Emits for the first time when everything has been read, never a half-empty list. */
    val state: Flow<ProfilesState> =
        combine(children, store.key) { profiles, chosen -> resolveCurrent(profiles, chosen) }
            .distinctUntilChanged()

    /**
     * The child whose wardrobe, growth, milestones and timeline are shown, always up to date; null
     * if there is none. This is what the screens of the main sections observe.
     */
    val currentChild: Flow<ChildEntity?> = state
        .map { (it.current as? ChildProfile)?.child }
        .distinctUntilChanged()

    suspend fun select(key: ProfileKey) = store.set(key)

    private fun profilesOf(list: Flow<List<ChildEntity>>): Flow<List<ChildProfile>> =
        combine(withPictures(list), repository.babyCounts) { profiles, babyCounts ->
            profiles.map { it.copy(babyCount = babyCounts[it.child.pregnancyId] ?: 1) }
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
