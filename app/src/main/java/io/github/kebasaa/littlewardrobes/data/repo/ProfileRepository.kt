package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * What the start screen, the switcher and the top bar show: a child or an ongoing pregnancy (B11).
 */
sealed interface Profile {
    val key: ProfileKey

    /** The photo the parents chose. Null: show the baby icon for the [gender] (CHD-08). */
    val picture: MediaAssetEntity?

    val gender: Gender

    /** Which of the colours it has on every screen ([profileColorNumbers]). */
    val colorNumber: Int
}

data class ChildProfile(
    val child: ChildEntity,
    override val picture: MediaAssetEntity?,
    /** Tells children without a name apart, null if that is not needed ([childNumbers]). */
    val number: Int? = null,
    override val colorNumber: Int = 0,
) : Profile {
    override val key: ProfileKey get() = ProfileKey(ProfileKind.CHILD, child.id)

    override val gender: Gender get() = child.gender
}

/** A baby of a pregnancy, with what is needed to show it. */
data class ExpectedBaby(
    /** Which baby, by the number it keeps for good (`Child.babyIndex`, from 1). */
    val number: Int,
    /** Null while it has no name. */
    val name: String? = null,
    val gender: Gender = Gender.NEUTRAL,
    /** The photo the parents chose from the pictures of the pregnancy (PREG-14). */
    val photo: MediaAssetEntity? = null,
    /** Known before the birth only if one was entered by mistake and undone. */
    val birthWeightG: Int? = null,
    val birthLengthCm: Double? = null,
)

/**
 * A pregnancy with its expected babies, who are no profiles of their own (PREG-10, PREG-14). Only an
 * ongoing one is in [ProfilesState].
 */
data class PregnancyProfile(
    val pregnancy: PregnancyEntity,
    /**
     * Those that are counted, in order; never empty. Their numbers can have gaps: the parents choose
     * which baby is set aside.
     */
    val babies: List<ExpectedBaby>,
    /** The names of the babies that are set aside, by number. Entries can still have their values. */
    val otherNames: Map<Int, String> = emptyMap(),
    /**
     * Those whose birth can be entered. Usually all that are counted; once the pregnancy is completed by a
     * birth, those that were set aside.
     */
    val unborn: List<ExpectedBaby> = emptyList(),
    override val colorNumber: Int = 0,
) : Profile {
    override val key: ProfileKey get() = ProfileKey(ProfileKind.PREGNANCY, pregnancy.id)

    val babyNumbers: List<Int> get() = babies.map { it.number }

    /** In the order of [babyNumbers]. */
    val names: List<String?> get() = babies.map { it.name }

    /** Where there is room for one picture only: that of the first baby that has one. */
    override val picture: MediaAssetEntity? get() = babies.firstNotNullOfOrNull { it.photo }

    /** Neutral if the babies have different ones. */
    override val gender: Gender get() = babies.map { it.gender }.distinct().singleOrNull() ?: Gender.NEUTRAL

    /** Also of a baby that is set aside. */
    fun nameOf(number: Int): String? = babies.firstOrNull { it.number == number }?.name ?: otherNames[number]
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
     *
     * The same later: the children and the pregnancies arrive one after the other, and when a birth is undone, there
     * would be neither for a moment. The app would then go to the welcome screen. So a list counts only once it has
     * exactly the profiles that the database has.
     */
    val state: Flow<ProfilesState> =
        combine(children, ongoing(pregnancies), store.key, repository.profileIds) { children, ongoing, chosen, ids ->
            val profiles: List<Profile> = children + ongoing
            if (profiles.map { it.key.id }.toSet() == ids) resolveCurrent(profiles, chosen) else null
        }.filterNotNull().distinctUntilChanged()

    /**
     * The child whose wardrobe, growth, milestones and timeline are shown, always up to date; null
     * if there is none, or if the current profile is a pregnancy. This is what the screens of the
     * main sections observe.
     */
    val currentChild: Flow<ChildEntity?> = state
        .map { (it.current as? ChildProfile)?.child }
        .distinctUntilChanged()

    suspend fun select(key: ProfileKey) = store.set(key)

    private fun ongoing(pregnancies: PregnancyRepository): Flow<List<PregnancyProfile>> =
        combine(pregnancies.ongoing, repository.colorNumbers) { profiles, colors ->
            profiles.map { it.copy(colorNumber = colors[it.pregnancy.id] ?: 0) }
        }.distinctUntilChanged()

    private fun profilesOf(list: Flow<List<ChildEntity>>): Flow<List<ChildProfile>> =
        combine(withPictures(list), repository.numbers, repository.colorNumbers) { profiles, numbers, colors ->
            profiles.map { it.copy(number = numbers[it.child.id], colorNumber = colors[it.child.id] ?: 0) }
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
