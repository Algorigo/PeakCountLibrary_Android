package com.algorigo.peakcount

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.PI
import kotlin.math.sin

// Expected counts were produced by the original native path (subtract_ema -> ema ->
// get_peaks_count) compiled on a host with the same inputs.
@RunWith(AndroidJUnit4::class)
class PeakCountTest {

    private fun sine(size: Int, amplitude: Double, period: Double, drift: Double = 0.0, offset: Double = 0.0) =
        List(size) { offset + drift * it + amplitude * sin(2 * PI * it / period) }

    private fun plateaus(): List<Double> =
        List(10) { List(50) { 0.0 } + List(50) { 1000.0 } }.flatten()

    @Test
    fun countsMatchTheOriginalNativePath() {
        assertEquals(10, PeakCount.peakCount(sine(1000, 1000.0, 100.0), 0.01, 0.05))
        assertEquals(10, PeakCount.peakCount(sine(1000, 1000.0, 100.0, drift = 2.0, offset = 5000.0), 0.01, 0.05))
        assertEquals(50, PeakCount.peakCount(sine(3000, 1000.0, 60.0), 0.01, 0.05))
        assertEquals(5, PeakCount.peakCount(sine(4000, 1000.0, 800.0), 0.01, 0.05))
        // Peaks narrower than the 15-sample minimum width are rejected.
        assertEquals(0, PeakCount.peakCount(sine(1000, 1000.0, 10.0), 0.01, 0.05))
        assertEquals(0, PeakCount.peakCount(sine(1000, 50.0, 100.0), 0.01, 0.05))
        assertEquals(9, PeakCount.peakCount(sine(1000, 50.0, 100.0), 0.02, 0.2))
        assertEquals(9, PeakCount.peakCount(plateaus(), 0.01, 0.05))
        assertEquals(10, PeakCount.peakCount(plateaus(), 0.02, 0.2))
        assertEquals(0, PeakCount.peakCount(List(500) { 42.0 }, 0.01, 0.05))
        assertEquals(0, PeakCount.peakCount(listOf(1.0), 0.01, 0.05))
    }

    @Test
    fun arrayAndListOverloadsAgree() {
        val signals = listOf(sine(1000, 1000.0, 100.0), sine(3000, 1000.0, 60.0), plateaus(), sine(1000, 50.0, 100.0))
        for (signal in signals) {
            for ((subtract, ema) in listOf(0.01 to 0.05, 0.02 to 0.2)) {
                val fromList = PeakCount.peakCount(signal, subtract, ema)
                assertEquals(fromList, PeakCount.peakCount(signal.toDoubleArray(), subtract, ema))
                assertEquals(fromList, PeakCount.peakCount(signal, subtract, ema, PeakCriteria.DEFAULT))
            }
        }
    }

    @Test
    fun criteriaChangeWhichPeaksCount() {
        val signal = sine(1000, 1000.0, 100.0).toDoubleArray()
        val noBounds = PeakCriteria(minProminence = null, minWidth = null, maxWidth = null, windowLength = null)
        assertEquals(10, PeakCount.peakCount(signal, 0.01, 0.05, noBounds))
        // A maximum prominence alone is applied; the filtered peaks are far more prominent than 500.
        assertEquals(0, PeakCount.peakCount(signal, 0.01, 0.05, noBounds.copy(maxProminence = 500.0)))
    }

    @Test
    fun emptyInputReturnsZero() {
        assertEquals(0, PeakCount.peakCount(emptyList(), 0.01, 0.05))
        assertEquals(0, PeakCount.peakCount(DoubleArray(0), 0.01, 0.05))
    }

    @Test
    fun nullListIsRejected() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            PeakCount.peakCount(null, 0.01, 0.05)
        }
        assertEquals("List must not be null", error.message)
    }

    @Test
    fun nullElementIsRejected() {
        @Suppress("UNCHECKED_CAST")
        val values = listOf(1.0, null, 3.0) as List<Double>
        val error = assertThrows(IllegalArgumentException::class.java) {
            PeakCount.peakCount(values, 0.01, 0.05)
        }
        assertEquals("List contains null at index 1", error.message)
    }
}
