package com.algorigo.peakcount.test

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.algorigo.peakcount.PeakCount
import com.algorigo.peakcount.PeakCriteria
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// Sample: counts breaths in a synthetic respiration-like signal with the library's overloads.
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val signal = syntheticBreathing()
        val defaultCount = PeakCount.peakCount(signal, SUBTRACT_ALPHA, EMA_ALPHA)
        val strictCount = PeakCount.peakCount(signal, SUBTRACT_ALPHA, EMA_ALPHA, PeakCriteria(minProminence = STRICT_MIN_PROMINENCE))

        findViewById<TextView>(R.id.result).text = getString(
            R.string.peak_count_result,
            BREATHS,
            signal.size,
            defaultCount,
            strictCount,
        )
    }

    // BREATHS cycles with baseline drift and noise, PERIOD samples per cycle.
    private fun syntheticBreathing(): DoubleArray {
        val random = Random(SEED)
        return DoubleArray(BREATHS * PERIOD) { i ->
            AMPLITUDE * sin(2 * PI * i / PERIOD) + DRIFT_PER_SAMPLE * i + random.nextDouble(-NOISE, NOISE)
        }
    }

    private companion object {
        // The pre-processing coefficients of the original respiration pipeline.
        const val SUBTRACT_ALPHA = 0.01
        const val EMA_ALPHA = 0.05

        const val BREATHS = 20
        const val PERIOD = 100
        const val AMPLITUDE = 1000.0
        const val DRIFT_PER_SAMPLE = 0.5
        const val NOISE = 100.0
        const val SEED = 42
        const val STRICT_MIN_PROMINENCE = 1500.0
    }
}
