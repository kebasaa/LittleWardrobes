package io.github.kebasaa.littlewardrobes.ui.growth.measurements

import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementDetails

/**
 * The length and weight at birth in the form of a measurement: the first entry of the list, the first
 * points of the charts and the first values later ones are compared with (GRO-01). They belong to the
 * profile and are never stored as a measurement.
 *
 * Null if the parents entered neither, or for a baby that is still expected.
 */
val ChildEntity.birthDetails: MeasurementDetails?
    get() {
        val date = birthDate ?: return null
        return MeasurementDetails(date, heightCm = birthLengthCm, weightKg = birthWeightG?.let { it / 1000.0 })
            .takeIf { it.hasValue }
    }
