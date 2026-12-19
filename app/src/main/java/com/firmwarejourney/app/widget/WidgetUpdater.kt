package com.firmwarejourney.app.widget

import android.content.Context
import androidx.glance.appwidget.updateAll

object WidgetUpdater {
    suspend fun refreshAllInstances(context: Context) {
        runCatching {
            FirmwareJourneyWidget().updateAll(context.applicationContext)
        }
    }
}
