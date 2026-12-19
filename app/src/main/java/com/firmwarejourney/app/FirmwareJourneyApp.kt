package com.firmwarejourney.app

import android.app.Application
import com.firmwarejourney.app.di.AppContainer

class FirmwareJourneyApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
