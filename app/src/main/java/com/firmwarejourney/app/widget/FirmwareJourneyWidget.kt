package com.firmwarejourney.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.firmwarejourney.app.FirmwareJourneyApp
import com.firmwarejourney.app.MainActivity
import com.firmwarejourney.app.R
import com.firmwarejourney.app.data.local.entity.ModuleTaskEntity
import com.firmwarejourney.app.domain.model.ActiveModuleDashboard
import java.util.Locale

class FirmwareJourneyWidget : GlanceAppWidget() {

    companion object {
        private val COMPACT_4X2 = DpSize(250.dp, 120.dp)
        private val STANDARD_4X2 = DpSize(320.dp, 155.dp)
        private val EXPANDED_4X3 = DpSize(340.dp, 210.dp)
    }

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(COMPACT_4X2, STANDARD_4X2, EXPANDED_4X3)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as? FirmwareJourneyApp
        val dashboard = app?.container?.queueEngine?.getActiveModuleDashboardSnapshot()

        provideContent {
            WidgetContent(dashboard = dashboard)
        }
    }
}

private val WidgetTextPrimary = ColorProvider(Color(0xFFF9FAFB))
private val WidgetTextSecondary = ColorProvider(Color(0xFF9CA3AF))
private val WidgetAccent = ColorProvider(Color(0xFF10B981))
private val WidgetTrack = ColorProvider(Color(0xFF23262E))
private val WidgetDivider = Color(0xFF1F1F24)

@Composable
private fun WidgetContent(dashboard: ActiveModuleDashboard?) {
    val size = LocalSize.current
    val isCompactHeight = size.height < 145.dp

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_dark_background))
            .padding(horizontal = 14.dp, vertical = if (isCompactHeight) 10.dp else 12.dp)
    ) {
        if (dashboard == null) {
            EmptyWidgetState()
        } else if (dashboard.overallProgress.isModuleCompleted) {
            CompletedWidgetState(dashboard = dashboard)
        } else {
            ActiveQueueWidgetState(
                dashboard = dashboard,
                isCompactHeight = isCompactHeight
            )
        }
    }
}

@Composable
private fun EmptyWidgetState() {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = "FIRMWARE JOURNEY",
            style = TextStyle(
                color = WidgetTextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(6.dp))
        Text(
            text = "No active module imported yet.",
            style = TextStyle(color = WidgetTextSecondary, fontSize = 12.sp),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
        Text(
            text = "Tap to import a local .md roadmap →",
            style = TextStyle(
                color = WidgetAccent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun CompletedWidgetState(dashboard: ActiveModuleDashboard) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = dashboard.module.name.uppercase(Locale.getDefault()),
                style = TextStyle(
                    color = WidgetTextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight()
            )
            Text(
                text = "100%",
                style = TextStyle(
                    color = WidgetAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }
        Spacer(modifier = GlanceModifier.height(8.dp))
        Text(
            text = "Module Completed!",
            style = TextStyle(
                color = WidgetAccent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
        Text(
            text = "${dashboard.overallProgress.totalDays} days • ${dashboard.overallProgress.totalTasks} tasks finished",
            style = TextStyle(color = WidgetTextSecondary, fontSize = 11.sp),
            maxLines = 1
        )
    }
}

@Composable
private fun ActiveQueueWidgetState(
    dashboard: ActiveModuleDashboard,
    isCompactHeight: Boolean
) {
    val overall = dashboard.overallProgress
    val daily = dashboard.dailyProgress
    val overallPct = String.format(Locale.US, "%.1f%%", overall.percentage)

    Column(modifier = GlanceModifier.fillMaxSize()) {
        // Header row — opens the main app
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = dashboard.module.name.uppercase(Locale.getDefault()),
                style = TextStyle(
                    color = WidgetTextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight()
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            Text(
                text = "DAY ${overall.currentDayNumber}/${overall.totalDays}",
                style = TextStyle(
                    color = WidgetAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }

        Spacer(modifier = GlanceModifier.height(if (isCompactHeight) 4.dp else 6.dp))

        // Daily progress bar + count
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LinearProgressIndicator(
                progress = daily.fraction,
                modifier = GlanceModifier
                    .defaultWeight()
                    .height(4.dp),
                color = WidgetAccent,
                backgroundColor = WidgetTrack
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            Text(
                text = "${daily.completedTasks}/${daily.totalTasks}",
                style = TextStyle(
                    color = WidgetTextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
        }

        Spacer(modifier = GlanceModifier.height(if (isCompactHeight) 4.dp else 6.dp))

        // Subtle divider matching Samsung One UI dark calendar widget
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(1.dp)
                .background(WidgetDivider)
        ) {}

        Spacer(modifier = GlanceModifier.height(if (isCompactHeight) 4.dp else 5.dp))

        // Up to 4 simultaneous interactive task rows (no vertical scrolling)
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            dashboard.currentDayTasks.take(4).forEach { task ->
                WidgetTaskRow(
                    task = task,
                    compact = isCompactHeight
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(if (isCompactHeight) 2.dp else 4.dp))

        // Overall module progress footer
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Overall $overallPct",
                style = TextStyle(
                    color = WidgetTextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            LinearProgressIndicator(
                progress = overall.fraction,
                modifier = GlanceModifier
                    .defaultWeight()
                    .height(3.dp),
                color = WidgetAccent,
                backgroundColor = WidgetTrack
            )
        }
    }
}

@Composable
private fun WidgetTaskRow(
    task: ModuleTaskEntity,
    compact: Boolean
) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = if (compact) 1.dp else 2.dp)
            .clickable(
                actionRunCallback<ToggleTaskActionCallback>(
                    actionParametersOf(TaskIdActionParam to task.taskId)
                )
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            provider = ImageProvider(
                if (task.isCompleted) R.drawable.ic_widget_checked else R.drawable.ic_widget_unchecked
            ),
            contentDescription = if (task.isCompleted) "Completed" else "Incomplete",
            modifier = GlanceModifier.size(if (compact) 14.dp else 16.dp)
        )
        Spacer(modifier = GlanceModifier.width(8.dp))
        Text(
            text = task.title,
            style = TextStyle(
                color = if (task.isCompleted) WidgetTextSecondary else WidgetTextPrimary,
                fontSize = if (compact) 11.sp else 12.sp
            ),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight()
        )
    }
}
