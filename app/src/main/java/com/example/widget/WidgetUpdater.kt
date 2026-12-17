package com.example.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import com.example.AdaptiveDuaApplication

object WidgetUpdater {
    suspend fun updateAllWidgets(context: Context) {
        val appContext = context.applicationContext
        val manager = GlanceAppWidgetManager(appContext)
        val ids = manager.getGlanceIds(AdaptiveDuaGlanceWidget::class.java)
        if (ids.isNotEmpty()) {
            AdaptiveDuaGlanceWidget().updateAll(appContext)
        }
    }

    suspend fun refreshAndUpdateWidgets(
        context: Context,
        forceRefresh: Boolean = true,
        allowAiCall: Boolean = false,
    ) {
        val app = context.applicationContext as? AdaptiveDuaApplication ?: return
        app.recommendationRepository.getOrComputeCurrentDua(
            forceRefresh = forceRefresh,
            allowAiCall = allowAiCall,
        )
        updateAllWidgets(app)
    }
}
