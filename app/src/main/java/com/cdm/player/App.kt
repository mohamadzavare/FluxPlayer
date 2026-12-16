package com.cdm.player

import android.app.Application
import com.cdm.player.data.Prefs

/** Flux Player application. Holds the single [Prefs] instance used everywhere. */
class App : Application() {

    val prefs: Prefs by lazy { Prefs(this) }

    override fun onCreate() {
        super.onCreate()
        instance = this
        // Record the last crash so the next launch can show it in Persian
        // instead of the app silently exiting with no clue.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                java.io.File(filesDir, CRASH_FILE).writeText(
                    android.util.Log.getStackTraceString(error)
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    companion object {
        const val CRASH_FILE = "last-crash.txt"

        lateinit var instance: App
            private set
    }
}
