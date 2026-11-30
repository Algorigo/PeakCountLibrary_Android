package com.algorigo.peakcount

/**
 * Bounds a peak must meet to be counted, applied to the filtered signal.
 *
 * Prominences are in the units of the filtered signal, and widths and [windowLength] are in
 * samples, so suitable values depend on the input's scale and sample rate. `null` means the
 * bound is not applied. The defaults are the thresholds that
 * [PeakCount.peakCount] without criteria has always used.
 *
 * @property minProminence smallest accepted peak prominence.
 * @property maxProminence largest accepted peak prominence.
 * @property minWidth smallest accepted peak width, in samples.
 * @property maxWidth largest accepted peak width, in samples.
 * @property windowLength window, in samples, that limits the search for a peak's bases.
 * @property relativeHeight height, relative to the prominence, at which the width is measured.
 */
data class PeakCriteria @JvmOverloads constructor(
    val minProminence: Double? = 75.0,
    val maxProminence: Double? = null,
    val minWidth: Double? = 15.0,
    val maxWidth: Double? = 250.0,
    val windowLength: Int? = 250,
    val relativeHeight: Double = 0.5,
) {
    init {
        requireBound(minProminence, "minProminence")
        requireBound(maxProminence, "maxProminence")
        requireBound(minWidth, "minWidth")
        requireBound(maxWidth, "maxWidth")
        requireOrdered(minProminence, maxProminence, "Prominence")
        requireOrdered(minWidth, maxWidth, "Width")
        require(windowLength == null || windowLength > 1) {
            "windowLength must be greater than 1 or null, was $windowLength"
        }
        require(relativeHeight.isFinite() && relativeHeight >= 0.0) {
            "relativeHeight must be finite and not negative, was $relativeHeight"
        }
    }

    companion object {
        /** The thresholds used when no criteria are passed. */
        @JvmField
        val DEFAULT = PeakCriteria()

        private fun requireBound(value: Double?, name: String) {
            require(value == null || (value.isFinite() && value >= 0.0)) {
                "$name must be finite and not negative or null, was $value"
            }
        }

        private fun requireOrdered(min: Double?, max: Double?, name: String) {
            require(min == null || max == null || min <= max) {
                "$name bounds are reversed: min $min > max $max"
            }
        }
    }
}
