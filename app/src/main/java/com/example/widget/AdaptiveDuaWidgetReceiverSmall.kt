package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class AdaptiveDuaWidgetReceiverSmall : GlanceAppWidgetReceiver() {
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
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
    }
}
