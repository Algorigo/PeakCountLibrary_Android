package com.algorigo.peakcount

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// PeakCriteria is plain Kotlin, so it runs on the JVM without libpeakcount.so.
class PeakCriteriaTest {

    @Test
    fun defaultsMatchTheOriginalHardcodedThresholds() {
        // Formerly the default arguments of get_peaks_count in signalgo.h.
        val criteria = PeakCriteria.DEFAULT
        assertEquals(75.0, criteria.minProminence!!, 0.0)
        assertNull(criteria.maxProminence)
        assertEquals(15.0, criteria.minWidth!!, 0.0)
        assertEquals(250.0, criteria.maxWidth!!, 0.0)
        assertEquals(250, criteria.windowLength)
        assertEquals(0.5, criteria.relativeHeight, 0.0)
        assertEquals(PeakCriteria(), criteria)
    }

    @Test
    fun allBoundsMayBeRemoved() {
        PeakCriteria(minProminence = null, minWidth = null, maxWidth = null, windowLength = null)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNegativeBound() {
        PeakCriteria(minWidth = -1.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNaNBound() {
        PeakCriteria(maxProminence = Double.NaN)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsReversedProminenceBounds() {
        PeakCriteria(minProminence = 100.0, maxProminence = 50.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsReversedWidthBounds() {
        PeakCriteria(minWidth = 300.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsWindowLengthOfOne() {
        PeakCriteria(windowLength = 1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNegativeRelativeHeight() {
        PeakCriteria(relativeHeight = -0.1)
    }
}
