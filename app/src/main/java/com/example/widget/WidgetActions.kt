package com.example.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.example.AdaptiveDuaApplication
import com.example.domain.model.ContextTimeSlot

object WidgetActionParams {
    val KEY_DUA_ID = ActionParameters.Key<String>("dua_id")
    val KEY_OPEN_DUA_ID = ActionParameters.Key<String>("open_dua_id")
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        WidgetUpdater.refreshAndUpdateWidgets(
            context = context,
            forceRefresh = true,
            allowAiCall = false, // Zero-token local refresh on widget tap
        )
    }
}

class LikeDuaWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val duaId = parameters[WidgetActionParams.KEY_DUA_ID] ?: return
        val app = context.applicationContext as? AdaptiveDuaApplication ?: return
        val dua = app.duaRepository.getAnyDuaById(duaId) ?: return
        app.duaRepository.recordLike(dua, ContextTimeSlot.current().key)
        app.prefsRepository.bumpWidgetRevision()
        WidgetUpdater.updateAllWidgets(app)
    }
}

class DislikeDuaWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val duaId = parameters[WidgetActionParams.KEY_DUA_ID] ?: return
        val app = context.applicationContext as? AdaptiveDuaApplication ?: return
        val dua = app.duaRepository.getAnyDuaById(duaId) ?: return
        app.duaRepository.recordDislike(dua, ContextTimeSlot.current().key)
        // Immediately rotate away from a disliked dua locally (zero AI tokens)
        app.recommendationRepository.getOrComputeCurrentDua(forceRefresh = true, allowAiCall = false)
        app.prefsRepository.bumpWidgetRevision()
        WidgetUpdater.updateAllWidgets(app)
    }
}

class FavoriteDuaWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val duaId = parameters[WidgetActionParams.KEY_DUA_ID] ?: return
        val app = context.applicationContext as? AdaptiveDuaApplication ?: return
        val dua = app.duaRepository.getAnyDuaById(duaId) ?: return
        app.duaRepository.toggleFavorite(dua)
        app.prefsRepository.bumpWidgetRevision()
        WidgetUpdater.updateAllWidgets(app)
    }
}
