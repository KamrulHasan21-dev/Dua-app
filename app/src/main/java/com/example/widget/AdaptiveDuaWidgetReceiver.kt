package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.example.worker.WidgetRefreshScheduler

internal object WidgetReceiverLifecycleHelper {
    private fun savedIntervalMinutes(context: Context): Int {
        val app = context.applicationContext as? com.example.AdaptiveDuaApplication ?: return com.example.worker.RotationScheduler.DEFAULT_INTERVAL_MINUTES
        return runCatching {
            kotlinx.coroutines.runBlocking { app.prefsRepository.getRefreshIntervalMinutesSnapshot() }
        }.getOrDefault(com.example.worker.RotationScheduler.DEFAULT_INTERVAL_MINUTES)
    }

    fun onWidgetEnabled(context: Context) {
        WidgetRefreshScheduler.cancelLegacyWork(context)
        WidgetRefreshScheduler.cancelRotation(context)
        com.example.worker.TimeSceneScheduler.scheduleNextTransition(
            context = context,
            policy = androidx.work.ExistingWorkPolicy.REPLACE,
        )
        WidgetRefreshScheduler.ensureUmmahApiSyncScheduled(context)
    }

    fun onWidgetUpdated(context: Context) {
        WidgetRefreshScheduler.cancelLegacyWork(context)
        WidgetRefreshScheduler.cancelRotation(context)
        com.example.worker.TimeSceneScheduler.scheduleNextTransition(
            context = context,
            policy = androidx.work.ExistingWorkPolicy.KEEP,
        )
    }

    fun onWidgetDisabled(context: Context) {
        if (WidgetPinHelper.getActiveWidgetCount(context) == 0) {
            WidgetRefreshScheduler.cancelRotation(context)
        }
    }
}

class AdaptiveDuaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AdaptiveDuaGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetReceiverLifecycleHelper.onWidgetEnabled(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetReceiverLifecycleHelper.onWidgetUpdated(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetReceiverLifecycleHelper.onWidgetDisabled(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        // GlanceAppWidgetReceiver handles goAsync() internally and triggers resize/provideGlance.
        // Do not call goAsync() a second time on this BroadcastReceiver invocation.
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
    }
}
