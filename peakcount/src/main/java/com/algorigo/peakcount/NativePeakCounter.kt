package com.algorigo.peakcount

/**
 * JNI binding for `peakcount.cpp`. The native symbol is derived from this class and method
 * name, and `consumer-rules.pro` keeps both from being renamed.
 * Callers pass a non-empty array; a negative bound means it is not applied.
 */
internal object NativePeakCounter {

    @JvmStatic
    external fun countPeaks(
        samples: DoubleArray,
        subtractAlpha: Double,
        emaAlpha: Double,
        minProminence: Double,
        maxProminence: Double,
        minWidth: Double,
        maxWidth: Double,
        windowLength: Int,
        relativeHeight: Double,
    ): Int
}
