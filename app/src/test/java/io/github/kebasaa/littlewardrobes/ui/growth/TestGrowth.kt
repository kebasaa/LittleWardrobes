package io.github.kebasaa.littlewardrobes.ui.growth

import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.repo.ChildDetails
import io.github.kebasaa.littlewardrobes.data.repo.ClothingSizeDetails
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementDetails
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import java.time.LocalDate
import kotlinx.coroutines.runBlocking

/** Born on 10 January 2025 with 3400 g. */
fun LittleWardrobesApp.addChildWithBirthWeight(name: String): ChildEntity = runBlocking {
    container.children.create(
        ChildDetails(birthDate = LocalDate.of(2025, 1, 10), gender = Gender.GIRL, name = name, birthWeightG = 3400),
    )
}

fun LittleWardrobesApp.addMeasurement(
    childId: String,
    date: LocalDate,
    height: Double? = null,
    weight: Double? = null,
    head: Double? = null,
    note: String? = null,
    photos: List<String> = emptyList(),
): MeasurementEntity = runBlocking {
    container.measurements.create(childId, MeasurementDetails(date, height, weight, head, note), photos)
}

/** A photo whose file is not on this phone. Returns its ID. */
fun LittleWardrobesApp.addPhoto(sha256: String): String = runBlocking {
    container.writer.add(
        container.tables.mediaAssets,
        MediaAssetEntity(FixedIds.mediaAsset(sha256), sha256 = sha256, mimeType = "image/jpeg", byteSize = 1),
    ).id
}

fun LittleWardrobesApp.addSize(childId: String, date: LocalDate, sizeKey: String) {
    runBlocking { container.clothingSizes.create(childId, ClothingSizeDetails(date, sizeKey)) }
}
