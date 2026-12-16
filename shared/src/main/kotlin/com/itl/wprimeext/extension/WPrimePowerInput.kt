package com.itl.wprimeext.extension

import io.hammerhead.karooext.models.StreamState

data class WPrimePowerInputResult(val snapshot: WPrimeSnapshot?, val lostSamples: Long, val stale: Boolean)

/** Detect bounded queue gaps rather than inventing wattage for samples no longer available. */
class WPrimePowerInput(private val engine: WPrimeEngine) {
    private var previousSequence = 0L
    private var everConnected = false

    fun accept(sample: TimedStreamState): WPrimePowerInputResult {
        val lost = (sample.sequence - previousSequence - 1).coerceAtLeast(0)
        previousSequence = sample.sequence
        if (sample.timestampMs < engine.snapshot().timestampMs) return WPrimePowerInputResult(null, lost, true)
        if (lost > 0) engine.setSensorAvailable(false, sample.timestampMs)
        val snapshot = when (val state = sample.state) {
            is StreamState.Streaming -> {
                val power = state.dataPoint.singleValue
                if (power != null && power.isFinite() && power in 0.0..2000.0) {
                    everConnected = true
                    engine.updatePower(power, sample.timestampMs)
                } else {
                    everConnected = false
                    engine.setSensorAvailable(false, sample.timestampMs)
                }
            }

            is StreamState.Idle -> {
                if (everConnected) {
                    engine.updatePower(0.0, sample.timestampMs)
                } else {
                    engine.setSensorAvailable(false, sample.timestampMs)
                }
            }

            is StreamState.NotAvailable,
            is StreamState.Searching,
            -> {
                everConnected = false
                engine.setSensorAvailable(false, sample.timestampMs)
            }
        }
        return WPrimePowerInputResult(snapshot, lost, false)
    }
}
