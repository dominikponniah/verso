package io.github.dominikponniah.verso

import android.app.Application
import uniffi.verso_bridge.startLogging

class VersoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NativeSetup.init(this)
        startLogging()
    }
}
