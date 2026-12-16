/**
 * Copyright (c) 2025 SRAM LLC.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.itl.wprimeext.extension

import com.itl.wprimeext.shared.R
import com.itl.wprimeext.utils.WPrimeLogger
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.models.InRideAlert
import io.hammerhead.karooext.models.PlayBeepPattern

/**
 * Manages W' threshold alerts with cooldown logic to prevent alert spam.
 * Crossing and cooldown ownership belongs to WPrimeEngine; this class dispatches host effects.
 */
class WPrimeAlertManager(
    private val karooSystem: KarooSystemService,
) {
    companion object {
        private const val ALERT_AUTO_DISMISS_MS = 10_000L // 10 seconds

        // Higher, more pleasant frequencies
        private const val BEEP_FREQUENCY_HIGH = 2800 // Hz - Critical alerts
        private const val BEEP_FREQUENCY_MID_HIGH = 2600 // Hz
        private const val BEEP_FREQUENCY_MID = 2400 // Hz - Warning alerts
        private const val BEEP_FREQUENCY_LOW = 2200 // Hz - Standard alerts
        private const val BEEP_DURATION_SHORT = 200 // ms
        private const val BEEP_DURATION_LONG = 300 // ms
        private const val BEEP_GAP_SHORT = 100 // ms
        private const val BEEP_GAP_LONG = 150 // ms
    }

    fun dispatchAlert(alert: WPrimeAlert, currentPercentage: Double) {
        WPrimeLogger.i(
            WPrimeLogger.Module.DATA_TYPE,
            "Dispatching W' alert - Type: ${alert.alertType}, Threshold: ${alert.thresholdPercentage}%, Current: ${"%.1f".format(currentPercentage)}%, Sound: ${alert.soundEnabled}",
        )

        // Determine alert severity based on threshold
        val backgroundColor = when (alert.alertType) {
            AlertType.REPLENISH -> R.color.alert_replenish_green

            AlertType.DROP -> when {
                alert.thresholdPercentage <= 10 -> R.color.alert_warning_orange
                else -> R.color.alert_warning_yellow
            }
        }

        val title = when (alert.alertType) {
            AlertType.REPLENISH -> "W' Recovered"

            AlertType.DROP -> when {
                alert.thresholdPercentage <= 10 -> "W' Critical!"
                alert.thresholdPercentage <= 25 -> "W' Low"
                else -> "W' Alert"
            }
        }

        val detail = when (alert.alertType) {
            AlertType.REPLENISH -> "W' recovered to ${"%.0f".format(currentPercentage)}%"
            AlertType.DROP -> "W' dropped to ${"%.0f".format(currentPercentage)}%"
        }

        val textColor = when (alert.alertType) {
            AlertType.DROP if alert.thresholdPercentage > 10 -> R.color.alert_text_dark
            else -> R.color.alert_text
        }

        // Dispatch in-ride alert
        val inRideAlert = InRideAlert(
            id = "wprime_alert_${alert.id}",
            icon = R.drawable.ic_wprime_alert,
            title = title,
            detail = detail,
            autoDismissMs = ALERT_AUTO_DISMISS_MS,
            backgroundColor = backgroundColor,
            textColor = textColor,
        )
        karooSystem.dispatch(inRideAlert)

        // Dispatch beep pattern if enabled
        if (alert.soundEnabled) {
            val beepPattern = createBeepPattern(alert)
            karooSystem.dispatch(beepPattern)
        }
    }

    private fun createBeepPattern(alert: WPrimeAlert): PlayBeepPattern {
        // Create different beep patterns based on severity with pleasant melodies
        return when (alert.alertType) {
            AlertType.REPLENISH -> {
                // Ascending tones – positive/recovery notification
                PlayBeepPattern(
                    tones = listOf(
                        PlayBeepPattern.Tone(BEEP_FREQUENCY_LOW, BEEP_DURATION_SHORT),
                        PlayBeepPattern.Tone(null, BEEP_GAP_SHORT),
                        PlayBeepPattern.Tone(BEEP_FREQUENCY_MID, BEEP_DURATION_SHORT),
                        PlayBeepPattern.Tone(null, BEEP_GAP_SHORT),
                        PlayBeepPattern.Tone(BEEP_FREQUENCY_HIGH, BEEP_DURATION_LONG),
                    ),
                )
            }

            AlertType.DROP -> when {
                alert.thresholdPercentage <= 10 -> PlayBeepPattern(
                    tones = listOf(
                        PlayBeepPattern.Tone(BEEP_FREQUENCY_HIGH, BEEP_DURATION_SHORT),
                        PlayBeepPattern.Tone(null, BEEP_GAP_SHORT),
                        PlayBeepPattern.Tone(BEEP_FREQUENCY_HIGH, BEEP_DURATION_SHORT),
                        PlayBeepPattern.Tone(null, BEEP_GAP_SHORT),
                        PlayBeepPattern.Tone(BEEP_FREQUENCY_MID_HIGH, BEEP_DURATION_LONG),
                    ),
                )

                alert.thresholdPercentage <= 25 -> PlayBeepPattern(
                    tones = listOf(
                        PlayBeepPattern.Tone(BEEP_FREQUENCY_MID, BEEP_DURATION_SHORT),
                        PlayBeepPattern.Tone(null, BEEP_GAP_SHORT),
                        PlayBeepPattern.Tone(BEEP_FREQUENCY_MID, BEEP_DURATION_SHORT),
                        PlayBeepPattern.Tone(null, BEEP_GAP_LONG),
                        PlayBeepPattern.Tone(BEEP_FREQUENCY_MID_HIGH, BEEP_DURATION_LONG),
                    ),
                )

                else -> PlayBeepPattern(
                    tones = listOf(
                        PlayBeepPattern.Tone(BEEP_FREQUENCY_LOW, BEEP_DURATION_SHORT),
                        PlayBeepPattern.Tone(null, BEEP_GAP_SHORT),
                        PlayBeepPattern.Tone(BEEP_FREQUENCY_MID, BEEP_DURATION_LONG),
                    ),
                )
            }
        }
    }

    /**
     * Manually trigger an alert for testing purposes.
     * This bypasses the cooldown and threshold checking.
     */
    fun testAlert(alert: WPrimeAlert, currentWPrimePercentage: Double = alert.thresholdPercentage.toDouble()) {
        WPrimeLogger.i(
            WPrimeLogger.Module.DATA_TYPE,
            "Testing alert - Threshold: ${alert.thresholdPercentage}%, Sound: ${alert.soundEnabled}",
        )
        dispatchAlert(alert, currentWPrimePercentage)
    }
}
