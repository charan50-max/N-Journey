package com.firmwarejourney.app.domain.queue

/**
 * Event-driven hook invoked whenever task completion, queue advancement,
 * module switching, or reset occurs so all widget instances refresh immediately.
 */
fun interface WidgetRefreshCallback {
    suspend fun refreshAllWidgets()

    companion object {
        val NoOp = WidgetRefreshCallback { }
    }
}
