package com.itl.wprimeext.simulator

import android.app.Application
import timber.log.Timber

class SimulatorApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) Timber.plant(Timber.DebugTree())
    }
}
