package io.github.dominikponniah.verso

import android.content.Context

/** What the Rust bridge needs from Android, once, before its first client (shared/verso-bridge/src/android.rs). */
object NativeSetup {
    init {
        System.loadLibrary("verso_bridge")
    }

    @JvmStatic
    external fun init(context: Context)
}
