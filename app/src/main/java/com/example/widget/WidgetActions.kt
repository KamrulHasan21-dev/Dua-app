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
        // Immediately rotate away from a disliked dua locally (zero AI tokens) and reset countdown
        app.prefsRepository.bumpWidgetRevision()
        WidgetUpdater.refreshAndUpdateWidgets(
            context = app,
            forceRefresh = true,
            allowAiCall = false,
        )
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

class TogglePinDuaWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val duaId = parameters[WidgetActionParams.KEY_DUA_ID] ?: return
        val app = context.applicationContext as? AdaptiveDuaApplication ?: return
        val currentPinnedId = app.prefsRepository.getManualPinnedDuaIdSnapshot()
        if (currentPinnedId == duaId) {
            app.recommendationRepository.unpinManualDua()
        } else {
            val dua = app.duaRepository.getAnyDuaById(duaId) ?: return
            if (!dua.isEffectivelyVerified) return
            app.recommendationRepository.pinManualDua(dua)
        }
        WidgetUpdater.updateAllWidgets(app, force = true)
    }
}

class ToggleDuaAudioWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val duaId = parameters[WidgetActionParams.KEY_DUA_ID] ?: return
        val app = context.applicationContext as? AdaptiveDuaApplication ?: return
        val intent = android.content.Intent(
            context.applicationContext,
            com.example.audio.DuaPlaybackService::class.java,
        ).apply {
            action = com.example.audio.DuaPlaybackService.ACTION_TOGGLE_DUA
            putExtra(com.example.audio.DuaPlaybackService.EXTRA_DUA_ID, duaId)
            putExtra(com.example.audio.DuaPlaybackService.EXTRA_FROM_WIDGET, true)
        }
        val current = app.playbackManager.state.value
        if (current.isPlayingDua(duaId)) {
            app.playbackManager.stop()
        } else {
            runCatching {
                androidx.core.content.ContextCompat.startForegroundService(context.applicationContext, intent)
            }
        }
    }
}

