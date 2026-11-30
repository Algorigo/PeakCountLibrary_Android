package com.algorigo.peakcount

/**
 * Counts the peaks in a 1-D signal.
 *
 * Each call removes the baseline (`x - EMA(x)` with `substractAlpha`), smooths the result with
 * an EMA of `emaAlpha`, and counts the peaks of the smoothed signal that meet a [PeakCriteria].
 * Both EMAs follow `y = (1 - α)·y + α·x` seeded with the first sample. Calls run synchronously
 * on the caller's thread and return 0 for an empty input.
 */
class PeakCount {

    companion object {
        // Loaded when PeakCount is first used, before any input is checked.
        init {
            System.loadLibrary("peakcount")
        }

        /**
         * Counts peaks with [PeakCriteria.DEFAULT].
         *
         * `values` is nullable only so that a Java caller passing `null` keeps getting
         * [IllegalArgumentException] rather than a Kotlin null-check exception.
         *
         * @throws IllegalArgumentException if [values] is null or contains null.
         */
        @JvmStatic
        fun peakCount(values: List<Double>?, substractAlpha: Double, emaAlpha: Double): Int {
            if (values == null) {
                throw IllegalArgumentException("List must not be null")
            }
            return peakCount(values, substractAlpha, emaAlpha, PeakCriteria.DEFAULT)
        }

        /**
         * Counts peaks that meet [criteria].
         *
         * @throws IllegalArgumentException if [values] contains null.
         */
        @JvmStatic
        fun peakCount(
            values: List<Double>,
            substractAlpha: Double,
            emaAlpha: Double,
            criteria: PeakCriteria,
        ): Int = peakCount(values.toSamples(), substractAlpha, emaAlpha, criteria)

        /**
         * Counts peaks that meet [criteria]. Prefer this overload for large inputs: the samples
         * cross into native code in one copy instead of being unboxed one by one.
         */
        @JvmStatic
        @JvmOverloads
        fun peakCount(
            values: DoubleArray,
            substractAlpha: Double,
            emaAlpha: Double,
            criteria: PeakCriteria = PeakCriteria.DEFAULT,
        ): Int {
            if (values.isEmpty()) {
                return 0
            }
            return NativePeakCounter.countPeaks(
                values,
                substractAlpha,
                emaAlpha,
                criteria.minProminence ?: UNBOUNDED,
                criteria.maxProminence ?: UNBOUNDED,
                criteria.minWidth ?: UNBOUNDED,
                criteria.maxWidth ?: UNBOUNDED,
                criteria.windowLength ?: UNBOUNDED_WINDOW,
                criteria.relativeHeight,
            )
        }

        // Native code reads a negative bound as "not applied".
        private const val UNBOUNDED = -1.0
        private const val UNBOUNDED_WINDOW = -1

        // Reads size() once and get(i) in index order, as the original native unboxing did.
        private fun List<Double>.toSamples(): DoubleArray {
            val count = size
            if (count <= 0) {
                return DoubleArray(0)
            }
            val samples = DoubleArray(count)
            for (index in 0 until count) {
                val value: Double? = get(index)
                samples[index] = value
                    ?: throw IllegalArgumentException("List contains null at index $index")
            }
            return samples
        }
    }
}
