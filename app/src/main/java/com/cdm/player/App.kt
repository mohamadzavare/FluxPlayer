package com.cdm.player

import android.app.Application
import com.cdm.player.data.Prefs

/** Flux Player application. Holds the single [Prefs] instance used everywhere. */
class App : Application() {

    val prefs: Prefs by lazy { Prefs(this) }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: App
            private set
    }
}
