package io.github.kebasaa.littlewardrobes.ui.growth

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.repo.ChildDetails
import io.github.kebasaa.littlewardrobes.data.repo.ClothingSizeDetails
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementDetails
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.ui.growth.charts.AgeRange
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.Quantity
import java.time.LocalDate
import kotlinx.coroutines.runBlocking

/** Born on 10 January 2025 with 3400 g. */
fun LittleWardrobesApp.addChildWithBirthWeight(name: String, lengthCm: Double? = null): ChildEntity = runBlocking {
    container.children.create(
        ChildDetails(
            birthDate = LocalDate.of(2025, 1, 10),
            gender = Gender.GIRL,
            name = name,
            birthWeightG = 3400,
            birthLengthCm = lengthCm,
        ),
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

/** Waits for something in the list of the Growth tab and scrolls to it: the chart takes much of the screen. */
fun ComposeTestRule.scrollTo(matcher: SemanticsMatcher): SemanticsNodeInteraction {
    val list = hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    waitUntil(timeoutMillis = 10_000) { runCatching { onNode(list).performScrollToNode(matcher) }.isSuccess }
    return onNode(matcher)
}

/** [scrollTo], then clicks, also if the floating button covers the middle of the node. */
fun ComposeTestRule.scrollToAndClick(matcher: SemanticsMatcher) {
    scrollTo(matcher).performSemanticsAction(SemanticsActions.OnClick)
}

/** What opens on a double tap, as TalkBack says it. */
fun hasClickLabel(label: String): SemanticsMatcher =
    SemanticsMatcher("has the click label '$label'") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == label
    }

/** The main chart, the weight by height, by what TalkBack reads. */
internal fun LittleWardrobesApp.mainChart(values: Int): SemanticsMatcher =
    hasContentDescription(resources.getQuantityString(R.plurals.growth_main_description, values, values))

/** A chart by age, by what TalkBack reads. */
internal fun LittleWardrobesApp.chart(quantity: Quantity, range: AgeRange, values: Int): SemanticsMatcher =
    hasContentDescription(
        resources.getQuantityString(
            R.plurals.growth_chart_description,
            values,
            getString(quantity.label),
            getString(range.label),
            values,
        ),
    )
