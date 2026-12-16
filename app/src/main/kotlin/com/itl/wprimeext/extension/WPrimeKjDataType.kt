package com.itl.wprimeext.extension

import java.util.Locale

class WPrimeKjDataType(
    extension: String,
    runtime: WPrimeRuntime,
) : WPrimeDataTypeBase(extension, "wprime-kj", runtime) {
    override fun getDisplayText(snapshot: WPrimeSnapshot): String = String.format(Locale.US, "%.1f", snapshot.wPrimeJoules / 1000.0)
    override fun getStreamValue(snapshot: WPrimeSnapshot): Double = snapshot.wPrimeJoules / 1000.0
    override fun getFieldLabel(): String = "W' (kJ)"
}
