package com.firmwarejourney.app.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.firmwarejourney.app.FirmwareJourneyApp

val TaskIdActionParam = ActionParameters.Key<String>("task_id")

class ToggleTaskActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val taskId = parameters[TaskIdActionParam] ?: return
        val app = context.applicationContext as? FirmwareJourneyApp ?: return
        app.container.queueEngine.toggleTaskCompletion(taskId)
        // QueueEngine already calls WidgetUpdater.refreshAllInstances via callback,
        // and we also guarantee a direct update if needed.
        WidgetUpdater.refreshAllInstances(context)
    }
}
