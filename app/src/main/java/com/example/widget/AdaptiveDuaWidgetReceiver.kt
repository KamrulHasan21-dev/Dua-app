package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.example.worker.WidgetRefreshScheduler

class AdaptiveDuaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AdaptiveDuaGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetRefreshScheduler.ensurePeriodicScheduled(context, intervalMinutes = 60)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        // Schedule periodic sync safely with KEEP (never unconditional OneTimeWorkRequest in onUpdate)
        WidgetRefreshScheduler.ensurePeriodicScheduled(context, intervalMinutes = 60)
    }
}
