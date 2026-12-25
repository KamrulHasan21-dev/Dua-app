package com.example.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import com.example.AdaptiveDuaApplication
import com.example.audio.PlaybackStatus
import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.WidgetConfig

object WidgetUpdater {
    @Volatile
    private var lastRenderFingerprint: String? = null

    fun computeRenderFingerprint(
        dua: DuaEntity?,
        config: WidgetConfig,
        latestReaction: String?,
        playingDuaId: String?,
        useAiVoiceFallback: Boolean,
        nextRotationBucketMinute: Long = 0L,
        isManualLocked: Boolean = false,
    ): String {
        val duaPart = if (dua == null) {
            "null"
        } else {
            listOf(
                dua.id,
                dua.providerUpdatedAt,
                dua.isFavorite,
                dua.audioType,
                dua.audioUrl,
                dua.arabicText.hashCode(),
                dua.bengaliMeaning.hashCode(),
                dua.englishTranslation.hashCode(),
                dua.aiBengaliTranslation.hashCode(),
                dua.aiEnglishTranslation.hashCode(),
                dua.bengaliPronunciation.hashCode(),
            ).joinToString(":")
        }
        return listOf(
            duaPart,
            config.hashCode(),
            latestReaction.orEmpty(),
            playingDuaId.orEmpty(),
            useAiVoiceFallback,
            if (config.showCountdown) nextRotationBucketMinute else 0L,
            isManualLocked,
        ).joinToString("|")
    }

    fun shouldSkipUpdate(previousFingerprint: String?, nextFingerprint: String): Boolean =
        previousFingerprint != null && previousFingerprint == nextFingerprint

    fun resetFingerprintCache() {
        lastRenderFingerprint = null
    }

    suspend fun updateAllWidgets(context: Context, force: Boolean = false) {
        val appContext = context.applicationContext
        val manager = GlanceAppWidgetManager(appContext)
        val ids = manager.getGlanceIds(AdaptiveDuaGlanceWidget::class.java)
        if (ids.isEmpty()) return

        val app = appContext as? AdaptiveDuaApplication
        if (app != null) {
            val config = app.prefsRepository.getWidgetConfigSnapshot()
            val voice = app.prefsRepository.getVoiceSettingsSnapshot()
            val dua = app.recommendationRepository.getOrComputeCurrentDua(
                forceRefresh = false,
                allowAiCall = false,
            )?.dua
            val latestReaction = dua?.let { app.duaRepository.getLatestReactionForDua(it.id) }
            val playingDuaId = app.playbackManager.state.value.let { p ->
                if (p.status == PlaybackStatus.PLAYING || p.status == PlaybackStatus.BUFFERING) {
                    p.activeDuaId
                } else {
                    null
                }
            }
            val isManualLocked =
                config.backgroundMode == com.example.data.local.prefs.BackgroundUpdateMode.MANUAL ||
                    app.prefsRepository.getManualPinnedDuaIdSnapshot() != null
            val nextBucket = app.prefsRepository.getNextRotationAtSnapshot() / 60_000L
            val fp = computeRenderFingerprint(
                dua = dua,
                config = config,
                latestReaction = latestReaction,
                playingDuaId = playingDuaId,
                useAiVoiceFallback = voice.useAiVoiceFallback,
                nextRotationBucketMinute = nextBucket,
                isManualLocked = isManualLocked,
            )
            if (!force && shouldSkipUpdate(lastRenderFingerprint, fp)) {
                return
            }
            lastRenderFingerprint = fp
        }

        AdaptiveDuaGlanceWidget().updateAll(appContext)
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
        if (forceRefresh) {
            app.prefsRepository.saveLastRotationAt(System.currentTimeMillis())
        }
        updateAllWidgets(app, force = forceRefresh)
    }
}
