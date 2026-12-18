package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds

/**
 * Whether the profile was created by a pregnancy (work_plan.md B11). `pregnancyId` alone does not
 * tell: it is also set when a pregnancy is added later for a child that already has a profile.
 */
fun ChildEntity.beganAsPregnancy(): Boolean {
    val pregnancy = pregnancyId ?: return false
    val index = babyIndex ?: return false
    return id == FixedIds.expectedBaby(pregnancy, index)
}

/**
 * The numbers that tell children without a name apart, by child ID (CHD-06): "Baby 1" and "Baby 2",
 * "Girl 1" and "Girl 2". A child that needs none is missing, so the first one gets its number when
 * a second one is added.
 *
 * - Babies of a pregnancy keep their `babyIndex`, also if one of them gets a name or is set aside: without
 *   baby 2 of three, the others stay "Baby 1" and "Baby 3". The only one that is left needs no number,
 *   whatever its `babyIndex`. `babyLabel` on the page of the pregnancy follows the same rule.
 * - Other children are counted per gender, in the order they were added, whatever their order in the
 *   lists. [children] has to contain the archived ones too, so that archiving changes no number.
 *
 * @param babyCounts the number of babies of each pregnancy, by its ID.
 */
fun childNumbers(children: List<ChildEntity>, babyCounts: Map<String, Int>): Map<String, Int> {
    val numbers = mutableMapOf<String, Int>()
    val (babies, others) = children.filter { it.name.isNullOrBlank() }.partition { it.beganAsPregnancy() }
    for (baby in babies) {
        val index = baby.babyIndex ?: continue
        val count = babyCounts[baby.pregnancyId.orEmpty()]
        // Until the pregnancy itself has been synced, only a higher index tells that there are several.
        val isOneOfSeveral = if (count == null) index > 1 else count > 1
        if (isOneOfSeveral) numbers[baby.id] = index
    }
    for (sameGender in others.groupBy { it.gender }.values) {
        if (sameGender.size < 2) continue
        sameGender.sortedWith(compareBy({ it.sync.createdAt }, { it.id }))
            .forEachIndexed { index, child -> numbers[child.id] = index + 1 }
    }
    return numbers
}
