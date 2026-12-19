package com.firmwarejourney.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.firmwarejourney.app.FirmwareJourneyApp
import com.firmwarejourney.app.MainActivity
import com.firmwarejourney.app.R
import com.firmwarejourney.app.domain.model.ActiveModuleDashboard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure native AppWidgetProvider + RemoteViews for J-map.
 *
 * Advantages:
 * - Instant, reliable checkbox clicks on Samsung One UI & Android 17 via explicit PendingIntents.
 * - Zero WorkManager background sessions, zero WakeLocks, zero periodic polling (0% idle battery drain).
 * - Reads & writes directly to the shared Room database via QueueEngine.
 */
class FirmwareJourneyWidgetReceiver : AppWidgetProvider() {

    companion object {
        const val ACTION_TOGGLE_TASK = "com.firmwarejourney.app.widget.ACTION_TOGGLE_TASK"
        const val ACTION_ADVANCE_NODE = "com.firmwarejourney.app.widget.ACTION_ADVANCE_NODE"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_MODULE_ID = "extra_module_id"

        private val TASK_ROW_IDS = intArrayOf(
            R.id.task_row_1,
            R.id.task_row_2,
            R.id.task_row_3,
            R.id.task_row_4
        )
        private val TASK_CHECK_IDS = intArrayOf(
            R.id.task_check_1,
            R.id.task_check_2,
            R.id.task_check_3,
            R.id.task_check_4
        )
        private val TASK_TITLE_IDS = intArrayOf(
            R.id.task_title_1,
            R.id.task_title_2,
            R.id.task_title_3,
            R.id.task_title_4
        )

        suspend fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val component = ComponentName(appContext, FirmwareJourneyWidgetReceiver::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            val app = appContext as? FirmwareJourneyApp
            val dashboard = app?.container?.queueEngine?.getActiveModuleDashboardSnapshot()

            for (appWidgetId in ids) {
                val views = buildRemoteViews(appContext, appWidgetId, dashboard)
                manager.updateAppWidget(appWidgetId, views)
            }
        }

        private fun buildRemoteViews(
            context: Context,
            appWidgetId: Int,
            dashboard: ActiveModuleDashboard?
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_jmap)

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId * 100,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (dashboard == null) {
                views.setViewVisibility(R.id.widget_state_container, View.VISIBLE)
                views.setViewVisibility(R.id.widget_active_container, View.GONE)
                views.setTextViewText(R.id.widget_state_title, "N-Journey")
                views.setTextViewText(
                    R.id.widget_state_subtitle,
                    "No active module yet • Tap to import a .md roadmap"
                )
                views.setOnClickPendingIntent(R.id.widget_state_container, openAppPendingIntent)
                return views
            }

            if (dashboard.overallProgress.isModuleCompleted) {
                views.setViewVisibility(R.id.widget_state_container, View.VISIBLE)
                views.setViewVisibility(R.id.widget_active_container, View.GONE)
                views.setTextViewText(
                    R.id.widget_state_title,
                    dashboard.module.name.uppercase(Locale.getDefault())
                )
                views.setTextViewText(
                    R.id.widget_state_subtitle,
                    "Module Completed • 100% (${dashboard.overallProgress.totalDays} nodes, ${dashboard.overallProgress.totalTasks} tasks)"
                )
                views.setOnClickPendingIntent(R.id.widget_state_container, openAppPendingIntent)
                return views
            }

            views.setViewVisibility(R.id.widget_state_container, View.GONE)
            views.setViewVisibility(R.id.widget_active_container, View.VISIBLE)

            val overall = dashboard.overallProgress
            val daily = dashboard.dailyProgress
            val dailyPercent = daily.percentage.roundToInt().coerceIn(0, 100)
            val overallPermille = (overall.fraction * 1000f).roundToInt().coerceIn(0, 1000)
            val overallPctText = String.format(Locale.US, "%.1f%%", overall.percentage)

            views.setTextViewText(
                R.id.widget_module_title,
                dashboard.module.name
            )
            views.setTextViewText(
                R.id.widget_day_badge,
                "Node ${overall.currentDayNumber}/${overall.totalDays}"
            )
            views.setProgressBar(R.id.widget_daily_progress, 100, dailyPercent, false)
            views.setTextViewText(
                R.id.widget_daily_count,
                "${daily.completedTasks}/${daily.totalTasks}"
            )

            val allCurrentTasksChecked = daily.totalTasks > 0 && daily.completedTasks == daily.totalTasks
            if (allCurrentTasksChecked) {
                views.setViewVisibility(R.id.widget_footer, View.GONE)
                views.setViewVisibility(R.id.widget_proceed_button, View.VISIBLE)
                val isFinalNode = overall.currentDayNumber >= overall.totalDays
                views.setTextViewText(
                    R.id.widget_proceed_button,
                    if (isFinalNode) "Complete Module ✓" else "Proceed to Node ${overall.currentDayNumber + 1} →"
                )
                val advanceIntent = Intent(context, FirmwareJourneyWidgetReceiver::class.java).apply {
                    action = ACTION_ADVANCE_NODE
                    putExtra(EXTRA_MODULE_ID, dashboard.module.moduleId)
                }
                val advancePendingIntent = PendingIntent.getBroadcast(
                    context,
                    appWidgetId * 100 + 99,
                    advanceIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_proceed_button, advancePendingIntent)
            } else {
                views.setViewVisibility(R.id.widget_proceed_button, View.GONE)
                views.setViewVisibility(R.id.widget_footer, View.VISIBLE)
                views.setTextViewText(
                    R.id.widget_overall_text,
                    "$overallPctText overall • ${overall.completedTasks}/${overall.totalTasks}"
                )
                views.setProgressBar(R.id.widget_overall_progress, 1000, overallPermille, false)
                views.setOnClickPendingIntent(R.id.widget_footer, openAppPendingIntent)
            }

            // Header and daily progress bar open J-map
            views.setOnClickPendingIntent(R.id.widget_header, openAppPendingIntent)
            views.setOnClickPendingIntent(R.id.widget_daily_progress_row, openAppPendingIntent)

            // Bind up to 4 interactive task rows
            val textPrimaryColor = ContextCompat.getColor(context, R.color.widget_text_primary)
            val textCompletedColor = ContextCompat.getColor(context, R.color.widget_text_completed)
            val tasks = dashboard.currentDayTasks.take(4)
            for (i in 0 until 4) {
                if (i < tasks.size) {
                    val task = tasks[i]
                    views.setViewVisibility(TASK_ROW_IDS[i], View.VISIBLE)
                    views.setImageViewResource(
                        TASK_CHECK_IDS[i],
                        if (task.isCompleted) R.drawable.ic_widget_checked else R.drawable.ic_widget_unchecked
                    )
                    views.setTextViewText(TASK_TITLE_IDS[i], task.title)
                    views.setTextColor(
                        TASK_TITLE_IDS[i],
                        if (task.isCompleted) textCompletedColor else textPrimaryColor
                    )
                    views.setInt(
                        TASK_TITLE_IDS[i],
                        "setPaintFlags",
                        if (task.isCompleted) {
                            Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG
                        } else {
                            Paint.ANTI_ALIAS_FLAG
                        }
                    )

                    val toggleIntent = Intent(context, FirmwareJourneyWidgetReceiver::class.java).apply {
                        action = ACTION_TOGGLE_TASK
                        putExtra(EXTRA_TASK_ID, task.taskId)
                    }
                    val togglePendingIntent = PendingIntent.getBroadcast(
                        context,
                        appWidgetId * 100 + i + 1,
                        toggleIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(TASK_ROW_IDS[i], togglePendingIntent)
                } else {
                    views.setViewVisibility(TASK_ROW_IDS[i], View.GONE)
                }
            }

            return views
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                runCatching { updateAllWidgets(context) }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                runCatching { updateAllWidgets(context) }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_TASK) {
            val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
            val pendingResult = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    runCatching {
                        val app = context.applicationContext as? FirmwareJourneyApp
                        app?.container?.queueEngine?.toggleTaskCompletion(taskId)
                        updateAllWidgets(context)
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        } else if (intent.action == ACTION_ADVANCE_NODE) {
            val moduleId = intent.getStringExtra(EXTRA_MODULE_ID) ?: return
            val pendingResult = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    runCatching {
                        val app = context.applicationContext as? FirmwareJourneyApp
                        app?.container?.queueEngine?.confirmAdvanceToNextNode(moduleId)
                        updateAllWidgets(context)
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
